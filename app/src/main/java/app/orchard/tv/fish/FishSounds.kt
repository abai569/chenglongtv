package app.orchard.tv.fish

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import app.orchard.tv.system.DiagLog
import java.util.Random
import kotlin.math.PI
import kotlin.math.sin

/**
 * 小猫钓鱼的原生环境声：锦鲤池塘的背景音是 audio.js 里 WebAudio 实时合成的水声
 * （拍岸/风），GL 池塘没有 WebView，这里用同样的思路在启动时离线合成两段循环：
 *
 * - 环境声：低通白噪声叠慢速起伏，做出「水面轻拍岸」的底噪，池塘挂着就一直放；
 * - 呼噜声：棕噪声被 ~25Hz 的脉冲调制、再叠 ~2 秒一次的呼吸起伏，小猫打盹
 *   （[FishScene.asleep]）时淡入，醒来淡出。
 *
 * 两段都做成首尾交叉淡化过的无缝循环，MODE_STATIC + loop(-1) 一直转，CPU 只在
 * 生成那一下忙，播放零开销（老电视也要扛得住）。
 */
object FishSounds {
    private const val SR = 32000
    private const val TAG = "CatFish"

    private val main = Handler(Looper.getMainLooper())
    /** 背景音总音量（0~1，默认 50%，音量条可调）。呼噜在此基础上 ×1.4 让它盖过水声。 */
    @Volatile private var master = 0.5f
    private var ambient: AudioTrack? = null
    private var purr: AudioTrack? = null
    private var refs = 0
    private var purrTarget = 0f
    private var purrVolume = 0f
    private var purrRamp: Runnable? = null
    /** 背景音总开关（FishSettings.sound）：关 = 暂停轨道，开 = 恢复，不必重建。 */
    @Volatile var soundOn = true
    /** 池塘可见（桌面在前台或钓鱼屏保在放）。追剧等场景桌面退后台时置 false → 全部静音。 */
    @Volatile private var active = true

    /** 池塘挂上来（桌面或屏保）计数 +1，第一份真正开声。 */
    @Synchronized
    fun start(context: Context) {
        refs++
        if (ambient == null) {
            runCatching {
                ambient = loop(buildAmbient())
                ambient?.setVolume(master)
                ambient?.play()
                if (!soundOn || !active) ambient?.pause()
            }.onFailure { DiagLog.i("$TAG: ambient sound failed, ${it.javaClass.simpleName}") }
            runCatching {
                purr = loop(buildPurr())
                // 预滚但不响：音量 0，等打盹再淡入
                purr?.setVolume(0f)
                purr?.play()
            }.onFailure { DiagLog.i("$TAG: purr sound failed, ${it.javaClass.simpleName}") }
        }
    }

    /** 池塘摘走计数 -1，最后一份真正停声。 */
    @Synchronized
    fun stop() {
        refs = (refs - 1).coerceAtLeast(0)
        if (refs == 0) {
            rampPurr(0f)
            main.postDelayed({
                ambient?.let { runCatching { it.stop(); it.release() } }
                purr?.let { runCatching { it.stop(); it.release() } }
                ambient = null
                purr = null
                purrVolume = 0f
            }, 350)
        }
    }

    /** 小猫打盹：呼噜声淡入；醒：淡出。重复调用无副作用。 */
    @Synchronized
    fun setPurring(on: Boolean) {
        // 呼噜是「睡着了」的主角：峰值 = 音量 ×1.4（默认 50% → 0.7），明显盖过水声。
        rampPurr(if (on && soundOn && active && master > 0f) (master * 1.4f).coerceAtMost(1f) else 0f)
    }

    /** 池塘可见性：追剧等桌面退后台 → 水声暂停、呼噜淡出；回前台恢复。 */
    @Synchronized
    fun setActive(on: Boolean) {
        active = on
        if (refs == 0) return
        runCatching {
            if (on && soundOn) {
                ambient?.takeIf { it.state == AudioTrack.STATE_INITIALIZED && it.playState == AudioTrack.PLAYSTATE_PAUSED }?.play()
            } else {
                ambient?.takeIf { it.playState == AudioTrack.PLAYSTATE_PLAYING }?.pause()
            }
        }.onFailure { DiagLog.i("$TAG: set active failed, ${it.javaClass.simpleName}") }
        rampPurr(if (on && purrTarget > 0f && soundOn && master > 0f) (master * 1.4f).coerceAtMost(1f) else 0f)
    }

    /** 音量条（0~100）：水声 = 音量；呼噜随之缩放。 */
    @Synchronized
    fun setMaster(percent: Int) {
        master = (percent / 100f).coerceIn(0f, 1f)
        if (refs == 0) return
        runCatching { ambient?.setVolume(master) }
            .onFailure { DiagLog.i("$TAG: set master failed, ${it.javaClass.simpleName}") }
        if (purrTarget > 0f) rampPurr(if (soundOn && active && master > 0f) (master * 1.4f).coerceAtMost(1f) else 0f)
    }

    /** 背景音总开关：关 = 两轨都暂停（呼噜声先淡出去），开 = 恢复环境声。 */
    @Synchronized
    fun setEnabled(on: Boolean) {
        soundOn = on
        if (refs == 0) return
        runCatching {
            if (on && active) {
                ambient?.takeIf { it.state == AudioTrack.STATE_INITIALIZED && it.playState == AudioTrack.PLAYSTATE_PAUSED }?.play()
            } else {
                rampPurr(0f)
                ambient?.takeIf { it.playState == AudioTrack.PLAYSTATE_PLAYING }?.pause()
            }
        }.onFailure { DiagLog.i("$TAG: sound toggle failed, ${it.javaClass.simpleName}") }
    }

    private fun rampPurr(target: Float) {
        purrTarget = target
        if (purrRamp != null) return
        val step = object : Runnable {
            override fun run() {
                purrRamp = null
                val track = purr ?: return
                val t = purrTarget
                if (purrVolume == t) return
                purrVolume = purrVolume + (t - purrVolume).coerceIn(-0.05f, 0.05f)
                runCatching { track.setVolume(purrVolume) }
                purrRamp = this
                main.postDelayed(this, 50)
            }
        }
        purrRamp = step
        main.post(step)
    }

    /** MODE_STATIC 无缝循环轨。 */
    private fun loop(pcm: ShortArray): AudioTrack {
        val bytes = pcm.size * 2
        @Suppress("DEPRECATION")
        val track = AudioTrack(
            AudioManager.STREAM_MUSIC, SR, AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT, bytes, AudioTrack.MODE_STATIC,
        )
        track.write(pcm, 0, pcm.size)
        track.setLoopPoints(0, pcm.size, -1)
        return track
    }

    // ---- 离线合成 ------------------------------------------------------------------

    /** 一阶低通白噪声（coefficient 越小越沉）。 */
    private fun filtered(n: Int, coefficient: Float, seed: Long): FloatArray {
        val rnd = Random(seed)
        val out = FloatArray(n)
        var s = 0f
        for (i in 0 until n) {
            s += coefficient * ((rnd.nextFloat() * 2f - 1f) - s)
            out[i] = s
        }
        return out
    }

    /** 头尾 0.4 秒交叉淡化，让噪声循环没有接缝。 */
    private fun seamless(a: FloatArray, sr: Int) {
        val f = (sr * 0.4f).toInt()
        for (i in 0 until f) {
            val k = i.toFloat() / f
            a[i] = a[i] * k + a[a.size - f + i] * (1f - k)
        }
        a.copyInto(a, a.size - f, 0, f)
    }

    private fun toPcm(a: FloatArray, peak: Float): ShortArray {
        var max = 1e-4f
        for (v in a) if (v > max) max = v else if (-v > max) max = -v
        val g = peak / max
        val out = ShortArray(a.size)
        for (i in a.indices) out[i] = (a[i] * g * 32767f).toInt().toShort()
        return out
    }

    /** 水面轻拍岸：沉水底 + 中频拍纹 + 一点细碎水花，被两组慢 LFO 推出涌动。 */
    private fun buildAmbient(): ShortArray {
        val seconds = 6f
        val n = (SR * seconds).toInt()
        val body = filtered(n, 0.02f, 11)
        val lap = filtered(n, 0.14f, 22)
        val spark = filtered(n, 0.55f, 33)
        val wind = filtered(n, 0.006f, 44)
        val out = FloatArray(n)
        // 频率取「整周期数 / 时长」，循环点上是整数个波，永不跳变
        fun lfo(cycles: Float, phase: Float, i: Int) =
            0.5f + 0.5f * sin(2.0 * PI * cycles * i / n + phase).toFloat()
        for (i in 0 until n) {
            val swell = 0.35f + 0.4f * lfo(1f, 0.8f, i) + 0.25f * lfo(5f, 2.1f, i)
            val ripple = 0.7f + 0.3f * lfo(17f, 4.2f, i)
            val breeze = 0.55f + 0.45f * lfo(2f, 1.1f, i)
            out[i] = 0.5f * body[i] * swell + 0.42f * lap[i] * swell * ripple +
                0.10f * spark[i] * ripple + 0.30f * wind[i] * breeze
        }
        seamless(out, SR)
        return toPcm(out, 0.42f)
    }

    /**
     * 打呼噜：约 25 Hz 的喉部脉冲去调制「带共鸣的呼气声」。
     * 纯低频棕噪声电视小喇叭放不出来（第一版听不见的根因），所以共鸣体用
     * 130/195/260 Hz 的中低频泛音叠一点中频噪声——小喇叭也能出声，又能听出「呼噜」的节奏。
     */
    private fun buildPurr(): ShortArray {
        val seconds = 4.4f
        val n = (SR * seconds).toInt()
        val rnd = Random(5678L)
        val breathNoise = FloatArray(n)
        var b = 0f
        for (i in 0 until n) {
            b = (b + (rnd.nextFloat() * 2f - 1f) * 0.28f) * 0.97f
            breathNoise[i] = b
        }
        val out = FloatArray(n)
        for (i in 0 until n) {
            val t = i.toDouble() / SR
            // 25 Hz × 4.4 s = 110 个整周期；呼吸 2 个整周期，循环点都在整数波上
            val throat = 0.55f + 0.45f * sin(2.0 * PI * 25.0 * t).toFloat()
            val breath = 0.55f + 0.45f * (0.5f + 0.5f * sin(2.0 * PI * 2.0 * i / n)).toFloat()
            val body = 0.42f * sin(2.0 * PI * 130.0 * t).toFloat() +
                0.30f * sin(2.0 * PI * 195.0 * t).toFloat() +
                0.18f * sin(2.0 * PI * 260.0 * t).toFloat() +
                0.35f * breathNoise[i]
            out[i] = body * throat * breath
        }
        seamless(out, SR)
        return toPcm(out, 0.5f)
    }
}
