package app.orchard.tv.fish

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.ViewGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import app.orchard.tv.R
import app.orchard.tv.system.DiagLog
import java.util.function.Consumer

private const val TAG = "CatFish"

/**
 * GenTV 原生池塘的进程级宿主：桌面与屏保共用同一口 GL 池塘，切走只摘 View 不销毁。
 * 渲染线程改模拟状态统一走 [PondSurface.queueEvent]。
 */
object FishScene {
    private val main = Handler(Looper.getMainLooper())
    private var surfaceRef: PondSurface? = null
    private var journalRef: FishingJournal? = null
    private var sound: SoundPool? = null
    private var plop = 0

    /** 钓到鱼时桌面弹的提示；渲染线程回调里写，主线程读。 */
    var catchMessage by mutableStateOf("")
        private set

    /** 成就面板要不要刷新：记账后 +1。 */
    var journalRevision by mutableStateOf(0)
        private set

    var asleep by mutableStateOf(false)

    /** 最近一次遥控器输入（本项目 10 秒打盹计时）。 */
    var lastInput: Long = SystemClock.uptimeMillis()

    private fun prepare(context: Context) {
        if (journalRef == null) journalRef = FishingJournal(context.applicationContext)
        if (sound == null) {
            sound = SoundPool.Builder()
                .setMaxStreams(3)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                .build()
            plop = sound!!.load(context, R.raw.feed_plop, 1)
        }
    }

    fun acquire(context: Context): PondSurface {
        prepare(context)
        surfaceRef?.let { return it }
        synchronized(this) {
            surfaceRef?.let { return it }
            val view = PondSurface(context.applicationContext)
            view.renderer.catchListener = Consumer { caught ->
                val name = caught.name
                val kg = String.format(java.util.Locale.getDefault(), "%.2f", caught.grams / 1000f)
                journalRef?.record(caught, System.currentTimeMillis())
                main.post {
                    catchMessage = "$name · ${kg}kg · 功德 +${caught.merit}"
                    journalRevision++
                    main.postDelayed({ if (catchMessage.startsWith(name)) catchMessage = "" }, 5000)
                }
            }
            view.renderer.feedImpactListener = Runnable {
                main.post {
                    sound?.takeIf { FishSettings.sound && plop != 0 }
                        ?.play(plop, 0.8f, 0.8f, 1, 0, 1f)
                }
            }
            view.renderer.targetFps = FishSettings.fps
            view.renderer.activityFpsLimit = 60
            view.renderer.world.setCount(FishSettings.count)
            view.renderer.world.tempo = FishSettings.tempo
            surfaceRef = view
            DiagLog.i("$TAG: GL pond created pid=${android.os.Process.myPid()}")
            return view
        }
    }

    fun detach() {
        val view = surfaceRef ?: return
        (view.parent as? ViewGroup)?.removeView(view)
        runCatching { view.onPause() }
        DiagLog.i("$TAG: GL pond detached (instance kept)")
    }

    /**
     * 打窝：窝料始终投到鱼钩（浮漂）正下方，跟在不在钓鱼无关（DOZING 时浮漂也在那儿）；
     * 只有「喂鱼」[atHook=false] 才整片水域随机撒。
     */
    fun feed(atHook: Boolean = true) {
        val view = surfaceRef ?: return
        view.queueEvent {
            val fishing = view.renderer.fishing
            val ok = if (atHook) {
                view.renderer.world.feed(fishing.bobberX, fishing.bobberY + 28f)
            } else {
                view.renderer.world.feedRandom()
            }
            if (ok) view.renderer.feedImpactListener?.run()
        }
    }

    /** 喂鱼：整片水域随机撒（跟打窝两个独立入口）。 */
    fun feedRandom() = feed(atHook = false)

    fun startFishing() {
        val view = surfaceRef ?: return
        view.queueEvent { view.renderer.fishing.start() }
    }

    fun disturb(x: Float, y: Float) {
        surfaceRef?.queueEvent { surfaceRef?.renderer?.world?.disturb(x, y) }
    }

    /** 钓鱼屏保开着：小猫一直钓鱼不睡觉（会话结束自动重开）。 */
    fun setScreensaverFishing(on: Boolean) {
        val view = surfaceRef ?: return
        view.queueEvent {
            view.renderer.fishing.autoLoop = on
            if (on && view.renderer.fishing.stage == FishingSession.Stage.DOZING) {
                view.renderer.fishing.start()
            }
        }
    }

    fun setRunning(running: Boolean) {
        val view = surfaceRef ?: return
        val limit = when {
            !running -> 15
            asleep -> 20
            else -> 60
        }
        view.renderer.activityFpsLimit = limit
    }

    fun applySettings() {
        val view = surfaceRef ?: return
        view.queueEvent {
            view.renderer.world.setCount(FishSettings.count)
            view.renderer.world.tempo = FishSettings.tempo
        }
        view.renderer.targetFps = FishSettings.fps
        // 不要 setFixedSize：它会把 Surface 锁死成固定像素，在 1920×1080 电视上只占左上 1280×720。
        // 原版 GenTV 也不锁尺寸；精细度靠 assets 里预压缩的纹理分辨率（720p/1080p 素材）体现。
    }

    fun journal(): FishingJournal? = journalRef

    fun clearCatch() {
        catchMessage = ""
    }
}

/** 菜单键「池间小调」的四项设置，独立 SharedPreferences，原版结构。 */
object FishSettings {
    private const val PREF = "catfish-settings"
    private var prefs: android.content.SharedPreferences? = null

    var count by mutableStateOf(20)
        private set
    var tempo by mutableStateOf(1f)
        private set
    var quality by mutableStateOf(720)
        private set
    var fps by mutableStateOf(30)
        private set
    /** Master switch for ambience, purring, and feed sounds. */
    var sound by mutableStateOf(false)
        private set
    /** 背景音音量（百分比 0~100，默认 50，对齐锦鲤池塘的总音量）。 */
    var volume by mutableStateOf(50)
        private set

    fun init(context: Context) {
        if (prefs != null) return
        prefs = context.applicationContext.getSharedPreferences(PREF, Context.MODE_PRIVATE).also { p ->
            count = p.getInt("fishCount", 20).coerceIn(0, 40)
            tempo = when (p.getString("tempo", "normal")) {
                "slow" -> 0.7f
                "fast" -> 1.3f
                else -> 1f
            }
            quality = if (p.getString("quality", "720") == "1080") 1080 else 720
            fps = if (p.getInt("fps", 30) == 60) 60 else 30
            sound = p.getBoolean("sound", false)
            volume = p.getInt("volume", 50).coerceIn(0, 100)
        }
    }

    fun addCount(delta: Int) = chooseCount(count + delta)

    fun chooseCount(value: Int) {
        count = value.coerceIn(5, 40)
        save()
        FishScene.applySettings()
    }

    fun chooseTempo(value: Float) {
        tempo = value
        prefs?.edit()?.putString(
            "tempo",
            when (tempo) {
                0.7f -> "slow"
                1f -> "normal"
                else -> "fast"
            },
        )?.apply()
        FishScene.applySettings()
    }

    fun chooseQuality(value: Int) {
        quality = if (value == 1080) 1080 else 720
        prefs?.edit()?.putString("quality", quality.toString())?.apply()
        FishScene.applySettings()
    }

    fun chooseFps(value: Int) {
        fps = if (value == 60) 60 else 30
        prefs?.edit()?.putInt("fps", fps)?.apply()
        FishScene.applySettings()
    }

    fun chooseSound(on: Boolean) {
        sound = on
        prefs?.edit()?.putBoolean("sound", on)?.apply()
        FishSounds.setEnabled(on)
        FishSounds.setPurring(FishScene.asleep)
    }

    fun toggleSound() = chooseSound(!sound)

    fun chooseVolume(value: Int) {
        volume = value.coerceIn(0, 100)
        prefs?.edit()?.putInt("volume", volume)?.apply()
        FishSounds.setMaster(volume)
    }

    fun cycleTempo() {
        tempo = when (tempo) {
            0.7f -> 1f
            1f -> 1.3f
            else -> 0.7f
        }
        prefs?.edit()?.putString(
            "tempo",
            when (tempo) {
                0.7f -> "slow"
                1f -> "normal"
                else -> "fast"
            },
        )?.apply()
        FishScene.applySettings()
    }

    fun toggleQuality() {
        quality = if (quality == 720) 1080 else 720
        prefs?.edit()?.putString("quality", quality.toString())?.apply()
        FishScene.applySettings()
    }

    fun toggleFps() {
        fps = if (fps == 30) 60 else 30
        prefs?.edit()?.putInt("fps", fps)?.apply()
        FishScene.applySettings()
    }

    private fun save() {
        prefs?.edit()?.putInt("fishCount", count)?.apply()
    }

    val tempoLabel: String get() = when (tempo) {
        0.7f -> "缓缓"
        1f -> "悠然"
        else -> "轻快"
    }
}

/** 桌面用的 GL 池塘层：选中 catfish 壁纸才挂，其他时候不创建 View。 */
@Composable
fun FishBackdrop(active: Boolean, running: Boolean = true, screensaverFishing: Boolean = false) {
    if (!active) return
    val context = LocalContext.current
    FishSettings.init(context)
    val surface = remember { FishScene.acquire(context) }
    DisposableEffect(surface) {
        FishScene.applySettings()
        // 池塘环境声（锦鲤池塘同款水声）：桌面/屏保挂着就放，摘走计数到零才停。
        FishSounds.setEnabled(FishSettings.sound)
        FishSounds.start(context)
        FishSounds.setPurring(FishScene.asleep)
        surface.onResume()
        onDispose {
            FishScene.detach()
            FishSounds.stop()
        }
    }
    LaunchedEffect(running, FishScene.asleep) {
        FishScene.setRunning(running)
        // 池塘不可见（追剧退后台 / 打盹压暗屏保非钓鱼）时水声暂停、呼噜淡出，回前台自动恢复。
        FishSounds.setActive(running)
    }
    // 打盹：呼噜声淡入；醒：淡出。
    LaunchedEffect(FishScene.asleep) { FishSounds.setPurring(FishScene.asleep) }
    // 钓鱼屏保：会话结束自动重开，小猫一直在钓；退出屏保恢复原行为。
    LaunchedEffect(screensaverFishing) { FishScene.setScreensaverFishing(screensaverFishing) }
    DisposableEffect(Unit) { onDispose { FishScene.setScreensaverFishing(false) } }
    AndroidView(
        factory = { surface },
        update = { view ->
            val parent = view.parent as? ViewGroup
            if (parent == null) DiagLog.i("$TAG: view reattached")
        },
        // GLSurfaceView 默认 wrap_content，只按内容尺寸占左上角一小块；必须显式铺满整屏。
        modifier = Modifier.fillMaxSize(),
    )
}
