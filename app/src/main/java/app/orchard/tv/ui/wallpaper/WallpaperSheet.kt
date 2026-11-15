package app.orchard.tv.ui.wallpaper

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.relocation.BringIntoViewResponder
import androidx.compose.foundation.relocation.bringIntoViewResponder
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import app.orchard.tv.R
import app.orchard.tv.ui.home.PetKind
import app.orchard.tv.settings.AerialSettings
import app.orchard.tv.settings.Restricted
import app.orchard.tv.settings.RestrictedKind
import app.orchard.tv.settings.FocusStyle
import app.orchard.tv.settings.UiSounds
import app.orchard.tv.settings.Effects
import app.orchard.tv.system.Sounds
import app.orchard.tv.ui.components.Pressable
import app.orchard.tv.ui.components.consumeTaps
import app.orchard.tv.ui.components.dismissOnTap
import app.orchard.tv.ui.components.liquidGlass
import app.orchard.tv.ui.components.smoothBackground
import app.orchard.tv.ui.components.smoothBorder
import app.orchard.tv.ui.components.smoothCut
import app.orchard.tv.ui.theme.Glyph
import app.orchard.tv.ui.theme.GlyphIcon
import app.orchard.tv.ui.theme.Motion
import app.orchard.tv.ui.theme.Palette
import app.orchard.tv.ui.theme.Type
import app.orchard.tv.wallpaper.PhoneServer
import app.orchard.tv.wallpaper.AerialFormats
import app.orchard.tv.wallpaper.AerialQuality
import app.orchard.tv.wallpaper.AerialSet
import app.orchard.tv.wallpaper.AerialStream
import app.orchard.tv.wallpaper.ScreensaverMode
import app.orchard.tv.system.SystemScreensaver
import app.orchard.tv.wallpaper.Wallpaper
import app.orchard.tv.wallpaper.WallpaperKind
import app.orchard.tv.wallpaper.Wallpapers
import app.orchard.tv.weather.Weather
import app.orchard.tv.weather.WeatherKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import androidx.compose.ui.geometry.Size

/**
 * Wallpaper and screensaver, chosen on the TV. A sheet rises from the bottom and leaves the top of
 * the screen showing Home, so a new wallpaper can be seen the moment it is chosen. A QR code on the
 * right opens the same settings on a phone, where sending photos is easy.
 */
@Composable
fun WallpaperSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    hiddenCount: Int,
    onHiddenApps: () -> Unit,
    onStartScreensaver: () -> Unit,
    onPin: (on: Boolean) -> Unit,
    /** Kids and Elders mode's setup (behind the PIN). */
    onKids: () -> Unit,
    /** The sheet is all the way in (true) or not: Home need not draw under it then ([SheetCovers]). */
    onSettled: (Boolean) -> Unit = {},
    /** Draw the closed sheet once, nearly clear, so that its first opening is not its first draw (HomeScreen). */
    warm: Boolean = false,
) {
    val context = LocalContext.current
    var phoneUrl by remember { mutableStateOf<String?>(null) }
    var qr by remember { mutableStateOf<ImageBitmap?>(null) }
    // 橙龙定制：壁纸/屏幕图片单独一层，主面板只留入口
    var showWallpapers by remember { mutableStateOf(false) }
    // 焦点：打开面板先落「壁纸屏保」入口；进二级页焦点落后退/第一项
    // 每次打开或切页都给行重新编号，保证「记住的行序」和这次一致
    val rowCounter = remember(visible, showWallpapers) { RowCounter() }
    val scroll = rememberScrollState()
    // 临时诊断：记录滚动值变化，确认方向键时是否来回抖
    LaunchedEffect(visible) {
        if (!visible) return@LaunchedEffect
        snapshotFlow { scroll.value }.collect { app.orchard.tv.system.DiagLog.i("sheet scroll=$it") }
    }
    var sheetTop by remember { mutableStateOf(0f) }
    val fm = androidx.compose.ui.platform.LocalFocusManager.current
    val navFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    val pageFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(visible, showWallpapers) {
        if (!visible) return@LaunchedEffect
        kotlinx.coroutines.delay(60)
        if (showWallpapers) {
            runCatching { pageFocus.requestFocus() }
            return@LaunchedEffect
        }
        runCatching { navFocus.requestFocus() }
        // 记忆焦点：先把列表滚回上次的位置，再往下走同样多行
        val saved = AerialSettings.sheetFocusRow
        val savedY = AerialSettings.sheetFocusY
        if (savedY > 0) runCatching { scroll.animateScrollTo(savedY.coerceAtLeast(0)) }
        if (saved > 0) {
            // navFocus 在「壁纸屏保」上，第一次 Down 才到第 1 行
            repeat(saved + 1) { fm.moveFocus(androidx.compose.ui.focus.FocusDirection.Down) }
        }
    }
    // BACK：二级页先回主面板，主面板才关掉
    androidx.activity.compose.BackHandler(enabled = visible && showWallpapers) { showWallpapers = false }

    // 二级页时先回主面板，主面板才关掉
    BackHandler(enabled = visible && !showWallpapers, onBack = onDismiss)

    // The phone page listens all along (PhoneServer.listen); the address is read again each time,
    // as the TV's may have changed.
    LaunchedEffect(visible) {
        if (!visible) return@LaunchedEffect
        val url = withContext(Dispatchers.IO) { PhoneServer.start(context) }
        // 户主要求：地址末尾不带那个斜杠（浏览器里照样能打开）
        phoneUrl = url?.trimEnd('/')
        qr = url?.let { withContext(Dispatchers.Default) { PhoneServer.qr(it).asImageBitmap() } }
    }

    val shown = remember { MutableTransitionState(false) }
    shown.targetState = visible
    val settled = shown.isIdle && shown.currentState
    LaunchedEffect(settled) { onSettled(settled) }

    AnimatedVisibility(visible = visible, enter = fadeIn(tween(220, easing = Motion.EaseOut)), exit = fadeOut(tween(180, easing = Motion.EaseOut)), modifier = Modifier.fillMaxSize()) {
        // A tap above the sheet closes it, back to Control Center as Back does. Once the sheet is
        // in, the dimming stops where it starts: the sheet is opaque.
        Box(
            Modifier.fillMaxSize().dismissOnTap(onDismiss).drawBehind {
                val h = if (settled) size.height - SheetCovers.toPx() else size.height
                drawRect(Color.Black.copy(alpha = 0.25f), size = Size(size.width, h))
            },
        )
    }

    // The sheet as it opens, or (takeFocus false) drawn once nearly clear for the warm-up.
    val sheet: @Composable (takeFocus: Boolean) -> Unit = { takeFocus ->
        Row(
            Modifier
                .fillMaxWidth()
                .height(SheetHeight)
                .consumeTaps()
                // Glass made from the wallpaper itself, opaque: Home is not blurred behind
                // this sheet, so the wallpaper above it stays sharp while you choose, and the
                // app grid must not show through.
                .liquidGlass(SheetCorner, bottomCorners = false)
                .padding(start = 40.dp, end = 32.dp, top = 24.dp),
        ) {
            val scope = rememberCoroutineScope()
            // How Home looks, in the order you see it: the picture behind everything, how Home
            // is laid out over it, what replaces it when idle, then the weather and the PIN.
            // Settings sit in tvOS-style grouped rows; each group's note follows the focused row.
            androidx.compose.runtime.CompositionLocalProvider(
                LocalSheetRowCounter provides rowCounter,
                LocalSheetScroll provides scroll,
                LocalSheetTop provides { sheetTop },
            ) {
            Column(
                Modifier.weight(1f).fillMaxHeight()
                    .onGloballyPositioned { sheetTop = it.localToWindow(androidx.compose.ui.geometry.Offset.Zero).y }
                    .verticalScroll(scroll),
            ) {
                BasicText(
                    stringResource(if (showWallpapers) R.string.wp_wallpaper_ss else R.string.wp_title),
                    style = Type.LargeTitle,
                )
                Spacer(Modifier.height(16.dp))
                if (showWallpapers) {
                Pressable(onClick = { showWallpapers = false }, focusedScale = 1.02f) { _ ->
                }
                Spacer(Modifier.height(12.dp))
                SectionTitle(R.string.wp_wallpaper)
                WallpaperRows(takeFocus)
                // Only for the owner's videos: whether keys stop them. The aerial films always move.
                if (Wallpapers.isVideo()) Group { note ->
                    Choices(
                        R.string.st_play, stringResource(R.string.st_play_hint), note,
                        listOf(false to R.string.st_play_still, true to R.string.st_play_always),
                        AerialSettings.wallpaperAlwaysMoves, AerialSettings::chooseWallpaperAlwaysMoves, first = true,
                    )
                }

                SectionTitle(R.string.wp_screensaver)
                Group { note ->
                    SettingRow(
                        R.string.ss_kind,
                        when {
                            Wallpapers.screensaver == ScreensaverMode.Videos -> stringResource(R.string.ss_videos_hint)
                            Wallpapers.screensaverFollows -> stringResource(R.string.ss_follow_hint)
                            AerialSettings.backStartsScreensaver -> stringResource(R.string.ss_back_hint)
                            else -> null
                        },
                        note, first = true,
                    ) { ScreensaverChoice(onStartScreensaver) }
                    // Only the qualities this TV can play; a 1080p-only TV has nothing to choose.
                    val qualities = remember { AerialFormats.supported(context) }
                    if (qualities.size > 1) {
                        // The films kept on the TV (AerialSet, AerialStream): how many, how much
                        // space at most, and how they change. In place of the quality's own note,
                        // as a note shows two lines at most.
                        val keeps = stringResource(
                            R.string.ss_aerial_keeps,
                            remember { android.text.format.Formatter.formatShortFileSize(context, AerialStream.keepLimit(context)) },
                            AerialSet.MAX,
                        )
                        Choices(
                            R.string.ss_quality, keeps, note,
                            listOf(AerialQuality.Auto to R.string.ss_quality_auto, AerialQuality.Hd to R.string.ss_quality_hd) +
                                listOf(AerialQuality.Uhd to R.string.ss_quality_uhd, AerialQuality.DolbyVision to R.string.ss_quality_dv)
                                    .filter { it.first in qualities },
                            AerialSettings.aerialQuality, AerialSettings::chooseAerialQuality,
                        )
                    }
                    // The clock screensaver is its clock, and the others show none.
                    if (Wallpapers.screensaver == ScreensaverMode.Aerial || Wallpapers.screensaver == ScreensaverMode.Photos) Choices(
                        R.string.ss_show_time, stringResource(R.string.ss_show_time_hint), note,
                        listOf(true to R.string.st_on, false to R.string.st_off),
                        AerialSettings.screensaverClock, AerialSettings::chooseScreensaverClock,
                    )
                    // The firmware's screensaver starts on the firmware's timer: Aerial's delay
                    // did nothing there, and Xiaomi's 1 minute came before the 5 chosen (issue #675).
                    Choices(
                        R.string.ss_delay, null, note,
                        AerialSettings.screensaverChoices.map {
                            it to if (it == AerialSettings.NEVER) stringResource(R.string.ss_never) else stringResource(R.string.ss_minutes, it)
                        },
                        AerialSettings.screensaverMinutes, AerialSettings::chooseScreensaverMinutes,
                    )
                    Choices(
                        R.string.ss_back, stringResource(R.string.ss_back_choice_hint), note,
                        listOf(true to R.string.ss_back_on, false to R.string.ss_back_off),
                        AerialSettings.backStartsScreensaver, AerialSettings::chooseBackStartsScreensaver,
                    )
                }

                Spacer(Modifier.height(22.dp))
                Spacer(Modifier.height(22.dp))
                } else {
                // 橙龙定制：屏幕图片（壁纸）收进二级页面
                Pressable(
                    onClick = { showWallpapers = true },
                    focusRequester = navFocus,
                    focusedScale = 1.02f,
                    // 到顶再往上按，焦点留在这一项
                    modifier = Modifier.focusProperties { up = navFocus },
                ) { st ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .clip(androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
                            .background(if (st.focused) Palette.Focus else Color.White.copy(alpha = 0.08f))
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        BasicText(
                            stringResource(R.string.wp_wallpaper_ss),
                            style = Type.Body.copy(color = if (st.focused) Palette.OnFocus else Color.White),
                        )
                        Spacer(Modifier.weight(1f))
                        BasicText("›", style = Type.Body.copy(color = if (st.focused) Palette.OnFocus else Color.White))
                    }
                }
                Spacer(Modifier.height(12.dp))
                Spacer(Modifier.height(6.dp))
                SectionTitle(R.string.desktop_card_title)
                // What is on Home and where; then the clock; then how the remote feels.
                Group { note ->
                    Choices(
                        R.string.st_layout, stringResource(R.string.st_home_layout_hint), note,
                        listOf(true to R.string.st_home_one_row, false to R.string.st_home_standard),
                        AerialSettings.oneRowHome, AerialSettings::chooseOneRowHome, first = true,
                        firstChipModifier = Modifier.focusProperties { up = navFocus },
                    )
                    // Two rows show the second row whole; only one row has a peek to hide.
                    if (AerialSettings.oneRowHome) Choices(
                        R.string.st_peek, stringResource(R.string.st_peek_hint), note,
                        listOf(true to R.string.st_peek_show, false to R.string.st_peek_hide),
                        AerialSettings.peekNextRow, AerialSettings::choosePeekNextRow,
                    )
                    Choices(
                        R.string.st_plate, stringResource(R.string.st_plate_hint), note,
                        listOf(true to R.string.st_plate_glass, false to R.string.st_plate_none),
                        AerialSettings.homePlate, AerialSettings::chooseHomePlate,
                    )
                    Choices(
                        R.string.plate_opacity, stringResource(R.string.plate_opacity_hint), note,
                        listOf(0 to R.string.plate_low, 1 to R.string.plate_mid, 2 to R.string.plate_high),
                        AerialSettings.plateLevel, AerialSettings::choosePlateLevel,
                    )
                    Choices(
                        R.string.st_names, stringResource(R.string.st_names_hint), note,
                        listOf(false to R.string.st_names_focused, true to R.string.st_names_all),
                        AerialSettings.showAllNames, AerialSettings::chooseShowAllNames,
                    )
                    Choices(
                        R.string.icon_style, stringResource(R.string.icon_style_hint), note,
                        listOf(false to R.string.icon_style_banner, true to R.string.icon_style_square),
                        AerialSettings.squareIcons, AerialSettings::chooseSquareIcons,
                    )
                    Choices(
                        R.string.st_columns, stringResource(R.string.st_columns_hint), note,
                        AerialSettings.HOME_COLUMNS.map { it to it.toString() },
                        AerialSettings.homeColumns, AerialSettings::chooseHomeColumns,
                    )
                    // Apps taken off Home are kept with the rest of how Home looks.
                    SettingRow(R.string.st_hidden_apps, stringResource(R.string.st_hidden_apps_hint), note) {
                        ActionChip(
                            if (hiddenCount == 0) stringResource(R.string.st_hidden_none) else stringResource(R.string.st_hidden_count, hiddenCount),
                            Glyph.ChevronRight,
                            onHiddenApps,
                        )
                    }
                    Choices(
                        R.string.home_hold_title, stringResource(R.string.home_hold_hint), note,
                        listOf(false to R.string.home_hold_recents, true to R.string.home_hold_cleanup),
                        AerialSettings.homeHoldCleanup, AerialSettings::chooseHomeHoldCleanup,
                    )
                }
                Spacer(Modifier.height(10.dp))
                // 桌面宠物（旧版结构）：宠物数量 → 宠物形象/宠物家庭 → 移动动作 → 宠物大小
                SectionTitle(R.string.st_pet)
                Group { note ->
                    Choices(
                        R.string.pet_count, stringResource(R.string.pet_count_hint), note,
                        listOf("single" to R.string.pet_count_single, "family" to R.string.pet_count_family, "off" to R.string.pet_off),
                        AerialSettings.petModeKey, AerialSettings::choosePetModeKey, first = true,
                    )
                    if (AerialSettings.petModeKey == "off") {
                        // 关：下面不再显示宠物形象/家庭/动作/大小
                    } else if (AerialSettings.petModeKey == "family") {
                        Choices(
                            R.string.pet_family_title, stringResource(R.string.pet_family_hint2), note,
                            listOf("bluey" to R.string.pet_family_bluey, "peppa" to R.string.pet_family_peppa),
                            AerialSettings.petFamilyKey, AerialSettings::choosePetFamilyKey,
                        )
                    } else {
                        Choices(
                            R.string.pet_shape, stringResource(R.string.pet_shape_hint), note,
                            listOf(
                                "long" to R.string.pet_long,
                                "peppa" to R.string.pet_peppa,
                                "bluey" to R.string.pet_bluey,
                            ),
                            AerialSettings.petKindKey, AerialSettings::choosePetKind,
                        )
                    }
                    if (AerialSettings.petModeKey != "off") {
                    Choices(
                        R.string.pet_move, stringResource(R.string.pet_move_hint), note,
                        listOf("walk" to R.string.pet_move_walk, "dance" to R.string.pet_move_dance),
                        if (AerialSettings.petDances) "dance" else "walk",
                        { key -> AerialSettings.petDances = key == "dance" },
                    )
                    Choices(
                        R.string.pet_size_title, stringResource(R.string.pet_size_hint), note,
                        listOf("small" to R.string.pet_size_s, "medium" to R.string.pet_size_m, "large" to R.string.pet_size_l),
                        AerialSettings.petSizeKey, AerialSettings::choosePetSizeKey,
                    )
                    }
                }
                Spacer(Modifier.height(24.dp))

                SectionTitle(R.string.desktop_clock_title)
                Group { note ->
                    SettingRow(R.string.st_clock_place, null, note) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            listOf(
                                app.orchard.tv.settings.ClockPlace.Left to R.string.clock_left,
                                app.orchard.tv.settings.ClockPlace.Center to R.string.clock_center,
                                app.orchard.tv.settings.ClockPlace.Right to R.string.clock_right,
                            ).forEach { (place, label) ->
                                Chip(stringResource(label), on = AerialSettings.clockPlace == place) {
                                    AerialSettings.chooseClockPlace(place)
                                }
                            }
                        }
                    }
                    Choices(
                        R.string.st_clock_size, stringResource(R.string.st_clock_size_hint), note,
                        listOf(false to R.string.st_clock_small, true to R.string.st_clock_large),
                        AerialSettings.largeClock, AerialSettings::chooseLargeClock,
                    )
                    Choices(
                        R.string.wx_greeting, stringResource(R.string.wx_greeting_hint), note,
                        listOf(true to R.string.wx_on, false to R.string.wx_off),
                        AerialSettings.showGreeting, AerialSettings::chooseShowGreeting,
                    )
                    Choices(
                        R.string.wx_style, stringResource(R.string.wx_style_hint), note,
                        listOf(
                            app.orchard.tv.settings.WeatherStyle.Brief to R.string.wx_style_brief,
                            app.orchard.tv.settings.WeatherStyle.Hours to R.string.wx_style_hours,
                            app.orchard.tv.settings.WeatherStyle.Big to R.string.wx_style_big,
                        ),
                        AerialSettings.weatherStyle, AerialSettings::chooseWeatherStyle,
                    )
                    Choices(
                        R.string.wp_weather, null, note,
                        listOf(true to R.string.st_on, false to R.string.st_off),
                        AerialSettings.showWeather, AerialSettings::chooseShowWeather,
                    )
                    SettingRow(R.string.wp_weather_city, null, note) { WeatherValue() }
                }
                Spacer(Modifier.height(10.dp))
                Group { note ->
                    Choices(
                        R.string.st_focus_style,
                        stringResource(if (AerialSettings.focusStyle == FocusStyle.HighContrast) R.string.st_focus_high_hint else R.string.st_focus_standard_hint),
                        note,
                        listOf(FocusStyle.HighContrast to R.string.st_focus_high, FocusStyle.Standard to R.string.st_focus_standard),
                        AerialSettings.focusStyle, AerialSettings::chooseFocusStyle, first = true,
                    )
                    Choices(
                        R.string.st_sounds,
                        stringResource(if (AerialSettings.uiSounds == UiSounds.Tv) R.string.st_sounds_tv_hint else R.string.st_sounds_hint),
                        note,
                        listOf(UiSounds.Tv to R.string.st_sounds_tv, UiSounds.Aerial to R.string.st_sounds_aerial, UiSounds.Off to R.string.st_off),
                        AerialSettings.uiSounds, { AerialSettings.chooseUiSounds(it); Sounds.prepare() },
                    )
                    Choices(
                        R.string.st_effects,
                        stringResource(
                            if (AerialSettings.effects == Effects.Auto && AerialSettings.lowEnd) R.string.st_effects_auto_lite_hint
                            else R.string.st_effects_hint,
                        ),
                        note,
                        listOf(Effects.Auto to R.string.st_effects_auto, Effects.Full to R.string.st_effects_full, Effects.Lite to R.string.st_effects_lite),
                        AerialSettings.effects, AerialSettings::chooseEffects,
                    )
                }

                // One row says what it is; a title over it would only repeat it.
                Spacer(Modifier.height(10.dp))
                Group(stringResource(R.string.st_pin_hint)) { note ->
                    SettingRow(R.string.st_pin, null, note, first = true) {
                        PinChoice(onPin, onFocused = { scope.launch { scroll.animateScrollTo(scroll.maxValue) } })
                    }
                    SettingRow(R.string.st_kids, stringResource(R.string.st_kids_hint), note) {
                        // The last row that takes focus: bring the note under it into view too.
                        Box(Modifier.onFocusChanged { if (it.hasFocus) scope.launch { scroll.animateScrollTo(scroll.maxValue) } }) {
                            ActionChip(
                                when {
                                    !Restricted.enabled -> stringResource(R.string.st_off)
                                    Restricted.kind == RestrictedKind.Kids -> stringResource(R.string.kids_kind_kids)
                                    else -> stringResource(R.string.kids_kind_elders)
                                },
                                Glyph.ChevronRight,
                                onKids,
                            )
                        }
                    }
                }
                // 橙龙定制：桌面宠物
            }
            }
                }
            Spacer(Modifier.width(28.dp))
            PhoneCard(phoneUrl, qr)
        }
    }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        // The first opening composed the sheet and gave the GPU its pictures, glyphs and shaders
        // for the first time: frames of 250 and 316 ms, 1.16 s for the slide-in, against about
        // 140 ms at worst on later openings (Xiaomi MiTV-MFTR0). Drawn once at 1% while Home is
        // idle, without focus (HomeScreen, as Control Center), the first opening is like the next.
        if (warm && !visible) Box(Modifier.graphicsLayer { alpha = 0.01f }) { sheet(false) }
        AnimatedVisibility(
            visibleState = shown,
            enter = fadeIn(tween(200, easing = Motion.EaseOut)) + slideInVertically(tween(380, easing = Motion.Drawer)) { it / 3 },
            exit = fadeOut(tween(160, easing = Motion.EaseOut)) + slideOutVertically(tween(200, easing = Motion.EaseOut)) { it / 4 },
        ) {
            sheet(true)
        }
    }
}

/**
 * Every wallpaper in one row, in the order most people want them: the moving aerial, Bing's photo
 * of the day, the owner's own photos, then a few of the built-in pictures and "Follow App". Past
 * daily photos and the rest of the built-ins are left out unless one of them is the current
 * choice. The focused card's note is under the row, as under a group of settings.
 */
@Composable
private fun WallpaperRows(takeFocus: Boolean) {
    val items = Wallpapers.items
    val selected = Wallpapers.selectedId
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        if (!takeFocus) return@LaunchedEffect
        withFrameNanos { }
        runCatching { first.requestFocus() }
    }
    val dailyTitle = stringResource(R.string.wp_daily_latest)
    val rotateTitle = stringResource(R.string.wp_photos_rotate)
    val videosTitle = stringResource(R.string.wp_videos_rotate)
    val list = remember(items, selected, dailyTitle, rotateTitle, videosTitle) {
        buildList {
            addAll(items.filter { it.kind == WallpaperKind.Live })
            // Each video on its own, and with two or more one card that plays them in turn (#762).
            val videos = items.filter { it.kind == WallpaperKind.Video && it.id != Wallpapers.VIDEOS }
            if (videos.size > 1 || selected == Wallpapers.VIDEOS) add(Wallpaper(Wallpapers.VIDEOS, WallpaperKind.Video, videosTitle))
            addAll(videos)
            if (items.any { it.kind == WallpaperKind.Daily }) add(Wallpaper(Wallpapers.LATEST_DAILY, WallpaperKind.Daily, dailyTitle))
            // 每个在手的每日壁纸都列出来，才能收藏过去的某一天。
            addAll(items.filter { it.kind == WallpaperKind.Daily && it.id != Wallpapers.LATEST_DAILY })
            val photos = items.filter { it.kind == WallpaperKind.Photo }
            // With two or more, one card takes turns through all of them, one a day (#27).
            if (photos.size > 1) add(Wallpaper(Wallpapers.ROTATE_PHOTOS, WallpaperKind.Photo, rotateTitle))
            addAll(photos)
            addAll(items.filter { it.kind == WallpaperKind.Builtin && (it.id in Wallpapers.FEATURED_BUILTINS || it.id == selected) })
            addAll(items.filter { it.kind == WallpaperKind.Auto })
            // The inputs' pictures last: a choice for a home with a set-top box, not the usual one.
            addAll(items.filter { it.kind == WallpaperKind.Source })
        }
    }
    var note by remember { mutableStateOf<String?>(null) }
    // A row clips to its bounds, and the focused card grows by 8%: room on the left for that,
    // with the row moved back by as much so the cards still line up with the titles.
    LazyRow(
        modifier = Modifier.offset(x = (-10).dp).drawWithContent {
            // Keep the cards out of the phone column on old GPUs (#557), independently of the
            // scroll layer's clip. Leave vertical room for the focused card's 8% zoom.
            val focusRoom = 16.dp.toPx()
            clipRect(top = -focusRoom, bottom = size.height + focusRoom) {
                this@drawWithContent.drawContent()
            }
        },
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        contentPadding = PaddingValues(start = 14.dp, end = 24.dp, top = 6.dp, bottom = 4.dp),
    ) {
        items(list, key = { it.id }) { wp ->
            val hint = wallpaperNote(wp)
            WallpaperCard(wp, if (wp === list.first()) first else null, onFocused = { note = hint })
        }
    }
    Box(Modifier.height(42.dp).padding(start = 4.dp, top = 8.dp)) {
        note?.let { BasicText(it, style = Type.Caption.copy(color = Palette.TertiaryLabel), maxLines = 2, overflow = TextOverflow.Ellipsis) }
    }
}

/** What a wallpaper card is, for the note under the row; null where its picture says it all. */
@Composable
private fun wallpaperNote(wp: Wallpaper): String? = when {
    wp.kind == WallpaperKind.Live -> stringResource(R.string.wp_live)
    wp.id == Wallpapers.VIDEOS -> stringResource(R.string.wp_videos_note)
    wp.kind == WallpaperKind.Video -> stringResource(R.string.wp_video_note)
    wp.kind == WallpaperKind.Source -> stringResource(R.string.wp_source_note)
    wp.id == Wallpapers.LATEST_DAILY -> stringResource(R.string.wp_daily_note)
    wp.id == Wallpapers.ROTATE_PHOTOS -> stringResource(R.string.wp_photos_rotate_note)
    wp.kind == WallpaperKind.Photo -> stringResource(R.string.wp_photo_note)
    wp.kind == WallpaperKind.Auto -> stringResource(R.string.wp_auto_note)
    wp.kind == WallpaperKind.Daily -> wp.caption
    else -> null
}

private val CardCorner = 12.dp

@Composable
private fun WallpaperCard(wp: Wallpaper, focusRequester: FocusRequester?, onFocused: () -> Unit) {
    val selected = Wallpapers.selectedId == wp.id
    // A moving wallpaper's card is made again when the frame it stopped on changes, also while the
    // sheet is open: the film stopped as the sheet opened is decoded seconds later (Xiaomi MiTV-MFTR0).
    val picture = if (wp.kind == WallpaperKind.Live || wp.kind == WallpaperKind.Video) Wallpapers.pictureVersion else 0
    // The picture is cut to the card's continuous outline once, at the size it is drawn, so the
    // card is one image draw and nothing is clipped (see SmoothCorners.kt).
    val density = LocalDensity.current
    val cardW = with(density) { 168.dp.roundToPx() }
    val cardH = with(density) { 94.dp.roundToPx() }
    val corner = with(density) { CardCorner.toPx() }
    val thumb by produceState<ImageBitmap?>(null, wp.id, Wallpapers.items, picture, cardW, cardH) {
        value = withContext(Dispatchers.Default) {
            Wallpapers.thumbnail(wp.id)?.let { smoothCut(it, cardW, cardH, corner).asImageBitmap() }
        }
    }
    // 长按确定键 = 收藏/取消收藏这张每日壁纸（菜单键被控制中心占了，短按仍是选中）
    val dailyPast = wp.kind == WallpaperKind.Daily && wp.id != Wallpapers.LATEST_DAILY
    var holdDown by remember(wp.id) { mutableStateOf(false) }
    val holdJob = remember(wp.id) { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val scope = rememberCoroutineScope()
    val favourite = dailyPast && Wallpapers.isFavourite(wp.id)
    Pressable(
        onClick = { Wallpapers.select(wp.id) },
        focusRequester = focusRequester,
        focusedScale = 1.08f,
        onKey = { e ->
            val ok = e.key == androidx.compose.ui.input.key.Key.DirectionCenter || e.key == androidx.compose.ui.input.key.Key.Enter
            if (!dailyPast || !ok) {
                false
            } else when (e.type) {
                androidx.compose.ui.input.key.KeyEventType.KeyDown -> {
                    if (e.nativeKeyEvent.repeatCount == 0) {
                        holdDown = false
                        holdJob.value?.cancel()
                        holdJob.value = scope.launch {
                            kotlinx.coroutines.delay(600)
                            holdDown = true
                            Wallpapers.toggleFavourite(wp)
                        }
                    }
                    false
                }
                androidx.compose.ui.input.key.KeyEventType.KeyUp -> {
                    holdJob.value?.cancel()
                    holdJob.value = null
                    if (holdDown) { holdDown = false; true } else false
                }
                else -> false
            }
        },
    ) { state ->
        LaunchedEffect(state.focused) { if (state.focused) onFocused() }
        Column(Modifier.width(168.dp)) {
            Box(
                Modifier
                    .size(168.dp, 94.dp)
                    .smoothBackground(if (thumb == null) Palette.Fill else Color.Transparent, CardCorner)
                    .smoothBorder(
                        if (state.focused || selected) 3.dp else 1.dp,
                        when {
                            state.focused -> Palette.Focus
                            selected -> Palette.Focus.copy(alpha = 0.55f)
                            else -> Palette.Hairline
                        },
                        CardCorner,
                    ),
            ) {
                thumb?.let {
                    Canvas(Modifier.fillMaxSize()) {
                        drawImage(it, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()), filterQuality = FilterQuality.Medium)
                    }
                }
                if (selected) {
                    Box(
                        Modifier.align(Alignment.TopEnd).padding(7.dp).size(22.dp).clip(CircleShape).background(Palette.Focus),
                        contentAlignment = Alignment.Center,
                    ) { GlyphIcon(Glyph.Check, Palette.OnFocus, 13.dp) }
                }
                if (favourite) {
                    Box(
                        Modifier.align(Alignment.TopStart).padding(6.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.Black.copy(alpha = 0.45f))
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    ) { BasicText("♥", style = Type.Caption.copy(color = Color(0xFFFF6B81))) }
                }
                // The aerial wallpaper moves; its card shows the last frame it stopped on.
                if (wp.kind == WallpaperKind.Live || wp.kind == WallpaperKind.Video) {
                    GlyphIcon(Glyph.Play, Color.White, 22.dp, Modifier.align(Alignment.BottomStart).padding(7.dp))
                }
                // An input's picture cannot be copied for a card: its mark over the dark picture.
                if (wp.kind == WallpaperKind.Source) {
                    GlyphIcon(Glyph.Hdmi, Color.White, 34.dp, Modifier.align(Alignment.Center))
                }
            }
            Spacer(Modifier.height(6.dp))
            BasicText(
                wp.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = Type.Caption.copy(color = if (state.focused) Palette.Label else Palette.SecondaryLabel),
            )
        }
    }
}

@Composable
private fun SectionTitle(title: Int) {
    BasicText(stringResource(title), style = Type.Headline, modifier = Modifier.padding(start = 4.dp))
    Spacer(Modifier.height(10.dp))
}

/**
 * A card of setting rows, as in tvOS Settings, with one note under it: the focused row's, or
 * [note] when the row has none or focus is elsewhere. The note keeps two lines of room so the
 * sheet does not shift as focus moves.
 */
@Composable
private fun Group(note: String? = null, rows: @Composable ColumnScope.(note: (String?) -> Unit) -> Unit) {
    var focusedNote by remember { mutableStateOf<String?>(null) }
    var inside by remember { mutableStateOf(false) }
    var height by remember { mutableStateOf(0f) }
    // A focused row asks the sheet to show it from its top down to the group's note: the
    // screensaver's group sits at the sheet's bottom, and showing the row alone (on TV, Compose
    // keeps a focused row about a third down) left the quality's note below the screen. One
    // request, so the sheet scrolls once; a second scroll after the focus's own made the sheet
    // jump back and forth on every press (TCL MT5879).
    Column(Modifier.fillMaxWidth().onSizeChanged { height = it.height.toFloat() }) {
        Column(
            Modifier
                .fillMaxWidth()
                .focusGroup()
                .smoothBackground(Color.White.copy(alpha = 0.05f), 16.dp)
                .onFocusChanged { inside = it.hasFocus },
        ) { rows { focusedNote = it } }
        Box(Modifier.height(32.dp).padding(start = 16.dp, top = 5.dp)) {
            (if (inside) focusedNote ?: note else note)?.let {
                BasicText(it, style = Type.Caption.copy(color = Palette.TertiaryLabel), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

private class RowCounter { var next = 0 }
private val LocalSheetRowCounter = androidx.compose.runtime.staticCompositionLocalOf { RowCounter() }
// 行的滚动跟随：不依赖 BringIntoViewResponder（Group 里的 responder 会把请求吃掉）
private val LocalSheetScroll = androidx.compose.runtime.staticCompositionLocalOf<androidx.compose.foundation.ScrollState?> { null }
private val LocalSheetTop = androidx.compose.runtime.staticCompositionLocalOf<() -> Float> { { 0f } }

/** One row: the setting's name on the left, its control on the right, a hairline above all but the first. */
@Composable
private fun SettingRow(label: Int, hint: String?, note: (String?) -> Unit, first: Boolean = false, control: @Composable () -> Unit) {
    // 焦点到了就把它滚进视野（不依赖 Compose 的默认行为，个性化里曾出现「焦点上去了窗口不动」）
    @OptIn(ExperimentalFoundationApi::class)
    val bir = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    val counter = LocalSheetRowCounter.current
    val myRow = remember { counter.next++ }
    val sheetScroll = LocalSheetScroll.current
    val sheetTopProvider = LocalSheetTop.current
    val density = androidx.compose.ui.platform.LocalDensity.current
    var rowY by remember { mutableStateOf(0f) }
    if (!first) Box(Modifier.padding(start = 18.dp).fillMaxWidth().height(1.dp).background(Palette.Hairline))
    Row(
        Modifier
            .fillMaxWidth()
            .height(52.dp)
            .padding(start = 18.dp, end = 10.dp)
            .bringIntoViewRequester(bir)
            .onGloballyPositioned { c -> rowY = c.localToWindow(androidx.compose.ui.geometry.Offset.Zero).y }
            .onFocusChanged {
                if (it.hasFocus) {
                    note(hint)
                    AerialSettings.chooseSheetFocusRow(myRow)
                    AerialSettings.chooseSheetFocusY(rowY.toInt())

                }
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(stringResource(label), style = Type.Body, modifier = Modifier.weight(1f), maxLines = 1)
        control()
    }
}

/** A row of chips for one of a few values. */
@Composable
private fun <T> Choices(
    label: Int,
    hint: String?,
    note: (String?) -> Unit,
    options: List<Pair<T, Any>>,
    current: T,
    choose: (T) -> Unit,
    first: Boolean = false,
    /** 第一个 chip 的额外修饰：用来把「向上」指回面板第一项。 */
    firstChipModifier: Modifier = Modifier,
) {
    SettingRow(label, hint, note, first) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            options.forEachIndexed { index, (value, text) ->
                Chip(
                    if (text is Int) stringResource(text) else text.toString(),
                    on = current == value,
                    modifier = if (index == 0) firstChipModifier else Modifier,
                ) { choose(value) }
            }
        }
    }
}

/** Parental PIN on or off; either way goes through the PIN pad (issue #10). */
@Composable
private fun PinChoice(onPin: (on: Boolean) -> Unit, onFocused: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf(false to R.string.st_pin_off, true to R.string.st_pin_on).forEach { (on, label) ->
            Chip(stringResource(label), on = AerialSettings.pinSet == on, onFocused = onFocused) {
                if (AerialSettings.pinSet != on) onPin(on)
            }
        }
    }
}

/** Where the weather is for and what it is now. The city is set on the phone page. */
@Composable
private fun WeatherValue() {
    val w = Weather.now
    val place = Weather.place
    val kind = w?.let {
        stringResource(
            when (it.kind) {
                WeatherKind.Clear -> R.string.wx_clear
                WeatherKind.PartlyCloudy -> R.string.wx_partly_cloudy
                WeatherKind.Cloudy -> R.string.wx_cloudy
                WeatherKind.Fog -> R.string.wx_fog
                WeatherKind.Rain -> R.string.wx_rain
                WeatherKind.Snow -> R.string.wx_snow
                WeatherKind.Thunder -> R.string.wx_thunder
            },
        )
    }
    BasicText(
        if (w != null) listOfNotNull(place, "${w.celsius}° $kind").joinToString(" · ") else stringResource(R.string.wp_weather_none),
        style = Type.Body.copy(color = Palette.SecondaryLabel),
        modifier = Modifier.padding(end = 8.dp),
    )
}

/** A pill to pick one of a few options: a check on the chosen one, white when focused. */
@Composable
private fun Chip(label: String, on: Boolean, onFocused: (() -> Unit)? = null, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Pressable(onClick = onClick, focusedScale = 1.06f, modifier = modifier) { state ->
        if (onFocused != null) LaunchedEffect(state.focused) { if (state.focused) onFocused() }
        val bg by animateColorAsState(
            when {
                state.focused -> Palette.Focus
                on -> Palette.FillStrong
                else -> Palette.Fill
            },
            tween(140, easing = Motion.EaseOut), label = "chip-bg",
        )
        val fg = if (state.focused) Palette.OnFocus else Palette.Label
        Row(
            Modifier.clip(RoundedCornerShape(50)).drawBehind { drawRect(bg) }.height(40.dp).padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (on) GlyphIcon(Glyph.Check, fg, 14.dp)
            BasicText(label, style = Type.Body.copy(color = fg))
        }
    }
}

/** A pill that does something rather than choosing a value: white when focused, a glyph after its label. */
@Composable
private fun ActionChip(label: String, glyph: Glyph, onClick: () -> Unit) {
    Pressable(onClick = onClick, focusedScale = 1.06f) { state ->
        val bg by animateColorAsState(if (state.focused) Palette.Focus else Palette.FillStrong, tween(140, easing = Motion.EaseOut), label = "action-bg")
        val fg = if (state.focused) Palette.OnFocus else Palette.Label
        Row(
            Modifier.clip(RoundedCornerShape(50)).drawBehind { drawRect(bg) }.height(40.dp).padding(start = 20.dp, end = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            BasicText(label, style = Type.Body.copy(color = fg))
            GlyphIcon(glyph, fg, 18.dp)
        }
    }
}

@Composable
private fun ScreensaverChoice(onStart: () -> Unit) {
    // The choice first, then the action that tries it.
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf(
            ScreensaverMode.Aerial to R.string.ss_aerial,
            ScreensaverMode.Photos to R.string.ss_photos,
            ScreensaverMode.Clock to R.string.ss_clock,
            ScreensaverMode.Videos to R.string.ss_videos,
            ScreensaverMode.Black to R.string.ss_black,
        ).forEach { (mode, label) ->
            Chip(stringResource(label), on = Wallpapers.screensaver == mode) { Wallpapers.chooseScreensaver(mode) }
        }
        Spacer(Modifier.width(6.dp))
        Pressable(onClick = onStart, focusedScale = 1.06f) { state ->
            val bg by animateColorAsState(if (state.focused) Palette.Focus else Palette.FillStrong, tween(140, easing = Motion.EaseOut), label = "ss-start")
            val fg = if (state.focused) Palette.OnFocus else Palette.Label
            Row(
                Modifier.clip(RoundedCornerShape(50)).drawBehind { drawRect(bg) }.height(40.dp).padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GlyphIcon(Glyph.Play, fg, 14.dp)
                BasicText(stringResource(R.string.ss_start), style = Type.Body.copy(color = fg))
            }
        }
    }
}

@Composable
private fun PhoneCard(url: String?, qr: ImageBitmap?) {
    // 户主要求的顺序（从上到下）：
    //   用手机或电脑设置 → 二维码 → 地址 → 扫码说明 → 求打赏 → 打赏码 → 两行文案
    // 整列撑满面板高度并均匀分布，不挤在顶部。
    Column(
        Modifier.width(220.dp).fillMaxHeight().padding(top = 4.dp, bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            BasicText(stringResource(R.string.wp_phone_title), style = Type.Headline)
            Spacer(Modifier.height(8.dp))
            Box(
                Modifier.size(132.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (qr != null) {
                    // 橙龙定制：二维码默认遮住，点一下才显示（防止别人直接扫走）
                    app.orchard.tv.ui.components.MaskedQr(qr = qr, size = 116.dp)
                } else {
                    GlyphIcon(Glyph.Offline, Color.Black.copy(alpha = 0.35f), 32.dp)
                }
            }
            if (url != null) {
                Spacer(Modifier.height(6.dp))
                // The whole address, token and all, to type into a computer's browser. No trailing slash.
                BasicText(
                    url.removePrefix("http://"),
                    style = Type.Body.copy(color = Palette.Label),
                )
            }
            Spacer(Modifier.height(4.dp))
            BasicText(
                stringResource(if (url != null) R.string.wp_phone_body else R.string.wp_phone_offline),
                style = Type.Caption.copy(
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    color = Palette.SecondaryLabel,
                ),
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
        // 打赏：标题 → 打赏码 → 两行文案
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            BasicText(stringResource(R.string.donate_title), style = Type.Headline)
            Spacer(Modifier.height(6.dp))
            androidx.compose.foundation.Image(
                painter = androidx.compose.ui.res.painterResource(R.drawable.donate),
                contentDescription = null,
                modifier = Modifier
                    .size(112.dp)
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp)),
            )
            Spacer(Modifier.height(6.dp))
            BasicText(
                stringResource(R.string.donate_line1),
                style = Type.Caption.copy(
                    color = Palette.SecondaryLabel,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                ),
            )
            Spacer(Modifier.height(2.dp))
            BasicText(
                stringResource(R.string.donate_line2),
                style = Type.Caption.copy(
                    color = Palette.SecondaryLabel,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                ),
            )
        }
    }
}

private val SheetHeight = 430.dp
private val SheetCorner = 30.dp

/**
 * How much of the screen's bottom the settled sheet hides whole: its height less its rounded top
 * corners, under which Home shows. Home drew all of itself under the opaque sheet every frame,
 * three full-screen layers and the tiles that nobody sees (Xiaomi MiTV-MFTR0).
 */
val SheetCovers = SheetHeight - SheetCorner
