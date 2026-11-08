package app.orchard.tv.ui.home

import android.os.Build
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.SurfaceView
import android.net.Uri
import android.view.TextureView
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.layout.ContentScale
import app.orchard.tv.wallpaper.Wallpapers
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import app.orchard.tv.media.VideoEngine
import app.orchard.tv.settings.AerialSettings
import app.orchard.tv.system.DiagLog
import app.orchard.tv.ui.theme.Motion
import app.orchard.tv.wallpaper.ScreensaverVideo
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

private const val BACKGROUND_KEEP_MS = 60_000L

/**
 * The owner's own video behind Home. The real Home surface is proven before cover reveals it: some
 * VIDAA boxes render an app SurfaceView as a green plane. When Home goes behind another app, the
 * player pauses for a minute instead of being released, so returning to Home does not show a black
 * decoder-start gap; after that minute the decoder is released and the position is retained.
 */
@Composable
fun VideoWallpaper(
    video: ScreensaverVideo,
    /** Home is in front: the video runs. */
    visible: Boolean,
    cover: Animatable<Float, *>,
    /**
     * The screensaver took the screen: its own films need the one decoder these boxes have, so the
     * player goes at once. An app in front keeps it for a minute, so Home comes back to its film.
     */
    releaseWhenHidden: Boolean = false,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val releaseNow by rememberUpdatedState(releaseWhenHidden)
    var player by remember { mutableStateOf<VideoEngine?>(null) }
    // Either a SurfaceView (the default: hardware plane, cheapest) or a TextureView (GPU, so
    // screenshots show the film). Which one is the owner's setting; see AerialSettings.
    var surface by remember { mutableStateOf<View?>(null) }
    var resumeAt by remember(video.id) { mutableStateOf(0L) }
    var refused by remember(video.id) { mutableStateOf(false) }
    var proven by remember(video.id) { mutableStateOf(false) }
    var firstFrame by remember(video.id) { mutableStateOf(false) }
    // Frames drawn since the component was composed: the watchdog after a return compares it.
    var frames by remember(video.id) { mutableIntStateOf(0) }
    var surfaceGeneration by remember(video.id) { mutableIntStateOf(0) }
    var backgroundJob by remember(video.id) { mutableIntStateOf(0) }
    // Where the film really got to: a paused player reported 386 ms after 10 s of play, and the
    // next start then rewound instead of continuing.
    var lastSeen by remember(video.id) { mutableStateOf(0L) }

    /** The place to continue from, never past the film's end: a paused player with its surface
     *  gone reported 20355 ms for a 14 s film on a TCL, and then never drew a frame again. */
    fun keepPlace(p: VideoEngine) {
        val duration = p.duration.takeIf { it > 0 } ?: 0L
        val at = maxOf(p.currentPosition, lastSeen)
        if (at <= 0L) return
        resumeAt = if (duration > 0) at.coerceIn(0L, (duration - 1_000L).coerceAtLeast(0L)) else at
    }

    /**
     * Where the film has got to. A film that loops starts again from the top, and the largest
     * position seen belongs to the pass before: a 19 s wallpaper recorded 18.4 s on every pause and
     * would have resumed at its own tail. Going backwards by more than a second is a loop, and the
     * earlier pass is then irrelevant.
     */
    fun notePosition(at: Long) {
        if (at <= 0L) return
        if (at + 1_000L < lastSeen) lastSeen = at else if (at > lastSeen) lastSeen = at
    }

    fun releasePlayer(reason: String) {
        player?.let { p ->
            keepPlace(p)
            DiagLog.i("video wallpaper release: ${video.name}, reason=$reason, at=$resumeAt ms")
            p.release()
        }
        player = null
    }

    // The decoder lives in its own process when it can be bound: a codec that hangs or dies there
    // never takes Home with it. A box that does not answer in time decodes in Home as before.
    suspend fun openPlayer(target: View): VideoEngine {
        val uri = Uri.fromFile(video.file)
        // The codec process is opt-in: on a 4K X96 its position query starved on the codec thread
        // and the film came up static. Home's own decoder is the path every device has proven.
        val remote = if (AerialSettings.videoCodecProcess) {
            VideoEngine.remote(context, uri, target, resumeAt, playing = true)
        } else {
            null
        }
        val engine = remote ?: VideoEngine.local(context, uri, resumeAt).also { attachEngine(it, target) }
        engine.onFirstFrame = {
            firstFrame = true
            frames++
            val at = engine.currentPosition
            notePosition(at)
            DiagLog.i("video wallpaper first frame: ${video.name}, position=$at ms")
        }
        engine.onVideoSize = { width, height ->
            DiagLog.i("video wallpaper output size: ${video.name}, ${width}x$height")
        }
        engine.onError = {
            DiagLog.i("video wallpaper failed: ${video.name}")
            releasePlayer("decoder error")
        }
        player = engine
        // Without this the decoder never starts: the old openPlayer() prepared the player itself, and
        // dropping the call here is what left every film on "probe no first frame" and Home static.
        engine.prepare()
        DiagLog.i("video wallpaper create: ${video.name}, resume=$resumeAt ms, backend=${if (remote != null) "codec-process" else "home"}")
        return engine
    }

    // Which view plays the film: a SurfaceView (the default: hardware plane, cheapest) or a
    // TextureView (GPU-composited, so screenshots and recordings show it). Keyed on the setting so
    // flipping it rebuilds the film on the other kind of view.
    val textureMode = AerialSettings.videoTextureView
    Box(Modifier.fillMaxSize()) {
        key(textureMode) {
            AndroidView(
            modifier = Modifier.fillMaxSize(),
            update = { view ->
                view.visibility = if (visible) View.VISIBLE else View.INVISIBLE
                view.alpha = 1f
            },
            factory = { ctx ->
                if (textureMode) {
                    TextureView(ctx).also { view ->
                        surface = view
                        view.visibility = if (visible) View.VISIBLE else View.INVISIBLE
                        view.alpha = 1f
                        surfaceGeneration++
                        // Android tears the texture down when the window goes away (an app opened
                        // over Home) and makes a new one on return: point the player at the new one,
                        // or Home comes back to a black rectangle.
                        view.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                            override fun onSurfaceTextureAvailable(st: android.graphics.SurfaceTexture, width: Int, height: Int) {
                                DiagLog.i("video wallpaper texture available: ${video.name}")
                                // 切换 App 再回来：贴图是新的、里面还没有帧，先把「首帧没到」标回来，
                                // 否则备用帧不显示，回桌面就会闪一下黑。
                                firstFrame = false
                                player?.attach(view)
                            }

                            override fun onSurfaceTextureSizeChanged(st: android.graphics.SurfaceTexture, width: Int, height: Int) = Unit

                            override fun onSurfaceTextureDestroyed(st: android.graphics.SurfaceTexture): Boolean {
                                DiagLog.i("video wallpaper texture destroyed: ${video.name}")
                                firstFrame = false
                                player?.detach()
                                scope.launch { cover.snapTo(0f) }
                                return true
                            }

                            override fun onSurfaceTextureUpdated(st: android.graphics.SurfaceTexture) = Unit
                        }
                    }
                } else {
                    SurfaceView(ctx).also { view ->
                        surface = view
                        view.visibility = if (visible) View.VISIBLE else View.INVISIBLE
                        view.alpha = 1f
                        surfaceGeneration++
                        // From Android 14 a detached Surface is retired by the framework; following the
                        // attachment is what keeps Home's own view from being torn down under it.
                        if (android.os.Build.VERSION.SDK_INT >= 34) {
                            runCatching { view.setSurfaceLifecycle(SurfaceView.SURFACE_LIFECYCLE_FOLLOWS_ATTACHMENT) }
                        }
                        view.holder.addCallback(object : android.view.SurfaceHolder.Callback {
                            override fun surfaceCreated(holder: android.view.SurfaceHolder) {
                                DiagLog.i("video wallpaper surface created: ${video.name}")
                                // 新的 surface 是空的：把「首帧没到」标回来，让备用帧先顶上。
                                firstFrame = false
                                player?.attach(view)
                            }

                            override fun surfaceChanged(holder: android.view.SurfaceHolder, format: Int, width: Int, height: Int) = Unit

                            override fun surfaceDestroyed(holder: android.view.SurfaceHolder) {
                                DiagLog.i("video wallpaper surface destroyed: ${video.name}")
                                firstFrame = false
                                player?.detach()
                                // The layer is gone as of this callback: close the hole in the same
                                // breath, or its empty buffer shows through for a frame or two.
                                scope.launch { cover.snapTo(0f) }
                            }
                        })
                    }
                }
            },
            onRelease = {
                player?.detach()
                surface = null
                surfaceGeneration++
                DiagLog.i("video wallpaper surface released: ${video.name}, generation=$surfaceGeneration")
            },
        )
        }
        // Until the first frame is on screen the texture holds nothing, and a Hisense VIDAA paints
        // that nothing green — once for the dock, and for the whole screen after Back re-creates
        // the texture. The film's own last frame stands in until the film is really there again;
        // the baked backdrop and the small still are only there when no frame was ever captured.
        if (!firstFrame && visible) {
            (Wallpapers.videoCover() ?: Wallpapers.backdrop ?: Wallpapers.fastStill())?.let { picture ->
                Image(
                    bitmap = picture,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }

    // Prove the player once, on Home's own surface. A timeout is retried: Home is still loading its
    // tiles in the first seconds and the window may not be up yet. Only a green picture is final.
    LaunchedEffect(video.id, surfaceGeneration) {
        if (!visible || refused) return@LaunchedEffect
        // Wait for a usable surface before the clock starts: a player with no surface renders
        // nothing, which used to look like a dead video.
        var ready = 0L
        while (ready < 10_000L) {
            val v = surface
            if (v != null && videoSurfaceReady(v)) break
            delay(120); ready += 120
        }
        val target = surface
        if (target == null || target.width <= 0) {
            DiagLog.i("video wallpaper no usable Home surface: ${video.name}")
            return@LaunchedEffect
        }
        var attempt = 0
        // Frames this device could not be read from at all: twice means its video plane cannot be
        // inspected, and the GPU path is the only one that can be trusted there.
        var unreadableFrames = 0
        while (attempt < 3) {
            attempt++
            firstFrame = false
            val p = player ?: openPlayer(target)
            p.playWhenReady = true
            val started = android.os.SystemClock.elapsedRealtime()
            // onRenderedFirstFrame fires once, not once per decoded frame.
            while (!firstFrame && android.os.SystemClock.elapsedRealtime() - started < 8_000L) delay(80)
            if (!firstFrame) {
                DiagLog.i("video wallpaper probe timeout: ${video.name}, attempt=$attempt after ${android.os.SystemClock.elapsedRealtime() - started} ms")
                releasePlayer("probe no first frame")
                delay(1_200)
                continue
            }
            val firstPosition = p.currentPosition
            delay(700)
            if (p.playbackState == VideoEngine.STATE_IDLE || !p.isPlaying || p.currentPosition <= firstPosition) {
                DiagLog.i("video wallpaper probe stalled: ${video.name}, attempt=$attempt first=$firstPosition current=${p.currentPosition}")
                releasePlayer("probe playback stalled")
                delay(1_200)
                continue
            }
            val frame = copyFrame(target)
            val green = frame != null && isGreen(frame)
            DiagLog.i("video wallpaper probe: ${video.name}, attempt=$attempt first=$firstPosition ms current=${p.currentPosition} result=${if (frame == null) "unreadable" else if (green) "green" else "ok"}")
            frame?.recycle()
            if (green) {
                // A driver that paints video green will do it again: never show this one.
                releasePlayer("green frame")
                refused = true
                cover.snapTo(0f)
                return@LaunchedEffect
            }
            if (frame == null) {
                // Unreadable: some boxes refuse PixelCopy outright. Once is bad luck, twice means
                // this device's hardware plane cannot be inspected at all — Hisense VIDAA is one,
                // and it paints that plane green. Switch to the GPU path for good and start over;
                // the view is rebuilt and this probe runs again on it.
                unreadableFrames++
                if (unreadableFrames >= 2 && !AerialSettings.videoTextureView) {
                    DiagLog.i("video wallpaper unreadable twice; switching to TextureView: ${video.name}")
                    releasePlayer("switch to TextureView")
                    AerialSettings.chooseVideoTextureView(true)
                    return@LaunchedEffect
                }
                releasePlayer("unreadable frame")
                delay(1_200)
                continue
            }
            proven = true
            // Keep the frame the film is really showing: the cover for every later return and for
            // the window background of a cold start, before any bake exists.
            captureCover(target)
            return@LaunchedEffect
        }
        DiagLog.i("video wallpaper gave up after $attempt attempts: ${video.name}")
        refused = true
        cover.snapTo(0f)
    }

    LaunchedEffect(visible, proven, refused, video.id) {
        if (refused || !proven) return@LaunchedEffect
        val target = surface
        if (visible) {
            val resumed = player
            val p = resumed ?: target?.let { openPlayer(it) }
            if (p == null) {
                DiagLog.i("video wallpaper resume without surface: ${video.name}")
                return@LaunchedEffect
            }
            if (p.playbackState == VideoEngine.STATE_IDLE) p.prepare()
            // Back from an app or the screensaver: put the player on the surface Home has now.
            // Only a fresh player is moved back to the kept place — seeking a running one rewound
            // the film (10 s of play became 0.4 s) and made it re-render, which is one black gap.
            target?.let {
                attachEngine(p, it)
                if (resumed == null && videoSurfaceReady(it) && resumeAt > 0) p.seekTo(resumeAt)
            }
            p.playWhenReady = true
            DiagLog.i("video wallpaper resume: ${video.name}, at=${p.currentPosition} ms")
            // The film must draw within two seconds of that, or the player is rebuilt on the place
            // kept: better a short black than a frozen one.
            val before = frames
            delay(2_000)
            if (frames == before && visible) {
                DiagLog.i("video wallpaper no frame after return: ${video.name}, rebuilding at $resumeAt ms")
                releasePlayer("no frame after return")
                val again = surface?.let { openPlayer(it) }
                again?.let { q ->
                    q.playWhenReady = true
                    val started = android.os.SystemClock.elapsedRealtime()
                    while (!q.isPlaying && android.os.SystemClock.elapsedRealtime() - started < 2_000L) delay(80)
                }
            }
            cover.animateTo(1f, tween(700, easing = Motion.EaseOut))
        } else {
            // Close the window's transparent hole FIRST. While the film plays, Compose draws nothing
            // over it (Pictures returns early once the cover is up), so the hardware video layer is
            // what shows through. The system tears that layer down on onPause — a few tens of ms
            // before this effect ran — and an empty layer reads as green on Amlogic and black
            // elsewhere. Capturing the cover before this was the bug: the copy, the scale and the
            // JPEG encode all happened with the hole still open.
            cover.snapTo(0f)
            // Now the picture can be taken at leisure: it is the cover Home returns to, and the
            // window background of the next cold start.
            surface?.let { captureCover(it) }
            // Detach from the window's surface before the window goes: the codec then lets go of a
            // surface that is about to die instead of discovering it dead on the way back.
            player?.let { keepPlace(it); it.pause(); it.detach() }
            DiagLog.i("video wallpaper background pause: ${video.name}, at=$resumeAt ms")
            if (releaseNow) {
                // The screensaver's own films need the decoder now, not in a minute.
                releasePlayer("screensaver")
                return@LaunchedEffect
            }
            delay(BACKGROUND_KEEP_MS)
            if (!visible) releasePlayer("background timeout")
        }
    }

    // A transparent window is only safe while the film really has a frame. As soon as the surface is
    // new (a destroyed one, a return, an app coming over Home) the film's view paints black — or
    // green on Amlogic — and that colour is what shows through the hole. Closing the hole with the
    // still picture the instant the frame is gone is what keeps that off the screen.
    LaunchedEffect(firstFrame) {
        if (!firstFrame) cover.snapTo(0f)
    }

    // Some TVs put Home back and report a frame before delivering SCREEN_ON. Retiring the old
    // binding once, with the cover up, is what stops the film coming back on a stale surface.
    DisposableEffect(video.id, context) {
        val filter = android.content.IntentFilter(android.content.Intent.ACTION_SCREEN_ON)
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(receiverContext: android.content.Context?, intent: android.content.Intent?) {
                DiagLog.i("video wallpaper screen on: ${video.name}")
                firstFrame = false
                val current = player ?: return
                surface?.let { attachEngine(current, it) }
                current.playWhenReady = true
            }
        }
        runCatching { context.registerReceiver(receiver, filter) }
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }

    DisposableEffect(video.id) {
        onDispose {
            releasePlayer("composition disposed")
            // Another wallpaper took over: Home's picture and plate must come back, or nothing is
            // drawn at all (a photo chosen after a video showed a black screen, 1.1.4).
            scope.launch { cover.snapTo(0f) }
        }
    }
}

/** Points the player at whichever kind of view Home is showing the film on. */
/** Points the engine at the view Home is showing the film on. */
private fun attachEngine(engine: VideoEngine, view: View) {
    when (view) {
        is TextureView -> engine.attach(view)
        is SurfaceView -> engine.attach(view)
    }
}


/** Whether the view can take frames yet: the window may not be up in Home's first seconds. */
private fun videoSurfaceReady(view: View): Boolean = when (view) {
    is TextureView -> view.isAvailable && view.width > 0 && view.height > 0
    is SurfaceView -> view.holder.surface.isValid && view.width > 0 && view.height > 0
    else -> false
}

/**
 * The frame the wallpaper is showing, small enough to weigh nothing.
 *
 * A TextureView hands it over directly; a SurfaceView needs PixelCopy, which some boxes refuse
 * outright (the caller then treats the picture as unreadable and plays the film anyway).
 */
private suspend fun copyFrame(view: View, edge: Int = 64): Bitmap? {
    if (view.width <= 0 || view.height <= 0) return null
    val width = edge
    val height = (view.height * width / view.width).coerceIn(1, edge)
    return when (view) {
        is TextureView -> {
            if (!view.isAvailable) return null
            runCatching { view.getBitmap(width, height) }.getOrNull()
        }
        is SurfaceView -> {
            // PixelCopy 是 API 24+：5.x/6.0 上抓不了视频帧，返回 null 让上层退化成纯色。
            if (Build.VERSION.SDK_INT < 24) return null
            if (!view.holder.surface.isValid) return null
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val result = suspendCancellableCoroutine { done ->
                runCatching {
                    PixelCopy.request(view, bitmap, { done.resume(it) }, Handler(Looper.getMainLooper()))
                }.onFailure { done.resume(-1) }
            }
            if (result == PixelCopy.SUCCESS) bitmap else {
                bitmap.recycle()
                null
            }
        }
        else -> null
    }
}

/**
 * Keeps the frame the film is really showing as the cover Home lays over that film's own surface
 * while the surface is new (a return, a cold start, a second visit before anything was baked).
 */
private suspend fun captureCover(view: View) {
    val frame = copyFrame(view, 960) ?: return
    try {
        if (isGreen(frame)) return
        Wallpapers.saveVideoCover(frame)
    } finally {
        frame.recycle()
    }
}

private fun isGreen(frame: Bitmap): Boolean {
    var green = 0
    var total = 0
    for (y in 0 until frame.height) for (x in 0 until frame.width) {
        val color = frame.getPixel(x, y)
        val red = (color shr 16) and 0xFF
        val g = (color shr 8) and 0xFF
        val blue = color and 0xFF
        total++
        if (g > 100 && g > red * 1.6f && g > blue * 1.3f) green++
    }
    return total > 0 && green * 100 / total >= 60
}
