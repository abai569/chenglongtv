package app.orchard.tv.media

import android.app.Service
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.Process
import android.os.RemoteException
import android.view.Surface
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import app.orchard.tv.system.DiagLog

/**
 * The film's decoder, in its own process.
 *
 * A decoder that stalls or dies takes this process with it, not Home: the system restarts the
 * service on the next bind and Home keeps drawing. The surface stays Home's own — it is handed
 * over the binder, and every operation carries the session it belongs to, so a late reply from a
 * previous film can never be mistaken for the current one.
 */
class VideoCodecService : Service() {

    private lateinit var worker: HandlerThread
    private lateinit var codec: Handler
    private lateinit var endpoint: Messenger

    private var player: ExoPlayer? = null
    private var session = 0
    private var reply: Messenger? = null
    private var releasing = false

    override fun onCreate() {
        super.onCreate()
        worker = HandlerThread("aerial-codec").apply { start() }
        codec = Handler(worker.looper)
        endpoint = Messenger(object : Handler(Looper.getMainLooper()) {
            override fun handleMessage(message: Message) = receive(message)
        })
    }

    override fun onBind(intent: Intent?): IBinder = endpoint.binder

    override fun onDestroy() {
        releasePlayer()
        worker.quitSafely()
        super.onDestroy()
    }

    private fun receive(message: Message) {
        if (releasing) return
        val data = message.data.also { it.classLoader = Surface::class.java.classLoader }
        if (message.what == MSG_OPEN) {
            // One film at a time: a new open replaces whatever the previous session left behind.
            if (session != 0 && session != message.arg1) releasePlayer()
            session = message.arg1
            reply = message.replyTo
        }
        if (message.arg1 != session) return
        when (message.what) {
            MSG_OPEN -> open(data)
            MSG_SURFACE -> codec.post { attach(data.getParcelable(KEY_SURFACE)) }
            MSG_DETACH -> codec.post { player?.clearVideoSurface() }
            MSG_PLAY -> codec.post { player?.playWhenReady = data.getBoolean(KEY_PLAYING, true) }
            MSG_SEEK -> codec.post { player?.seekTo(data.getLong(KEY_POSITION, 0L)) }
            MSG_QUERY -> {
                val queryId = data.getInt(KEY_QUERY_ID, 0)
                val target = message.replyTo
                codec.post { answer(target, queryId) }
            }
            MSG_RELEASE -> {
                releasing = true
                codec.post {
                    releasePlayer()
                    send(MSG_RELEASED, 0, null)
                    session = 0
                    reply = null
                    releasing = false
                }
            }
        }
    }

    private fun open(data: Bundle) {
        val uri = data.getString(KEY_URI)?.let { Uri.parse(it) } ?: return
        val surface: Surface? = data.getParcelable(KEY_SURFACE)
        val at = data.getLong(KEY_POSITION, 0L)
        val playing = data.getBoolean(KEY_PLAYING, true)
        codec.post {
            releasePlayer()
            runCatching {
                val created = ExoPlayer.Builder(
                    this,
                    DefaultRenderersFactory(this).setEnableDecoderFallback(true),
                ).build().apply {
                    videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT
                    volume = 1f
                    repeatMode = Player.REPEAT_MODE_ONE
                    setMediaItem(MediaItem.fromUri(uri), at)
                    addListener(object : Player.Listener {
                        override fun onRenderedFirstFrame() {
                            DiagLog.i("codec first frame: session=$session at=${currentPosition} ms")
                            send(MSG_FIRST_FRAME, 0, null)
                        }

                        override fun onVideoSizeChanged(size: androidx.media3.common.VideoSize) {
                            val extra = Bundle().apply {
                                putInt(KEY_WIDTH, size.width)
                                putInt(KEY_HEIGHT, size.height)
                                putFloat(KEY_RATIO, size.pixelWidthHeightRatio)
                            }
                            send(MSG_SIZE, 0, extra)
                        }

                        override fun onPlayerError(error: PlaybackException) {
                            DiagLog.i("codec failed: ${error.errorCodeName}, session=$session")
                            send(MSG_FAILED, error.errorCode, null)
                        }
                    })
                    surface?.let { setVideoSurface(it) }
                    playWhenReady = playing
                    prepare()
                }
                player = created
                DiagLog.i("codec open: session=$session playing=$playing at=$at ms")
            }.onFailure {
                DiagLog.i("codec could not open: session=$session ${it.message}")
                send(MSG_FAILED, -1, null)
            }
        }
    }

    private fun attach(surface: Surface?) {
        if (surface == null) return
        player?.setVideoSurface(surface)
        // A new surface holds nothing: the client must wait for a fresh rendered frame.
        player?.playWhenReady = true
        DiagLog.i("codec surface attached: session=$session")
    }

    private fun answer(target: Messenger?, queryId: Int) {
        val p = player
        val extra = Bundle().apply {
            putLong(KEY_POSITION, p?.currentPosition ?: 0L)
            putLong(KEY_DURATION, (p?.duration ?: 0L).takeIf { it != C.TIME_UNSET } ?: 0L)
            putBoolean(KEY_PLAYING, p?.isPlaying == true)
            putInt(KEY_STATE, p?.playbackState ?: Player.STATE_IDLE)
        }
        if (target == null) return
        runCatching {
            target.send(Message.obtain(null, MSG_ANSWER, queryId, 0).apply { data = extra })
        }
    }

    private fun releasePlayer() {
        player?.runCatching { stop(); release() }
        player = null
    }

    private fun send(what: Int, reason: Int, extra: Bundle?) {
        val target = reply ?: return
        val message = Message.obtain(null, what, session, reason)
        extra?.let { message.data = it }
        try {
            target.send(message)
        } catch (e: RemoteException) {
            // Home is gone: nothing is left to decode for.
            releasePlayer()
            session = 0
            reply = null
            Process.killProcess(Process.myPid())
        }
    }

    companion object {
        const val MSG_OPEN = 1
        const val MSG_SURFACE = 2
        const val MSG_DETACH = 3
        const val MSG_PLAY = 4
        const val MSG_SEEK = 5
        const val MSG_QUERY = 6
        const val MSG_RELEASE = 7

        const val MSG_FIRST_FRAME = 11
        const val MSG_SIZE = 12
        const val MSG_FAILED = 13
        const val MSG_RELEASED = 14
        const val MSG_ANSWER = 15

        const val KEY_URI = "uri"
        const val KEY_SURFACE = "surface"
        const val KEY_POSITION = "position"
        const val KEY_DURATION = "duration"
        const val KEY_PLAYING = "playing"
        const val KEY_STATE = "state"
        const val KEY_WIDTH = "width"
        const val KEY_HEIGHT = "height"
        const val KEY_RATIO = "ratio"
        const val KEY_QUERY_ID = "queryId"
    }
}
