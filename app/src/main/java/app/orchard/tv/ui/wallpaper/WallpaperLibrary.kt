package app.orchard.tv.ui.wallpaper

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.orchard.tv.R
import app.orchard.tv.settings.AerialSettings
import app.orchard.tv.settings.FocusStyle
import app.orchard.tv.ui.components.Pressable
import app.orchard.tv.ui.components.liquidGlass
import app.orchard.tv.ui.components.smoothBackground
import app.orchard.tv.ui.components.smoothBorder
import app.orchard.tv.ui.components.smoothCut
import app.orchard.tv.ui.components.LocalSlidingLens
import app.orchard.tv.ui.components.SlidingLensLayer
import app.orchard.tv.ui.components.SlidingLensState
import app.orchard.tv.ui.components.slidingLensTarget
import app.orchard.tv.ui.home.focusLens
import app.orchard.tv.ui.home.liquidRingScale
import app.orchard.tv.ui.home.rememberFocusGleam
import app.orchard.tv.ui.theme.Glyph
import app.orchard.tv.ui.theme.GlyphIcon
import app.orchard.tv.ui.theme.Palette
import app.orchard.tv.ui.theme.Type
import app.orchard.tv.wallpaper.AerialLibrary
import app.orchard.tv.wallpaper.ScreensaverVideos
import app.orchard.tv.wallpaper.Wallpaper
import app.orchard.tv.wallpaper.WallpaperKind
import app.orchard.tv.wallpaper.Wallpapers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** Focus previews only. OK on a picture saves it; Back dismisses and restores the saved wallpaper. */
@Composable
internal fun WallpaperLibrary(visible: Boolean, onDismiss: (Boolean) -> Unit) {
    if (!visible) return
    DisposableEffect(Unit) { onDispose { Wallpapers.preview(null) } }
    val context = LocalContext.current
    val aerials = remember(context) { AerialLibrary.entries(context) }
    val items = (Wallpapers.items.filter { it.id == Wallpapers.LIVE } + aerials + Wallpapers.items.filter { it.kind != WallpaperKind.Live })
        .filterNot { it.id == Wallpapers.POND || Wallpapers.libraryHidden(it.id) }
    val current = Wallpapers.selectedId
    var picking by remember { mutableStateOf(false) }
    val picked = remember { mutableStateListOf<String>() }
    var tab by remember { mutableStateOf(LibTab.Favourites) }
    val tabs = LibTab.entries
    val tabFocus = remember { LibTab.entries.associateWith { FocusRequester() } }
    val shown = if (tab == LibTab.Favourites) Wallpapers.favouriteItems() else items.filter { tabOf(it) == tab }
    val cardFocus = remember(shown.map { it.id }) { shown.associate { it.id to FocusRequester() } }
    // 收藏/删除按钮的 requester 提到网格层：按钮之间可以跨卡片左右移动，不再只在单卡内打转。
    val chipFocus = remember(shown.map { it.id }) {
        shown.associate { it.id to (FocusRequester() to FocusRequester()) }
    }
    fun favChipOf(id: String): FocusRequester = chipFocus.getValue(id).first
    fun delChipOf(id: String): FocusRequester = chipFocus.getValue(id).second
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    fun focusCard(index: Int) {
        if (index !in shown.indices) return
        scope.launch {
            val row = index / COLUMNS
            if (list.layoutInfo.visibleItemsInfo.none { it.index == row }) list.scrollToItem(row)
            withFrameNanos { }
            cardFocus.getValue(shown[index].id).requestFocus()
        }
    }
    /** 分类标签的左右：按一次走一格，到头循环。 */
    fun stepTab(forward: Boolean) {
        val step = if (forward) 1 else -1
        val next = tabs[((tabs.indexOf(tab) + step) % tabs.size + tabs.size) % tabs.size]
        tab = next
        runCatching { tabFocus.getValue(next).requestFocus() }
    }

    LaunchedEffect(Unit) {
        // 库是从「壁纸屏保」页上开的，那页还占着焦点树：只请求一次经常落空，焦点丢了以后
        // 按方向键就由系统去找最近的卡片，才出现「一按右键跳到视频壁纸」。多试几帧再确认一次。
        repeat(4) {
            withFrameNanos { }
            runCatching { tabFocus.getValue(LibTab.Favourites).requestFocus() }
            delay(16)
        }
        tab = LibTab.Favourites
    }
    LaunchedEffect(tab) {
        list.scrollToItem(0)
        withFrameNanos { }
        // 换分类后卡片整批重建，焦点容易悬空；收回到当前分类上，键盘才不会从「没有焦点」开始找卡片。
        runCatching { tabFocus.getValue(tab).requestFocus() }
    }
    fun close(applied: Boolean = false) { Wallpapers.preview(null); onDismiss(applied) }
    fun delete(id: String) {
        when {
            id.startsWith(Wallpapers.VIDEO_PREFIX) -> {
                if (ScreensaverVideos.delete(context, id.removePrefix(Wallpapers.VIDEO_PREFIX))) Wallpapers.videosChanged()
            }
            id.startsWith("daily:") && id != Wallpapers.LATEST_DAILY -> Wallpapers.deleteDaily(id)
            Wallpapers.items.any { it.id == id && it.kind == WallpaperKind.Photo && it.id != Wallpapers.ROTATE_PHOTOS } -> Wallpapers.deletePhoto(id)
            else -> Wallpapers.hideFromLibrary(id)
        }
        Wallpapers.preview(null)
        picked.remove(id)
        // Keep focus on a stable control when the focused card itself is removed.
        tabFocus.getValue(tab).requestFocus()
    }
    BackHandler {
        if (picking) { picking = false; picked.clear() } else close()
    }
    Box(Modifier.fillMaxSize()) {
        // 一条会滑动的液态透镜：卡片和卡片下的收藏/删除按钮都报给同一个宿主，
        // 由最上层画这一片玻璃，换焦点时从旧格滑到新格。
        val lens = remember { SlidingLensState() }
        CompositionLocalProvider(LocalSlidingLens provides lens) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.18f))
            .pointerInput(Unit) { detectTapGestures { close() } })
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                Modifier.width(760.dp).height(470.dp)
                    .liquidGlass(24.dp, snapshotKey = Wallpapers.shownFrosted)
                    .pointerInput(Unit) { detectTapGestures { } }
                    .padding(horizontal = 24.dp, vertical = 20.dp)
                    .focusProperties { onExit = { cancelFocusChange() } }.focusGroup(),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    BasicText(if (picking) "已选 ${picked.size} 张" else stringResource(R.string.wp_library),
                        style = Type.Headline.copy(color = Color.White))
                    Spacer(Modifier.weight(1f))
                    if (picking) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            LibChip("收藏", enabled = picked.any(::canFavourite)) {
                                items.filter { it.id in picked && canFavourite(it.id) }.forEach(Wallpapers::toggleFavourite)
                            }
                            LibChip("删除", enabled = picked.any(::canDelete)) {
                                picked.toList().filter(::canDelete).forEach(::delete)
                                picked.clear(); picking = false
                            }
                            LibChip("退出") { picking = false; picked.clear(); tabFocus.getValue(tab).requestFocus() }
                        }
                    } else BasicText("当前：${Wallpapers.resolve(current)?.title ?: "—"}",
                        style = Type.Caption.copy(color = Color.White.copy(alpha = 0.65f)))
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    tabs.forEachIndexed { i, t ->
                        LibChip(t.label, on = t == tab,
                            modifier = Modifier.focusProperties {
                                left = tabFocus.getValue(tabs[(i + tabs.size - 1) % tabs.size])
                                right = tabFocus.getValue(tabs[(i + 1) % tabs.size])
                                down = FocusRequester.Cancel
                            },
                            onFocused = { tab = t },
                            onDown = { if (t == tab) focusCard(0) },
                            onHorizontal = { forward -> stepTab(forward) },
                            focusRequester = tabFocus.getValue(t)) { tab = t }
                    }
                }
                Spacer(Modifier.height(6.dp))
                if (shown.isEmpty()) {
                    Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                        BasicText("这一类还没有壁纸", style = Type.Body.copy(color = Color.White.copy(alpha = 0.65f)))
                    }
                } else {
                    // Padding belongs inside the scroll viewport so enlarged top/edge cards remain visible.
                    LazyColumn(Modifier.fillMaxWidth().weight(1f), state = list,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(shown.chunked(COLUMNS), key = { row -> row.first().id }) { row ->
                            val start = shown.indexOf(row.first())
                            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                row.forEachIndexed { column, wp ->
                                    val index = start + column
                                    val previous = row[(column + row.size - 1) % row.size]
                                    val next = row[(column + 1) % row.size]
                                    LibraryCard(wp, wp.id == current ||
                                        (current == Wallpapers.LIVE && wp.id == AerialLibrary.PREFIX + Wallpapers.liveSpot()?.first),
                                        picking, wp.id in picked, cardFocus.getValue(wp.id),
                                        favFocus = chipFocus.getValue(wp.id).first,
                                        deleteFocus = chipFocus.getValue(wp.id).second,
                                        leftChip = shown.getOrNull(index - 1)?.let { favChipOf(it.id) },
                                        rightChip = shown.getOrNull(index + 1)?.let { favChipOf(it.id) },
                                        modifier = Modifier.focusProperties {
                                            left = cardFocus.getValue(previous.id)
                                            right = cardFocus.getValue(next.id)
                                            up = if (index < COLUMNS) tabFocus.getValue(tab) else FocusRequester.Cancel
                                        },
                                        onUp = { if (index < COLUMNS) tabFocus.getValue(tab).requestFocus() else focusCard(index - COLUMNS) },
                                        onDown = { focusCard((index + COLUMNS).coerceAtMost(shown.lastIndex)) },
                                        onSide = { forward ->
                                            focusCard(if (forward) (index + 1).coerceAtMost(shown.lastIndex) else (index - 1).coerceAtLeast(0))
                                        },
                                        onFocus = { Wallpapers.preview(wp.id) },
                                        onClick = {
                                            if (picking) { if (!picked.remove(wp.id)) picked.add(wp.id) }
                                            else {
                                                if (wp.id.startsWith(AerialLibrary.PREFIX) && wp.id != Wallpapers.LIVE) Wallpapers.selectAerial(wp.id) else Wallpapers.select(wp.id)
                                                close(applied = true)
                                            }
                                        },
                                        onLongClick = { picking = true; if (wp.id !in picked) picked.add(wp.id) },
                                        onFavourite = { Wallpapers.toggleFavourite(wp) },
                                        onDelete = { delete(wp.id) })
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                BasicText(if (picking) "确定键勾选或取消，返回键退出多选" else Wallpapers.previewNote ?: "共 ${shown.size} 张 · 下键选图片，确定应用，长按多选，返回退出",
                    style = Type.Caption.copy(color = Color.White.copy(alpha = 0.65f)))
            }
        }
        SlidingLensLayer(lens, Modifier.fillMaxSize().zIndex(40f))
        }
    }
}

private val CARD_W = 162.dp
private val CARD_H = 91.dp
private const val COLUMNS = 4
private enum class LibTab(val label: String) { Favourites("收藏"), Live("航拍"), Daily("每日精选"), Photo("图片壁纸"), Video("视频壁纸"), Other("其它") }
private fun tabOf(wp: Wallpaper): LibTab = when (wp.kind) {
    WallpaperKind.Live -> LibTab.Live
    WallpaperKind.Daily -> LibTab.Daily
    WallpaperKind.Video -> LibTab.Video
    WallpaperKind.Photo, WallpaperKind.Theme, WallpaperKind.Source, WallpaperKind.Builtin -> LibTab.Photo
    else -> LibTab.Other
}
private fun canFavourite(id: String) = id.isNotBlank()
private fun canDelete(id: String) = id.isNotBlank()

@Composable
private fun LibraryCard(
    wp: Wallpaper, isCurrent: Boolean, picking: Boolean, picked: Boolean,
    focusRequester: FocusRequester, modifier: Modifier,
    favFocus: FocusRequester, deleteFocus: FocusRequester,
    leftChip: FocusRequester?, rightChip: FocusRequester? = null,
    onUp: () -> Unit, onDown: () -> Unit, onSide: (Boolean) -> Unit,
    onFocus: () -> Unit, onClick: () -> Unit, onLongClick: () -> Unit,
    onFavourite: () -> Unit, onDelete: () -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val cardW = with(density) { CARD_W.roundToPx() }
    val cardH = with(density) { CARD_H.roundToPx() }
    val corner = with(density) { 12.dp.toPx() }
    val favourite = canFavourite(wp.id) && Wallpapers.isFavourite(wp.id)
    val deletable = canDelete(wp.id)
    val aerial = wp.id.startsWith(AerialLibrary.PREFIX) && wp.id != Wallpapers.LIVE
    LaunchedEffect(wp.id) {
        if (aerial) AerialLibrary.poster(context, wp.id)
    }
    val posterState = if (aerial) AerialLibrary.posterState(wp.id) else null
    val cachedPoster = if (aerial) AerialLibrary.cachedPoster(wp.id) else null
    val thumb by produceState<ImageBitmap?>(null, wp.id, cardW, cardH, cachedPoster) {
        value = withContext(Dispatchers.Default) {
            val bitmap = if (aerial) cachedPoster else Wallpapers.thumbnail(wp.id)
            bitmap?.let { smoothCut(it, cardW, cardH, corner).asImageBitmap() }
        }
    }
    var held by remember(wp.id) { mutableStateOf(false) }
    var holdJob by remember(wp.id) { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()
    DisposableEffect(wp.id) { onDispose { holdJob?.cancel() } }
    // Sibling focus targets: action buttons never disappear when the picture loses direct focus.
    Column(Modifier.width(CARD_W)) {
        Pressable(onClick = onClick, focusRequester = focusRequester,
            modifier = modifier.slidingLensTarget(12.dp).focusProperties {
                if (!picking) down = when { canFavourite(wp.id) -> favFocus; deletable -> deleteFocus; else -> FocusRequester.Default }
            }.onFocusChanged { if (!it.hasFocus) { holdJob?.cancel(); held = false } },
            focusedScale = 1.04f,
            onKey = { e ->
                if (e.key == Key.DirectionLeft || e.key == Key.DirectionRight) {
                    if (e.type == KeyEventType.KeyDown) onSide(e.key == Key.DirectionRight)
                    true
                } else if (e.key == Key.DirectionUp) {
                    if (e.type == KeyEventType.KeyDown) onUp()
                    true
                } else if (e.key == Key.DirectionDown && (picking || (!canFavourite(wp.id) && !deletable))) {
                    if (e.type == KeyEventType.KeyDown) onDown()
                    true
                } else if (e.key != Key.DirectionCenter && e.key != Key.Enter) false
                else when (e.type) {
                    KeyEventType.KeyDown -> {
                        if (e.nativeKeyEvent.repeatCount == 0) {
                            held = false; holdJob?.cancel()
                            holdJob = scope.launch { delay(600); held = true; onLongClick() }
                        }
                        false
                    }
                    KeyEventType.KeyUp -> { holdJob?.cancel(); holdJob = null; if (held) { held = false; true } else false }
                    else -> false
                }
            }) { state ->
            LaunchedEffect(state.focused) { if (state.focused) onFocus() }
            // 液态透镜样式下也要留一圈淡描边（和全站一样乘 liquidRingScale），再给卡片自己叠一层透镜。
            // 以前这里描边直接归零、只指望上层那片滑动透镜，结果常常只剩放大、看不见高光。
            val cardRing = if (AerialSettings.focusStyle == FocusStyle.LiquidLens) 0.55f * liquidRingScale else 1f
            Box(Modifier.size(CARD_W, CARD_H)
                .smoothBackground(if (thumb == null) Palette.Fill else Color.Transparent, 12.dp)
                .focusLens(state.focused, 12.dp, rememberFocusGleam(state.focused), onTop = true)) {
                thumb?.let { image -> Canvas(Modifier.fillMaxSize()) {
                    drawImage(image, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()), filterQuality = FilterQuality.Medium)
                } }
                if (aerial && thumb == null) BasicText(
                    stringResource(if (posterState == AerialLibrary.PosterState.Failed) R.string.wp_poster_failed else R.string.wp_poster_loading),
                    style = Type.Caption.copy(color = Color.White.copy(alpha = 0.8f)),
                    modifier = Modifier.align(Alignment.Center),
                )
                Box(Modifier.fillMaxSize().smoothBorder(if (state.focused) 1.5.dp else 1.dp,
                    if (state.focused) Color.White.copy(alpha = cardRing) else if (isCurrent) Color(0xFFFF963C) else Palette.Hairline, 12.dp))
                if (isCurrent && !picking) Box(Modifier.align(Alignment.TopEnd).padding(9.dp).size(9.dp).clip(CircleShape).background(Color(0xFFFF963C)))
                if (favourite) BasicText("♥", style = Type.Caption.copy(color = Color(0xFFFF6B81)), modifier = Modifier.align(Alignment.TopStart).padding(6.dp))
                if (wp.kind == WallpaperKind.Live || wp.kind == WallpaperKind.Video)
                    GlyphIcon(Glyph.Play, Color.White, 20.dp, Modifier.align(Alignment.BottomStart).padding(6.dp))
                if (picking) Box(Modifier.align(Alignment.TopStart).padding(6.dp).size(22.dp).clip(CircleShape)
                    .background(if (picked) Color(0xFFFF963C) else Color.Black.copy(alpha = 0.35f))
                    .smoothBorder(1.dp, Color.White.copy(alpha = if (picked) 0f else 0.3f), 11.dp), contentAlignment = Alignment.Center) {
                    if (picked) GlyphIcon(Glyph.Check, Color.White, 13.dp)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        BasicText(wp.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = Type.Caption.copy(color = Color.White.copy(alpha = 0.85f)))
        // Reserve the action row even for immutable built-in entries: rows never jump on focus.
        Row(Modifier.height(30.dp).padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (!picking && canFavourite(wp.id)) LibChip(if (favourite) "已收藏" else "收藏", small = true, on = favourite,
                focusRequester = favFocus, modifier = Modifier.focusProperties {
                    up = focusRequester
                    right = if (deletable) deleteFocus else favFocus
                    left = leftChip ?: favFocus
                }, onDown = onDown,
                onHorizontal = { forward ->
                    if (forward) {
                        if (deletable) deleteFocus.requestFocus() else favFocus.requestFocus()
                    } else (leftChip ?: favFocus).requestFocus()
                }, onClick = onFavourite)
            if (!picking && deletable) LibChip("删除", small = true, focusRequester = deleteFocus,
                modifier = Modifier.focusProperties {
                    up = focusRequester
                    left = favFocus
                    right = rightChip ?: deleteFocus
                }, onDown = onDown,
                onHorizontal = { forward ->
                    if (forward) (rightChip ?: deleteFocus).requestFocus() else favFocus.requestFocus()
                }, onClick = onDelete)
        }
    }
}

@Composable
private fun LibChip(
    label: String, enabled: Boolean = true, small: Boolean = false, on: Boolean = false,
    modifier: Modifier = Modifier, focusRequester: FocusRequester? = null,
    onDown: (() -> Unit)? = null, onFocused: (() -> Unit)? = null,
    onHorizontal: ((Boolean) -> Unit)? = null,
    onClick: () -> Unit,
) {
    Pressable(onClick = onClick, modifier = modifier.slidingLensTarget(8.dp), enabled = enabled, focusRequester = focusRequester, focusedScale = 1.02f,
        onKey = { event ->
            val forward = when (event.key) {
                Key.DirectionRight -> true
                Key.DirectionLeft -> false
                else -> null
            }
            if (forward != null && onHorizontal != null) {
                if (event.type == KeyEventType.KeyDown) onHorizontal(forward)
                true
            } else if (event.key == Key.DirectionDown && onDown != null) {
                if (event.type == KeyEventType.KeyDown) onDown()
                true
            } else false
        }) { state ->
        LaunchedEffect(state.focused) { if (state.focused) onFocused?.invoke() }
        val chipRing = if (AerialSettings.focusStyle == FocusStyle.LiquidLens) 0.55f * liquidRingScale else 1f
        Box(Modifier.height(if (small) 26.dp else 32.dp).clip(RoundedCornerShape(8.dp))
            .smoothBackground(if (state.focused) Color.White.copy(alpha = 0.18f) else Color.Transparent, 8.dp)
            .smoothBorder(1.5.dp,
                Color.White.copy(alpha = if (!enabled) 0.1f else if (state.focused) 0.85f * chipRing else if (on) 0.4f else 0.2f), 8.dp)
            .focusLens(state.focused, 8.dp, rememberFocusGleam(state.focused))
            .padding(horizontal = if (small) 8.dp else 10.dp), contentAlignment = Alignment.Center) {
            BasicText(label, style = (if (small) Type.Caption else Type.Body).copy(
                color = if (!enabled) Color.White.copy(alpha = 0.4f) else if (on) Color(0xFFFF963C) else Color.White))
        }
    }
}
