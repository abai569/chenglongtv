package app.orchard.tv.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.orchard.tv.R
import app.orchard.tv.apps.AppEntry
import app.orchard.tv.apps.CustomIcons
import app.orchard.tv.apps.SourceDevice
import app.orchard.tv.apps.SourceLooks
import app.orchard.tv.apps.Folder
import app.orchard.tv.ui.components.Pressable
import app.orchard.tv.ui.components.consumeTaps
import app.orchard.tv.ui.components.dismissOnTap
import app.orchard.tv.ui.components.liquidGlass
import app.orchard.tv.settings.AerialSettings
import app.orchard.tv.ui.components.smoothBackground
import app.orchard.tv.ui.components.smoothBorder
import app.orchard.tv.ui.components.smoothCut
import app.orchard.tv.ui.theme.Glyph
import app.orchard.tv.ui.theme.GlyphIcon
import app.orchard.tv.ui.theme.Motion
import app.orchard.tv.ui.theme.Palette
import app.orchard.tv.ui.theme.Type
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** Keeps the last non-null value, so an overlay still has its content while it animates out. */
@Composable
fun <T : Any> rememberLatest(value: T?): T? {
    val holder = remember { arrayOfNulls<Any>(1) }
    if (value != null) holder[0] = value
    @Suppress("UNCHECKED_CAST")
    return holder[0] as T?
}

/** A row in a glass menu: transparent at rest, the tvOS white plate when focused. */
@Composable
fun MenuRow(
    glyph: Glyph,
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
    destructive: Boolean = false,
    trailing: String? = null,
    trailingDot: androidx.compose.ui.graphics.Color? = null,
    upRequester: FocusRequester? = null,
    downRequester: FocusRequester? = null,
    /** 聚焦时回调：菜单用它记录当前行，做上下循环。 */
    onFocused: (() -> Unit)? = null,
) {
    val keyMod = if (upRequester == null && downRequester == null) modifier
        else modifier.focusProperties {
            if (upRequester != null) up = upRequester
            if (downRequester != null) down = downRequester
        }
    Pressable(onClick = onClick, focusRequester = focusRequester, focusedScale = 1.03f, modifier = keyMod.fillMaxWidth()) { state ->
        if (onFocused != null) {
            LaunchedEffect(state.focused) { if (state.focused) onFocused() }
        }
        val bg by animateColorAsState(
            if (state.focused) Palette.Focus else Color.Transparent, tween(140, easing = Motion.EaseOut), label = "row-bg",
        )
        val fg = when {
            state.focused -> if (destructive) Color(0xFFD70015) else Palette.OnFocus
            destructive -> Palette.Red
            else -> Palette.Label
        }
        Row(
            Modifier
                .fillMaxWidth()
                .smoothBackground({ bg }, 12.dp)
                .height(44.dp)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            GlyphIcon(glyph, fg, 18.dp)
            BasicText(text, style = Type.Body.copy(color = fg), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            if (trailingDot != null) {
                androidx.compose.foundation.layout.Box(
                    Modifier.size(7.dp).clip(androidx.compose.foundation.shape.CircleShape).background(trailingDot),
                )
            }
            if (trailing != null) {
                BasicText(
                    trailing,
                    style = Type.Callout.copy(color = if (state.focused) Palette.OnFocus.copy(alpha = 0.6f) else Palette.SecondaryLabel),
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 200.dp),
                )
            }
        }
    }
}

private enum class MenuPage { Main, Folders, Rename, Device }

private val MenuWidth = 250.dp

/**
 * Long-press menu, opening out of the tile it belongs to. Choosing a folder or a folder's name
 * opens a list in the same menu; Back returns from it.
 */
@Composable
fun AppMenu(
    app: AppEntry?,
    anchor: Rect?,
    /** The menu belongs to an app inside a folder. */
    inFolder: Boolean,
    /** The folders on Home, for Move to Folder. */
    folders: List<Folder>,
    onMove: (String) -> Unit,
    onHide: (String) -> Unit,
    onInfo: (String) -> Unit,
    onUninstall: (String) -> Unit,
    onUnpin: (String) -> Unit,
    onResetIcon: (String) -> Unit,
    /** Opens [AppEntry.key] when the TV is switched on, or stops opening it. */
    onBootTarget: (String) -> Unit,
    /** What is plugged into a pinned input, by its input id; null puts the input's own tile back. */
    onSourceDevice: (String, SourceDevice?) -> Unit,
    /** Into folder id, or a new folder when null. */
    onToFolder: (String, String?) -> Unit,
    onOutOfFolder: (String) -> Unit,
    onRenameFolder: (String, String) -> Unit,
    onUngroup: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val visible = app != null
    val shownApp = rememberLatest(app) ?: return
    val shownAnchor = rememberLatest(anchor) ?: Rect.Zero
    val context = LocalContext.current
    var copiedPackage by remember { mutableStateOf<String?>(null) }
    val first = remember { FocusRequester() }
    // 上下循环用：当前行索引、行数、每行的焦点请求器
    var pkgDialog by remember { mutableStateOf<String?>(null) }
    var copiedTip by remember { mutableStateOf(false) }
    var curRow by remember { mutableStateOf(0) }
    var rowCount by remember { mutableStateOf(0) }
    val rowReqs = remember { mutableStateMapOf<Int, FocusRequester>() }
    LaunchedEffect(Unit) { rowReqs[0] = first }
    fun rowRequester(i: Int): FocusRequester = rowReqs.getOrPut(i) { FocusRequester() }
    var rowIdx = 0
    // 统一的菜单行：自带索引、焦点记录，上下循环靠它
    @androidx.compose.runtime.Composable
    fun row(
        glyph: Glyph,
        text: String,
        onClick: () -> Unit,
        trailing: String? = null,
        destructive: Boolean = false,
        first: Boolean = false,
        firstRequester: FocusRequester? = null,
        upRequester: FocusRequester? = null,
        downRequester: FocusRequester? = null,
    ) {
        val i = rowIdx++
        MenuRow(
            glyph, text, onClick,
            focusRequester = if (first) firstRequester else rowRequester(i),
            destructive = destructive,
            trailing = trailing,
            onFocused = { curRow = i; rowCount = maxOf(rowCount, i + 1) },
        )

    }
    val last = remember { FocusRequester() }
    var origin by remember { mutableStateOf(TransformOrigin.Center) }
    val scroll = rememberScrollState()
    var page by remember(shownApp.key, visible) { mutableStateOf(MenuPage.Main) }
    val folder = shownApp.folder
    val holder = folders.firstOrNull { shownApp.key in it.apps }
    // A look at the disk (and a hash, for an input): once per app, not on each recomposition of the
    // menu as it grows in.
    val customIcon = remember(shownApp.key, CustomIcons.version) { CustomIcons.has(shownApp.key) }

    BackHandler(enabled = visible) { if (page != MenuPage.Main) page = MenuPage.Main else onDismiss() }
    LaunchedEffect(visible, page) {
        if (visible) {
            scroll.scrollTo(0)
            withFrameNanos { }
            runCatching { first.requestFocus() }
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            // A tap beside the menu closes it, as Back does.
            .then(if (visible) Modifier.dismissOnTap(onDismiss) else Modifier)
            .layout { measurable, constraints ->
                val margin = 24.dp.roundToPx()
                val p = measurable.measure(Constraints(
                    maxWidth = (constraints.maxWidth - margin * 2).coerceAtLeast(0),
                    maxHeight = (constraints.maxHeight - margin * 2).coerceAtLeast(0),
                ))
                val gap = 18.dp.roundToPx()
                // Submenus have different heights; place the measured menu inside the canvas (#1097).
                val below = shownAnchor.bottom + gap + p.height <= constraints.maxHeight - margin
                val y = (if (below) shownAnchor.bottom + gap else shownAnchor.top - gap - p.height)
                    .roundToInt().coerceIn(margin, (constraints.maxHeight - margin - p.height).coerceAtLeast(margin))
                val x = shownAnchor.left.roundToInt()
                    .coerceIn(margin, (constraints.maxWidth - margin - p.width).coerceAtLeast(margin))
                origin = TransformOrigin(((shownAnchor.center.x - x) / p.width.coerceAtLeast(1)).coerceIn(0f, 1f), if (below) 0f else 1f)
                layout(constraints.maxWidth, constraints.maxHeight) { p.place(x, y) }
            },
    ) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(160, easing = Motion.EaseOut)) + scaleIn(tween(220, easing = Motion.EaseOut), initialScale = 0.92f, transformOrigin = origin),
            exit = fadeOut(tween(120, easing = Motion.EaseOut)) + scaleOut(tween(120, easing = Motion.EaseOut), targetScale = 0.96f, transformOrigin = origin),
        ) {
            Column(
                Modifier
                    .width(MenuWidth)
                    .consumeTaps()
                    .liquidGlass(20.dp)
                    .onPreviewKeyEvent { ev ->
                        if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        val lastIdx = rowCount - 1
                        if (lastIdx < 1) return@onPreviewKeyEvent false
                        when (ev.key) {  // androidx.compose.ui.input.key.key
                            Key.DirectionUp -> if (curRow == 0) {
                                runCatching { rowReqs[lastIdx]?.requestFocus() }
                                true
                            } else false
                            Key.DirectionDown -> if (curRow == lastIdx) {
                                runCatching { rowReqs[0]?.requestFocus() }
                                true
                            } else false
                            else -> false
                        }
                    }
                    .verticalScroll(scroll)
                    .padding(8.dp),
            ) {
                val title = when (page) {
                    MenuPage.Main -> shownApp.label
                    MenuPage.Folders -> stringResource(R.string.menu_to_folder)
                    MenuPage.Rename -> stringResource(R.string.menu_rename_folder)
                    MenuPage.Device -> stringResource(R.string.menu_source_device)
                }
                BasicText(
                    title, style = Type.Headline, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 6.dp),
                )
                // 每行按渲染顺序编号，供上下循环使用
                rowIdx = 0
                when (page) {
                    MenuPage.Main -> when {
                        folder != null -> {
                            row(Glyph.Move, stringResource(R.string.menu_move), { onMove(shownApp.key) }, firstRequester = first)
                            row(Glyph.Pencil, stringResource(R.string.menu_rename_folder), { page = MenuPage.Rename }, trailing = "›")
                            row(Glyph.Folder, stringResource(R.string.menu_ungroup), { onUngroup(folder.id) })
                        }
                        else -> {
                            // 户主要求的顺序：移动 → 移动到文件夹/从文件夹移出 → 隐藏 → 应用信息
                            //                 → 查看包名 → 开机自启 → 卸载
                            row(Glyph.Move, stringResource(R.string.menu_move), { onMove(shownApp.key) }, firstRequester = first)
                            if (inFolder) {
                                row(Glyph.Folder, stringResource(R.string.menu_out_of_folder), { onOutOfFolder(shownApp.key) })
                            }
                            row(
                                Glyph.Folder,
                                stringResource(if (inFolder) R.string.menu_to_other else R.string.menu_to_folder),
                                { page = MenuPage.Folders }, trailing = "›",
                            )
                            if (shownApp.source != null) {
                                row(Glyph.Input, stringResource(R.string.menu_source_device), { page = MenuPage.Device }, trailing = "›")
                                if (customIcon) row(Glyph.Photo, stringResource(R.string.menu_reset_icon), { onResetIcon(shownApp.key) })
                                row(Glyph.EyeSlash, stringResource(R.string.menu_unpin_source), { onUnpin(shownApp.key) })
                            } else {
                                row(Glyph.EyeSlash, stringResource(R.string.menu_hide), { onHide(shownApp.key) })
                                if (customIcon) row(Glyph.Photo, stringResource(R.string.menu_reset_icon), { onResetIcon(shownApp.key) })
                                if (shownApp.shortcut == null) row(Glyph.Info, stringResource(R.string.menu_info), { onInfo(shownApp.key) })
                                // 查看包名：先弹一个小窗显示包名，点小窗复制并提示
                                row(
                                    Glyph.Info,
                                    stringResource(R.string.menu_package),
                                    { pkgDialog = shownApp.key },
                                )
                            }
                            val boots = shownApp.source?.let { it.id == AerialSettings.bootSource } ?: (shownApp.key == AerialSettings.bootApp)
                            row(
                                if (boots) Glyph.Check else Glyph.Power,
                                stringResource(if (boots) R.string.menu_boot_off else R.string.menu_boot_on),
                                { onBootTarget(shownApp.key) },
                            )
                            if (shownApp.removable) {
                                row(Glyph.Trash, stringResource(R.string.menu_uninstall), { onUninstall(shownApp.key) }, destructive = true)
                            }
                        }
                    }
                    MenuPage.Folders -> {
                        row(Glyph.Folder, stringResource(R.string.menu_new_folder), { onToFolder(shownApp.key, null) }, firstRequester = first)
                        // The folder the app is already in is not offered.
                        val list = folders.filter { it.id != holder?.id }
                        list.forEachIndexed { i, f ->
                            row(
                                Glyph.Folder, f.name, { onToFolder(shownApp.key, f.id) },
                                firstRequester = if (i == list.lastIndex) last else null,
                            )
                        }
                    }
                    MenuPage.Device -> {
                        // Picking one names the tile after the device, as folders take a name from
                        // a list: typing on a remote is slow. A name of one's own is typed on the
                        // phone page. The tile's current choice comes first, ticked.
                        val source = shownApp.source
                        val current = source?.let { SourceLooks.of(it.id)?.device }
                        val choices = listOfNotNull(current) + listOf(null) + SourceDevice.entries.filter { it != current }
                        choices.forEachIndexed { i, device ->
                            MenuRow(
                                if (device == current) Glyph.Check else Glyph.Input,
                                device?.let { stringResource(it.label) } ?: (source?.label ?: ""),
                                { source?.let { onSourceDevice(it.id, device) } },
                                focusRequester = if (i == 0) first else null,
                                trailing = if (device == null) stringResource(R.string.menu_source_plain) else null,
                            )
                        }
                    }
                    MenuPage.Rename -> {
                        val names = LocalContext.current.resources.getStringArray(R.array.folder_names).toList()
                        val current = folder?.name
                        // The folder's own name first, ticked, so OK on it changes nothing.
                        (listOfNotNull(current) + names.filter { it != current }).forEachIndexed { i, name ->
                            MenuRow(
                                if (name == current) Glyph.Check else Glyph.Pencil, name,
                                { folder?.let { onRenameFolder(it.id, name) } },
                                focusRequester = if (i == 0) first else null,
                            )
                        }
                    }
                }
                // 组合完成后把本页的真实行数记下来，供上下循环判断末行
                LaunchedEffect(page, rowIdx) { rowCount = rowIdx }
                // 「查看包名」的小窗：点它复制
                pkgDialog?.let { pkg ->
                    androidx.compose.foundation.layout.Box(
                        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.4f)).dismissOnTap { pkgDialog = null },
                        contentAlignment = androidx.compose.ui.Alignment.Center,
                    ) {
                        Column(
                            Modifier
                                .clip(androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
                                .background(Color(0xFF1C1C1E)).padding(20.dp),
                            horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                        ) {
                            BasicText(pkg, style = Type.Body)
                            Spacer(Modifier.height(8.dp))
                            BasicText(
                                if (copiedTip) stringResource(R.string.pkg_copied) else stringResource(R.string.pkg_copy_hint),
                                style = Type.Caption.copy(color = Palette.SecondaryLabel),
                            )
                            Spacer(Modifier.height(10.dp))
                            Pressable(onClick = {
                                val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                                cm?.setPrimaryClip(android.content.ClipData.newPlainText("package", pkg))
                                copiedTip = true
                            }, focusedScale = 1.04f) { st ->
                                val bg by animateColorAsState(if (st.focused) Palette.Focus else Palette.FillStrong, tween(140), label = "pkg-btn")
                                BasicText(
                                    stringResource(R.string.pkg_copy),
                                    style = Type.Body.copy(color = if (st.focused) Palette.OnFocus else Palette.Label),
                                    modifier = Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
                                        .background(bg).padding(horizontal = 16.dp, vertical = 8.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private val MiniCorner = 10.dp

/** A small, flat copy of a tile for lists. */
@Composable
fun MiniTile(app: AppEntry, focused: Boolean, modifier: Modifier = Modifier) {
    // As AppTile: the artwork cut to the continuous outline once, in the background, and until then
    // drawn as it is inside the layer's plain rounded clip, which holds the outline.
    var px by remember { mutableStateOf(IntSize.Zero) }
    val corner = with(LocalDensity.current) { MiniCorner.toPx() }
    val face by produceState<ImageBitmap?>(null, app.art.back, px) {
        if (px.width > 0 && px.height > 0) {
            value = withContext(Dispatchers.Default) { smoothCut(app.art.back.asAndroidBitmap(), px.width, px.height, corner).asImageBitmap() }
        }
    }
    Canvas(
        modifier
            .onSizeChanged { px = it }
            .clip(RoundedCornerShape(MiniCorner))
            .smoothBorder(if (focused) 2.dp else 1.dp, if (focused) Palette.Focus else Palette.Hairline, MiniCorner),
    ) {
        drawImage(face ?: app.art.back, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()), filterQuality = FilterQuality.Medium)
        app.art.fore?.let {
            val at = app.art.foreAt
            drawImage(
                it,
                dstOffset = IntOffset((at.left * size.width).roundToInt(), (at.top * size.height).roundToInt()),
                dstSize = IntSize((at.width * size.width).roundToInt(), (at.height * size.height).roundToInt()),
                filterQuality = FilterQuality.Medium,
            )
        }
    }
}

/** Hidden apps, to put back on Home. Reached from Control Center. */
@Composable
fun HiddenAppsSheet(
    visible: Boolean,
    apps: List<AppEntry>,
    onUnhide: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val first = remember { FocusRequester() }
    BackHandler(enabled = visible, onBack = onDismiss)
    LaunchedEffect(visible, apps.size) {
        if (visible) {
            withFrameNanos { }
            runCatching { first.requestFocus() }
        }
    }
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(200, easing = Motion.EaseOut)) + scaleIn(tween(300, easing = Motion.Drawer), initialScale = 0.94f),
        exit = fadeOut(tween(150, easing = Motion.EaseOut)) + scaleOut(tween(150, easing = Motion.EaseOut), targetScale = 0.97f),
        modifier = Modifier.fillMaxSize(),
    ) {
        Box(Modifier.fillMaxSize().dismissOnTap(onDismiss).background(Color.Black.copy(alpha = 0.35f)), contentAlignment = Alignment.Center) {
            Column(
                Modifier
                    .width(660.dp)
                    .consumeTaps()
                    // The canvas is 540 dp tall: past three rows the grid scrolls inside the sheet.
                    .heightIn(max = 480.dp)
                    .liquidGlass(28.dp)
                    .padding(28.dp),
            ) {
                BasicText(stringResource(R.string.hidden_title), style = Type.LargeTitle)
                BasicText(
                    stringResource(if (apps.isEmpty()) R.string.hidden_empty else R.string.hidden_hint),
                    style = Type.Callout, modifier = Modifier.padding(top = 4.dp, bottom = 20.dp),
                )
                // Focus moving to a row out of view scrolls it in (Compose brings focused items into view).
                Column(
                    Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        // Room for the focused tile's 1.1x scale, so the edge rows are not clipped.
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                ) {
                apps.chunked(4).forEachIndexed { r, row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(20.dp), modifier = Modifier.padding(bottom = 18.dp)) {
                        row.forEachIndexed { c, app ->
                            Pressable(
                                onClick = { onUnhide(app.key) },
                                focusRequester = if (r == 0 && c == 0) first else null,
                                focusedScale = 1.1f,
                            ) { state ->
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    MiniTile(app, state.focused, Modifier.size(132.dp, 74.dp))
                                    Spacer(Modifier.height(8.dp))
                                    BasicText(
                                        app.label, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        style = Type.Caption.copy(color = if (state.focused) Palette.Label else Palette.SecondaryLabel),
                                        modifier = Modifier.width(132.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                }
            }
        }
    }
}

/**
 * A line at the top of the screen that confirms a choice and goes away by itself (HomeViewModel
 * .notify): glass, like the menus, falling in from the top edge.
 */
@Composable
fun NoticeBanner(text: String?, modifier: Modifier = Modifier, glyph: Glyph = Glyph.Power) {
    val shown = rememberLatest(text) ?: return
    AnimatedVisibility(
        visible = text != null,
        modifier = modifier,
        enter = fadeIn(tween(200, easing = Motion.EaseOut)) + slideInVertically(tween(320, easing = Motion.EaseOut)) { -it / 2 },
        exit = fadeOut(tween(200, easing = Motion.EaseOut)) + slideOutVertically(tween(240, easing = Motion.EaseOut)) { -it / 3 },
    ) {
        Row(
            Modifier
                .widthIn(max = 640.dp)
                .liquidGlass(22.dp)
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            GlyphIcon(glyph, Palette.Label, 16.dp)
            BasicText(shown, style = Type.Callout.copy(color = Palette.Label), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}
