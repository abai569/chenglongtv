package app.orchard.tv.media

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.view.Surface
import android.view.SurfaceView
import android.view.TextureView
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import app.orchard.tv.system.DiagLog
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * The film, whichever process decodes it.
 *
 * Home prefers the remote engine: the decoder lives in [VideoCodecService]'s own process, so a
 * stalled or crashing codec cannot take Home with it. [local] stays for the devices where the
 * service cannot be bound in time, and is the path that must keep working exactly as before.
 */
interface VideoEngine {

    var playWhenReady: Boolean
    val currentPosition: Long
    val duration: Long
    val isPlaying: Boolean
    val playbackState: Int

    var onFirstFrame: (() -> Unit)?
    var onVideoSize: ((width: Int, height: Int) -> Unit)?
    var onError: (() -> Unit)?

    fun prepare()
    fun pause()
    fun seekTo(positionMs: Long)
    fun release()

    /** Points the film at the view Home is showing it on. */
    fun attach(view: SurfaceView)
    fun attach(view: TextureView)
    fun detach()

    companion object {
        const val STATE_IDLE = Player.STATE_IDLE
        internal const val QUERY_TIMEOUT_MS = 400L
        internal const val BIND_TIMEOUT_MS = 1_200L

        /** Binds the codec process; null when it does not answer, so the caller decodes in Home. */
        suspend fun remote(
            context: Context,
            uri: Uri,
            view: android.view.View,
            positionMs: Long,
            playing: Boolean,
        ): VideoEngine? = RemoteVideoEngine.open(context, uri, view, positionMs, playing)

        fun local(context: Context, uri: Uri, positionMs: Long): VideoEngine =
            LocalVideoEngine(context, uri, positionMs)
    }
}

/** The decoder in Home's own process: what every device ran on before the service existed. */
private class LocalVideoEngine(context: Context, uri: Uri, positionMs: Long) : VideoEngine {

    private val player: ExoPlayer = ExoPlayer.Builder(
        context,
        DefaultRenderersFactory(context).setEnableDecoderFallback(true),
    ).build().apply {
        videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT
        volume = 0f
        repeatMode = Player.REPEAT_MODE_ONE
        setMediaItem(androidx.media3.common.MediaItem.fromUri(uri), positionMs)
        addListener(object : Player.Listener {
            override fun onRenderedFirstFrame() = onFirstFrame?.invoke() ?: Unit
            override fun onVideoSizeChanged(size: androidx.media3.common.VideoSize) =
                onVideoSize?.invoke(size.width, size.height) ?: Unit
            override fun onPlayerError(error: PlaybackException) = onError?.invoke() ?: Unit
        })
    }

    override var onFirstFrame: (() -> Unit)? = null
    override var onVideoSize: ((Int, Int) -> Unit)? = null
    override var onError: (() -> Unit)? = null

    override var playWhenReady: Boolean
        get() = player.playWhenReady
        set(value) { player.playWhenReady = value }

    override val currentPosition: Long get() = player.currentPosition
    override val duration: Long get() = player.duration.takeIf { it != C.TIME_UNSET } ?: 0L
    override val isPlaying: Boolean get() = player.isPlaying
    override val playbackState: Int get() = player.playbackState

    override fun prepare() = player.prepare()
    override fun pause() = player.pause()
    override fun seekTo(positionMs: Long) = player.seekTo(positionMs)
    override fun release() = player.release()

    override fun attach(view: SurfaceView) = player.setVideoSurfaceView(view)
    override fun attach(view: TextureView) = player.setVideoTextureView(view)
    override fun detach() = player.clearVideoSurface()
}

/**
 * The decoder in [VideoCodecService]'s process. Every message carries the session it belongs to, so
 * an answer that belongs to a film Home already replaced is dropped.
 */
private class RemoteVideoEngine(
    private val context: Context,
    private val session: Int,
) : VideoEngine {

    private var service: Messenger? = null
    private var connection: ServiceConnection? = null
    private var surface: Surface? = null
    private val replies = HashMap<Int, Reply>()
    private var replyId = 0

    private val callbacks = Messenger(Handler(Looper.getMainLooper()) { message ->
        when (message.what) {
            VideoCodecService.MSG_FIRST_FRAME -> onFirstFrame?.invoke()
            VideoCodecService.MSG_SIZE -> onVideoSize?.invoke(
                message.data.getInt(VideoCodecService.KEY_WIDTH),
                message.data.getInt(VideoCodecService.KEY_HEIGHT),
            )
            VideoCodecService.MSG_FAILED -> onError?.invoke()
            VideoCodecService.MSG_ANSWER -> {
                val waiting = synchronized(replies) { replies.remove(message.arg1) }
                waiting?.let {
                    it.data = Bundle(message.data)
                    it.latch.countDown()
                }
            }
        }
        true
    })

    override var onFirstFrame: (() -> Unit)? = null
    override var onVideoSize: ((Int, Int) -> Unit)? = null
    override var onError: (() -> Unit)? = null

    override var playWhenReady: Boolean = true
        set(value) {
            field = value
            send(VideoCodecService.MSG_PLAY) {
                putBoolean(VideoCodecService.KEY_PLAYING, value)
            }
        }

    override val currentPosition: Long
        get() = query()?.getLong(VideoCodecService.KEY_POSITION, 0L) ?: 0L
    override val duration: Long
        get() = query()?.getLong(VideoCodecService.KEY_DURATION, 0L) ?: 0L
    override val isPlaying: Boolean
        get() = query()?.getBoolean(VideoCodecService.KEY_PLAYING, false) ?: false
    override val playbackState: Int
        get() = query()?.getInt(VideoCodecService.KEY_STATE, VideoEngine.STATE_IDLE)
            ?: VideoEngine.STATE_IDLE

    override fun prepare() = Unit

    override fun pause() { playWhenReady = false }

    override fun seekTo(positionMs: Long) = send(VideoCodecService.MSG_SEEK) {
        putLong(VideoCodecService.KEY_POSITION, positionMs)
    }

    override fun attach(view: SurfaceView) {
        surfaceOf(view.holder.surface)?.let { attachSurface(it) }
    }

    override fun attach(view: TextureView) {
        val texture = view.surfaceTexture ?: return
        attachSurface(Surface(texture))
    }

    override fun detach() {
        surface?.let { runCatching { it.release() } }
        surface = null
        send(VideoCodecService.MSG_DETACH, null)
    }

    override fun release() {
        send(VideoCodecService.MSG_RELEASE) { }
        surface?.let { runCatching { it.release() } }
        surface = null
        connection?.let { runCatching { context.unbindService(it) } }
        connection = null
        service = null
    }

    private fun attachSurface(created: Surface) {
        surface?.let { runCatching { it.release() } }
        surface = created
        send(VideoCodecService.MSG_SURFACE) { putParcelable(VideoCodecService.KEY_SURFACE, created) }
    }

    private fun surfaceOf(candidate: Surface?): Surface? = candidate?.takeIf { it.isValid }

    private fun send(what: Int, fill: (Bundle.() -> Unit)?) {
        val target = service ?: return
        val message = Message.obtain(null, what, session, 0)
        if (fill != null) message.data = Bundle().apply(fill)
        if (what == VideoCodecService.MSG_OPEN) message.replyTo = callbacks
        runCatching { target.send(message) }
    }

    private fun query(): Bundle? {
        val target = service ?: return null
        val reply = synchronized(replies) {
            val id = ++replyId
            Reply(id).also { replies[id] = it }
        }
        val message = Message.obtain(null, VideoCodecService.MSG_QUERY, session, 0).apply {
            replyTo = callbacks
            data = Bundle().apply { putInt(VideoCodecService.KEY_QUERY_ID, reply.id) }
        }
        runCatching { target.send(message) }
        return if (reply.latch.await(VideoEngine.QUERY_TIMEOUT_MS, TimeUnit.MILLISECONDS)) {
            reply.data
        } else {
            synchronized(replies) { replies.remove(reply.id) }
            null
        }
    }

    private class Reply(val id: Int) {
        val latch = CountDownLatch(1)
        @Volatile var data: Bundle? = null
    }

    companion object {
        suspend fun open(
            context: Context,
            uri: Uri,
            view: android.view.View,
            positionMs: Long,
            playing: Boolean,
        ): VideoEngine? {
            val engine = RemoteVideoEngine(context, sessionOf(view))
            if (!engine.bind(context)) return null
            engine.send(VideoCodecService.MSG_OPEN) {
                putString(VideoCodecService.KEY_URI, uri.toString())
                putLong(VideoCodecService.KEY_POSITION, positionMs)
                putBoolean(VideoCodecService.KEY_PLAYING, playing)
                when (view) {
                    is SurfaceView -> view.holder.surface.takeIf { it.isValid }?.let {
                        putParcelable(VideoCodecService.KEY_SURFACE, it)
                    }
                    is TextureView -> view.surfaceTexture?.let {
                        putParcelable(VideoCodecService.KEY_SURFACE, Surface(it))
                    }
                }
            }
            if (engine.service == null) {
                engine.release()
                return null
            }
            // The open is fire-and-forget; Home learns about the picture through the callbacks.
            DiagLog.i("codec process bound: session=${engine.session}")
            return engine
        }

        private fun sessionOf(view: android.view.View): Int =
            (System.identityHashCode(view) and 0xFFFF) * 1_000 + (System.nanoTime() % 1_000).toInt()
    }

    /** Binds the codec process, waiting only as long as a slow box deserves. */
    private suspend fun bind(context: Context): Boolean {
        val ready = CountDownLatch(1)
        val holder = arrayOfNulls<Messenger>(1)
        val binding = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                holder[0] = binder?.let(::Messenger)
                ready.countDown()
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                holder[0] = null
            }
        }
        val bound = runCatching {
            context.bindService(
                Intent(context, VideoCodecService::class.java),
                binding,
                Context.BIND_AUTO_CREATE,
            )
        }.getOrDefault(false)
        if (!bound) return false
        val connected = kotlinx.coroutines.withTimeoutOrNull(VideoEngine.BIND_TIMEOUT_MS) {
            while (holder[0] == null) kotlinx.coroutines.delay(50)
            true
        } ?: false
        if (!connected) {
            runCatching { context.unbindService(binding) }
            return false
        }
        service = holder[0]
        connection = binding
        return true
    }
}
