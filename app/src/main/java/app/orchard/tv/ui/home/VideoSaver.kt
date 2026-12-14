package app.orchard.tv.ui.home

import android.os.SystemClock
import android.view.SurfaceHolder
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import app.orchard.tv.ui.components.FilmSlot
import app.orchard.tv.system.DiagLog
import app.orchard.tv.wallpaper.ScreensaverVideo
import app.orchard.tv.wallpaper.Wallpapers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.withContext

/**
 * A local, silent playlist, shared by Home and AerialDream. An empty or broken set falls back.
 * Over the owner's video wallpaper it goes on from it: the wallpaper's films in its order, from the
 * film and moment it is at (HomeVideo.start), and Home comes back on where it got to
 * (VideoSaverFrames), so wallpaper and screensaver are one film, as with the aerials. Over any
 * other wallpaper, all the videos shuffled.
 */
@Composable
internal fun VideoSaver(steps: SharedFlow<Int>, leaving: Boolean = false, onUnavailable: () -> Unit) {
    val context = LocalContext.current
    // 选定了具体一条视频：只放它，循环播完再从头放。
    // 屏保库的焦点预览优先：停在库的某条视频卡上，屏保临时只放那条。
    val pickedFilm = Wallpapers.saverPreviewFilm ?: Wallpapers.saverVideoFilm()
    val rotates = Wallpapers.saverRotates()
    val wallpaper = remember { Wallpapers.isVideo() }
    // 承接桌面画面只在「跟着桌面壁纸放的那一套」时成立：
    // 选定了具体一条、或明确选了整池轮播，屏保放的就不是桌面正在放的那一套。
    val follows = wallpaper && pickedFilm == null && !rotates
    // follows 变化时重取桌面进度：屏保库里预览完一条回分类行，承接要从桌面正在放的位置接上，
    // 不是从头放（remember 不带 key 会留在进库那一刻的快照上）。
    val start = remember(follows) { if (follows) HomeVideo.start() else null }
    // pickedFilm / rotates 当 key：屏保库的焦点预览在视频之间切换时，播放列表要跟着重算，
    // 不然停在另一条卡上背景还在放原来那条。
    val films by produceState<List<ScreensaverVideo>?>(null, pickedFilm, rotates) {
        value = withContext(Dispatchers.IO) {
            when {
                pickedFilm != null -> Wallpapers.saverVideoPool().filter { it.id == pickedFilm }
                // 明确选「轮播」：整池（手机上传的全部视频）依次放。
                rotates -> Wallpapers.saverVideoPool()
                else -> (if (wallpaper) Wallpapers.videoFilms() else emptyList())
                    .ifEmpty { Wallpapers.saverVideoPool().shuffled() }
            }
        }
    }
    LocalFilms(films, start, follows = follows, leaving, steps, onUnavailable)
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun LocalFilms(
    films: List<ScreensaverVideo>?,
    start: Pair<String, Long>?,
    /** Over the owner's video wallpaper: Home comes back on where this got to. */
    follows: Boolean,
    leaving: Boolean,
    steps: SharedFlow<Int>,
    onUnavailable: () -> Unit,
) {
    val context = LocalContext.current
    val player = remember {
        // As AerialSaver does: Home's wallpaper film starts again as Home resumes for a moment
        // under the dream, and would hold the decoder this film needs (TCL MT5879).
        LiveFilm.onHome?.letDecoderGo()
        ExoPlayer.Builder(context).setLoadControl(
            DefaultLoadControl.Builder().setTargetBufferBytes(12 * 1024 * 1024)
                .setBufferDurationsMs(5_000, 15_000, 500, 1_000).build(),
        ).build().apply {
            // 视频壁纸音量（屏保侧设置）：自定义视频屏保跟航拍屏保同一根音量条。
            // 音量 0 才禁用音轨（老行为）；有音量时音轨保持启用，靠音量控制大小。
            volume = app.orchard.tv.settings.AerialSettings.effectiveSaverVideoVolume / 100f
            if (app.orchard.tv.settings.AerialSettings.effectiveSaverVideoVolume == 0) {
                trackSelectionParameters = trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true).build()
            }
            repeatMode = Player.REPEAT_MODE_ALL
            videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT
        }
    }
    // 视频壁纸音量（屏保侧）：屏保进行中调音量条实时跟随，不重播。
    LaunchedEffect(app.orchard.tv.settings.AerialSettings.effectiveSaverVideoVolume) {
        player.volume = app.orchard.tv.settings.AerialSettings.effectiveSaverVideoVolume / 100f
    }
    val leavingNow by rememberUpdatedState(leaving)
    var attempt by remember { mutableIntStateOf(0) }
    var playing by remember { mutableStateOf(false) }
    var aspect by remember { mutableFloatStateOf(16f / 9f) }
    // Films that have shown a frame this time: a pause in one of those is not a broken file.
    val shown = remember { HashSet<String>() }

    fun skip(step: Int) {
        if (player.mediaItemCount == 0) return
        if (step < 0) player.seekToPreviousMediaItem() else player.seekToNextMediaItem()
        if (player.playbackState == Player.STATE_IDLE) player.prepare()
    }
    fun failed() {
        playing = false
        if (player.mediaItemCount <= 1) { onUnavailable(); return }
        // Only this session's queue changes. Never delete a film because one decoder rejected it.
        player.removeMediaItem(player.currentMediaItemIndex)
        player.prepare()
        attempt++
    }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                playing = true
                player.currentMediaItem?.mediaId?.let(shown::add)
                DiagLog.i("local screensaver first frame: ${player.currentMediaItem?.mediaId}")
            }
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) aspect = videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height
            }
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                // A film that ended hands over without a gap, and a single film starting over
                // (REPEAT) may render no new first frame (it does on Xiaomi MiTV-MFTR0).
                if (reason != Player.MEDIA_ITEM_TRANSITION_REASON_AUTO && reason != Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) playing = false
                attempt++
            }
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_BUFFERING) playing = false
                else if (playbackState == Player.STATE_READY && player.isPlaying) playing = true
            }
            override fun onPlayerError(error: PlaybackException) {
                DiagLog.i("local screensaver failed: ${error.errorCodeName}")
                failed()
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
            // The dream's window goes with no fade first: its last picture now, before Home is back.
            if (follows) VideoSaverFrames.apply()
        }
    }
    // Over the owner's video wallpaper: every SAVER_PICTURE_EVERY_MS the key frame of where this is
    // becomes the picture Home comes back on (VideoSaverFrames). Ahead by half a beat and the
    // decoding's time, so the one kept is as often just ahead of where the screensaver is as just
    // behind; at once on another film (a skip, the next in turn). Less often after a while.
    if (follows) LaunchedEffect(Unit) {
        VideoSaverFrames.latest = null
        val began = SystemClock.uptimeMillis()
        var next = began + FIRST_PICTURE_MS
        var madeOf: String? = null
        while (true) {
            delay(FILM_LOOK_MS)
            if (!player.isPlaying) continue
            val film = player.currentMediaItem?.mediaId ?: continue
            val now = SystemClock.uptimeMillis()
            if (now < next && film == madeOf) continue
            val beat = if (now - began < PICTURE_FAST_FOR_MS) PICTURE_EVERY_MS else PICTURE_SLOW_MS
            next = maxOf(next + beat, now + beat / 2)
            madeOf = film
            val at = player.currentPosition + beat / 2 + PICTURE_DECODE_MS
            VideoSaverFrames.make(context, film, at)?.let { if (!leavingNow) VideoSaverFrames.latest = it }
        }
    }
    // Home's own screensaver fades out over Home: the picture is swapped as the fade begins, not
    // under the fading film once it is over.
    LaunchedEffect(leaving) { if (leaving && follows) VideoSaverFrames.apply() }
    // The list is read off the main thread, but the film's view is there from the first frame: a
    // SurfaceView added to the dream's window after its first frame never got a surface, and the
    // film played into nothing, a black screen (TCL MT5879, Android 11, issue #609). AerialSaver's
    // view is in the first frame, which is why the aerial screensaver showed.
    LaunchedEffect(films) {
        val list = films ?: return@LaunchedEffect
        DiagLog.i("local screensaver: ${list.size} films")
        if (list.isEmpty()) { onUnavailable(); return@LaunchedEffect }
        val first = list.indexOfFirst { it.id == start?.first }
        if (first >= 0) DiagLog.i("local screensaver goes on from the wallpaper: ${start?.first} at ${start?.second} ms")
        player.setMediaItems(
            list.map { MediaItem.Builder().setUri(it.file.toUri()).setMediaId(it.id).build() },
            first.coerceAtLeast(0),
            if (first >= 0) start?.second ?: 0L else 0L,
        )
        player.prepare()
        player.playWhenReady = true
    }
    LaunchedEffect(steps) { steps.collect { skip(it) } }
    LaunchedEffect(attempt, playing, films != null) {
        if (films == null || playing) return@LaunchedEffect
        delay(8_000)
        // Only a film that never showed is dropped. One that played once and was then taken for a
        // stall ended the owner's videos for the photos after one pass (Sony 85X95EK, issue #659).
        if (player.currentMediaItem?.mediaId in shown) DiagLog.i("local screensaver: no new frame for 8 s from a film that played; kept")
        else failed()
    }
    Box(Modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.align(Alignment.Center).aspectRatio(aspect),
            factory = { ctx ->
                FilmSlot(ctx).also {
                    it.surface.holder.addCallback(object : SurfaceHolder.Callback {
                        override fun surfaceCreated(holder: SurfaceHolder) = DiagLog.i("local screensaver surface created")
                        override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) = Unit
                        override fun surfaceDestroyed(holder: SurfaceHolder) = DiagLog.i("local screensaver surface destroyed")
                    })
                    player.setVideoSurfaceView(it.surface)
                }
            },
            onRelease = { player.clearVideoSurfaceView(it.surface) },
        )
    }
}

/** The first picture of where the screensaver is, once its film has settled. */
private const val FIRST_PICTURE_MS = 1_500L
/** How often a picture of where the screensaver is, at first, then after a while (as SaverFrames). */
private const val PICTURE_EVERY_MS = 5_000L
private const val PICTURE_FAST_FOR_MS = 10 * 60_000L
private const val PICTURE_SLOW_MS = 15_000L
/** About what decoding a key frame in the app takes (1080p, TCL MT5879 and Xiaomi MiTV-MFTR0). */
private const val PICTURE_DECODE_MS = 800L
/** How often the loop looks for the screensaver going on to another film. */
private const val FILM_LOOK_MS = 500L
