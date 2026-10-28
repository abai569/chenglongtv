package app.orchard.tv.ui.home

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
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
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
    var player by remember { mutableStateOf<ExoPlayer?>(null) }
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

    /** The place to continue from, never past the film's end: a paused player with its surface
     *  gone reported 20355 ms for a 14 s film on a TCL, and then never drew a frame again. */
    fun keepPlace(p: ExoPlayer) {
        val duration = p.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0L
        val at = p.currentPosition
        resumeAt = if (duration > 0) at.coerceIn(0L, (duration - 1_000L).coerceAtLeast(0L)) else at.coerceAtLeast(0L)
    }

    fun releasePlayer(reason: String) {
        player?.let { p ->
            keepPlace(p)
            DiagLog.i("video wallpaper release: ${video.name}, reason=$reason, at=$resumeAt ms")
            p.release()
        }
        player = null
    }

    // Decoder fallback: the Hisense VIDAA firmware's first video decoder refuses some files with
    // ERROR_CODE_DECODER_INIT_FAILED, and the film then restarted forever from zero. Letting the
    // renderers fall back to another decoder is what turns that into a playable film (1.2.6).
    fun openPlayer(target: View): ExoPlayer =
        ExoPlayer.Builder(context, DefaultRenderersFactory(context).setEnableDecoderFallback(true)).build().apply {
        videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT
        volume = 0f
        repeatMode = Player.REPEAT_MODE_ONE
        setMediaItem(MediaItem.fromUri(Uri.fromFile(video.file)), resumeAt)
        addListener(object : Player.Listener {
            override fun onRenderedFirstFrame() {
                firstFrame = true
                frames++
                DiagLog.i("video wallpaper first frame: ${video.name}, position=${currentPosition} ms")
            }

            override fun onPlayerError(error: PlaybackException) {
                DiagLog.i("video wallpaper failed: ${error.errorCodeName}, ${video.name}")
                releasePlayer("decoder error")
            }
        })
        attachVideo(this, target)
        prepare()
        player = this
        DiagLog.i("video wallpaper create: ${video.name}, resume=$resumeAt ms")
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
                                player?.setVideoTextureView(view)
                            }

                            override fun onSurfaceTextureSizeChanged(st: android.graphics.SurfaceTexture, width: Int, height: Int) = Unit

                            override fun onSurfaceTextureDestroyed(st: android.graphics.SurfaceTexture): Boolean {
                                DiagLog.i("video wallpaper texture destroyed: ${video.name}")
                                player?.clearVideoTextureView(view)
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
                        view.holder.addCallback(object : android.view.SurfaceHolder.Callback {
                            override fun surfaceCreated(holder: android.view.SurfaceHolder) {
                                DiagLog.i("video wallpaper surface created: ${video.name}")
                                player?.setVideoSurfaceView(view)
                            }

                            override fun surfaceChanged(holder: android.view.SurfaceHolder, format: Int, width: Int, height: Int) = Unit

                            override fun surfaceDestroyed(holder: android.view.SurfaceHolder) {
                                DiagLog.i("video wallpaper surface destroyed: ${video.name}")
                                player?.clearVideoSurfaceView(view)
                            }
                        })
                    }
                }
            },
            onRelease = {
                player?.let { p -> detachVideo(p, it) }
                surface = null
                surfaceGeneration++
                DiagLog.i("video wallpaper surface released: ${video.name}, generation=$surfaceGeneration")
            },
        )
        }
        // Until the first frame is on screen the texture holds nothing, and a Hisense VIDAA paints
        // that nothing green — once for the dock, and for the whole screen after Back re-creates
        // the texture. The wallpaper's own picture stands in until the film is really there.
        if (!firstFrame && visible) {
            Wallpapers.backdrop?.let { picture ->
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
            if (p.playbackState == Player.STATE_IDLE || !p.isPlaying || p.currentPosition <= firstPosition) {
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
            val p = player ?: target?.let { openPlayer(it) }
            if (p == null) {
                DiagLog.i("video wallpaper resume without surface: ${video.name}")
                return@LaunchedEffect
            }
            if (p.playbackState == Player.STATE_IDLE) p.prepare()
            // Back from an app or the screensaver: put the player on the surface Home has now, and
            // continue from the place that was kept (a stale position or a dead surface left Home
            // black and the film frozen on a TCL, 1.1.3).
            target?.let {
                attachVideo(p, it)
                if (videoSurfaceReady(it) && resumeAt > 0) p.seekTo(resumeAt)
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
            // Keep the place for the return, and let the log tell it.
            player?.let { keepPlace(it); it.pause() }
            // Entering the screensaver must hide Home immediately. Keep the decoder and position so
            // returning can resume without another probe or a black restart.
            cover.snapTo(0f)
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
private fun attachVideo(player: ExoPlayer, view: View) {
    when (view) {
        is TextureView -> player.setVideoTextureView(view)
        is SurfaceView -> player.setVideoSurfaceView(view)
    }
}

private fun detachVideo(player: ExoPlayer, view: View) {
    when (view) {
        is TextureView -> player.clearVideoTextureView(view)
        is SurfaceView -> player.clearVideoSurfaceView(view)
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
private suspend fun copyFrame(view: View): Bitmap? {
    val width = 64
    if (view.width <= 0 || view.height <= 0) return null
    val height = (view.height * width / view.width).coerceIn(1, 64)
    return when (view) {
        is TextureView -> {
            if (!view.isAvailable) return null
            runCatching { view.getBitmap(width, height) }.getOrNull()
        }
        is SurfaceView -> {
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
