package app.orchard.tv.ui.wallpaper

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.orchard.tv.R
import app.orchard.tv.ui.home.PetFamily
import app.orchard.tv.ui.home.PetKind
import app.orchard.tv.ui.home.PetMode
import app.orchard.tv.ui.home.PetSize
import app.orchard.tv.settings.AerialSettings
import app.orchard.tv.settings.WeatherStyle
import app.orchard.tv.settings.FocusStyle
import app.orchard.tv.settings.UiSounds
import app.orchard.tv.system.Sounds
import app.orchard.tv.ui.components.Pressable
import app.orchard.tv.ui.components.consumeTaps
import app.orchard.tv.ui.components.dismissOnTap
import app.orchard.tv.ui.components.liquidGlass
import app.orchard.tv.ui.components.MaskedQr
import app.orchard.tv.ui.theme.Glyph
import app.orchard.tv.ui.theme.GlyphIcon
import app.orchard.tv.ui.theme.Motion
import app.orchard.tv.ui.theme.Palette
import app.orchard.tv.ui.theme.Type
import app.orchard.tv.wallpaper.PhoneServer
import app.orchard.tv.wallpaper.AerialFormats
import app.orchard.tv.wallpaper.AerialQuality
import app.orchard.tv.wallpaper.ScreensaverMode
import app.orchard.tv.wallpaper.Wallpaper
import app.orchard.tv.wallpaper.WallpaperKind
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import app.orchard.tv.wallpaper.Wallpapers
import app.orchard.tv.weather.Weather
import app.orchard.tv.weather.WeatherKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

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
) {
    val context = LocalContext.current
    var phoneUrl by remember { mutableStateOf<String?>(null) }
    var qr by remember { mutableStateOf<ImageBitmap?>(null) }

    BackHandler(enabled = visible, onBack = onDismiss)

    // The phone page listens all the time (MainActivity starts it); this only puts the address
    // on screen, with the port actually in use and the network as it is right now.
    LaunchedEffect(visible) {
        if (visible) {
            val url = withContext(Dispatchers.IO) { PhoneServer.start(context) ?: PhoneServer.address(context) }
            phoneUrl = url
            qr = url?.let { withContext(Dispatchers.Default) { PhoneServer.qr(it).asImageBitmap() } }
        }
    }

    AnimatedVisibility(visible = visible, enter = fadeIn(tween(220)), exit = fadeOut(tween(180)), modifier = Modifier.fillMaxSize()) {
        // A tap above the sheet closes it, back to Control Center as Back does.
        Box(Modifier.fillMaxSize().dismissOnTap(onDismiss).background(Color.Black.copy(alpha = 0.25f)))
    }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(200)) + slideInVertically(tween(380, easing = Motion.Drawer)) { it / 3 },
            exit = fadeOut(tween(160)) + slideOutVertically(tween(200, easing = Motion.EaseOut)) { it / 4 },
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(360.dp)
                    .consumeTaps()
                    // Glass made from the wallpaper itself, opaque: Home is not blurred behind
                    // this sheet, so the wallpaper above it stays sharp while you choose, and the
                    // app grid must not show through.
                    .liquidGlass(30.dp, bottomCorners = false)
                    .padding(start = 40.dp, end = 32.dp, top = 24.dp),
            ) {
                val scroll = rememberScrollState()
                val scope = rememberCoroutineScope()
                // How Home looks, in the order you see it: the picture behind everything, how Home
                // is laid out over it, what replaces it when idle, then the weather and the PIN.
                // Settings sit in tvOS-style grouped rows; each group's note follows the focused row.
                Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(scroll)) {
                    BasicText(stringResource(R.string.wp_title), style = Type.LargeTitle)
                    Spacer(Modifier.height(16.dp))
                    SectionTitle(R.string.wp_wallpaper)
                    WallpaperRows()

                    Spacer(Modifier.height(6.dp))
                    SectionTitle(R.string.st_home_layout)
                    // What is on Home and where; then the clock; then how the remote feels.
                    Group { note ->
                        Choices(
                            R.string.st_layout, stringResource(R.string.st_home_layout_hint), note,
                            listOf(true to R.string.st_home_one_row, false to R.string.st_home_standard),
                            AerialSettings.oneRowHome, AerialSettings::chooseOneRowHome, first = true,
                        )
                        // Two rows show the second row whole; only one row has a peek to hide.
                        if (AerialSettings.oneRowHome) Choices(
                            R.string.st_peek, stringResource(R.string.st_peek_hint), note,
                            listOf(true to R.string.st_peek_show, false to R.string.st_peek_hide),
                            AerialSettings.peekNextRow, AerialSettings::choosePeekNextRow,
                        )
                        // 「透明度」：数字越大越透。内部存的是不透明度，选中值在这里换算。
                        // 1% = 几乎实心，50% = 半透，99% = 几乎看不见，不显示 = 没有底板。
                        Choices(
                            R.string.st_plate, stringResource(R.string.st_plate_hint), note,
                            listOf(
                                99 to R.string.st_plate_t1,
                                50 to R.string.st_plate_t50,
                                1 to R.string.st_plate_t99,
                                0 to R.string.st_plate_none,
                            ),
                            when {
                                AerialSettings.plateOpacity <= 0 -> 0
                                AerialSettings.plateOpacity >= 99 -> 99
                                AerialSettings.plateOpacity >= 50 -> 50
                                else -> 1
                            },
                            AerialSettings::choosePlateOpacity,
                        )
                        Choices(
                            R.string.st_names, stringResource(R.string.st_names_hint), note,
                            listOf(false to R.string.st_names_focused, true to R.string.st_names_all),
                            AerialSettings.showAllNames, AerialSettings::chooseShowAllNames,
                        )
                        // 每行列数已经按图标样式自动定了（横幅 6、方格 7），这个选项不再起作用，去掉。
                        Choices(
                            R.string.st_square_icons, stringResource(R.string.st_square_icons_hint), note,
                            listOf(false to R.string.st_square_icons_banner, true to R.string.st_square_icons_square),
                            AerialSettings.squareIcons, AerialSettings::chooseSquareIcons,
                        )
                        // 图标数量：横幅、方形都是 4..8，两种样式各记各的。
                        Choices(
                            R.string.st_columns, stringResource(R.string.st_columns_hint), note,
                            listOf(
                                4 to R.string.st_columns_4,
                                5 to R.string.st_columns_5,
                                6 to R.string.st_columns_6,
                                7 to R.string.st_columns_7,
                                8 to R.string.st_columns_8,
                            ),
                            if (AerialSettings.squareIcons) AerialSettings.columnsSquare else AerialSettings.columnsBanner,
                            AerialSettings::chooseColumns,
                        )
                        // 焦点样式和按键声音：属于「桌面上怎么显示、怎么响应」，跟着图标设置。
                        Choices(
                            R.string.st_focus_style,
                            stringResource(if (AerialSettings.focusStyle == FocusStyle.HighContrast) R.string.st_focus_high_hint else R.string.st_focus_standard_hint),
                            note,
                            listOf(FocusStyle.HighContrast to R.string.st_focus_high, FocusStyle.Standard to R.string.st_focus_standard),
                            AerialSettings.focusStyle, AerialSettings::chooseFocusStyle,
                        )
                        Choices(
                            R.string.st_sounds,
                            stringResource(if (AerialSettings.uiSounds == UiSounds.Tv) R.string.st_sounds_tv_hint else R.string.st_sounds_hint),
                            note,
                            listOf(UiSounds.Tv to R.string.st_sounds_tv, UiSounds.Aerial to R.string.st_sounds_aerial, UiSounds.Off to R.string.st_off),
                            AerialSettings.uiSounds, { AerialSettings.chooseUiSounds(it); Sounds.prepare() },
                        )
                        // Apps taken off Home are kept with the rest of how Home looks.
                        SettingRow(R.string.st_hidden_apps, stringResource(R.string.st_hidden_apps_hint), note) {
                            ActionChip(
                                if (hiddenCount == 0) stringResource(R.string.st_hidden_none) else stringResource(R.string.st_hidden_count, hiddenCount),
                                Glyph.ChevronRight,
                                onHiddenApps,
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    // 桌面宠物单独一张卡片：先选模式，再按模式选形象 / 家庭。
                    Group { note ->
                        Choices(
                            R.string.st_pet_mode, stringResource(R.string.st_pet_mode_hint), note,
                            listOf(
                                PetMode.Single to R.string.st_pet_mode_single,
                                PetMode.Family to R.string.st_pet_mode_family,
                            ),
                            AerialSettings.petMode, AerialSettings::choosePetMode, first = true,
                        )
                        if (AerialSettings.petMode == PetMode.Single) {
                            // 单个：只有三只 —— 橙小龙、佩奇、布鲁伊（外加「关」）
                            Choices(
                                R.string.st_pet, stringResource(R.string.st_pet_hint), note,
                                listOf(
                                    PetKind.Off to R.string.st_pet_off,
                                    PetKind.Long to R.string.st_pet_long,
                                    PetKind.Peppa to R.string.st_pet_peppa,
                                    PetKind.Bluey to R.string.st_pet_bluey,
                                ),
                                AerialSettings.pet, AerialSettings::choosePet,
                            )
                        } else {
                            Choices(
                                R.string.st_pet_family, stringResource(R.string.st_pet_family_hint), note,
                                listOf(
                                    PetFamily.Bluey to R.string.st_pet_family_bluey,
                                    PetFamily.Peppa to R.string.st_pet_family_peppa,
                                ),
                                AerialSettings.petFamily, AerialSettings::choosePetFamily,
                            )
                        }
                        Choices(
                            R.string.st_pet_move, stringResource(R.string.st_pet_move_hint), note,
                            listOf(false to R.string.st_pet_move_walk, true to R.string.st_pet_move_dance),
                            AerialSettings.petDances, AerialSettings::choosePetDances,
                        )
                        Choices(
                            R.string.st_pet_size, stringResource(R.string.st_pet_size_hint), note,
                            listOf(
                                PetSize.Small to R.string.st_pet_size_s,
                                PetSize.Medium to R.string.st_pet_size_m,
                                PetSize.Large to R.string.st_pet_size_l,
                            ),
                            AerialSettings.petSize, AerialSettings::choosePetSize,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Group { note ->
                        Choices(
                            R.string.st_clock, stringResource(R.string.st_clock_hint), note,
                            listOf(
                                0 to R.string.st_clock_left,
                                1 to R.string.st_clock_center,
                                2 to R.string.st_clock_right,
                            ),
                            when {
                                AerialSettings.clockCenter -> 1
                                AerialSettings.clockRight -> 2
                                else -> 0
                            },
                            { where ->
                                AerialSettings.chooseClockCenter(where == 1)
                                if (where != 1) AerialSettings.chooseClockRight(where == 2)
                            },
                            first = true,
                        )
                        Choices(
                            R.string.st_clock_size, stringResource(R.string.st_clock_size_hint), note,
                            listOf(false to R.string.st_clock_small, true to R.string.st_clock_large),
                            AerialSettings.largeClock, AerialSettings::chooseLargeClock,
                        )
                        // 天气样式跟着时钟走：都是时钟那一块怎么显示。
                        Choices(
                            R.string.st_weather_style, stringResource(R.string.st_weather_style_hint), note,
                            listOf(
                                WeatherStyle.Brief to R.string.st_weather_style_brief,
                                WeatherStyle.Hours to R.string.st_weather_style_hours,
                                WeatherStyle.Big to R.string.st_weather_style_big,
                            ),
                            AerialSettings.weatherStyle, AerialSettings::chooseWeatherStyle,
                        )
                    }

                    Spacer(Modifier.height(22.dp))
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
                            Choices(
                                R.string.ss_quality, stringResource(R.string.ss_quality_hint), note,
                                listOf(AerialQuality.Auto to R.string.ss_quality_auto, AerialQuality.Hd to R.string.ss_quality_hd) +
                                    listOf(AerialQuality.Uhd to R.string.ss_quality_uhd, AerialQuality.DolbyVision to R.string.ss_quality_dv)
                                        .filter { it.first in qualities },
                                AerialSettings.aerialQuality, AerialSettings::chooseAerialQuality,
                            )
                        }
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
                        // Some firmware has no Recent-tasks screen, so holding Home did nothing there.
                        Choices(
                            R.string.ss_home_hold, stringResource(R.string.ss_home_hold_hint), note,
                            listOf(false to R.string.ss_home_hold_recents, true to R.string.ss_home_hold_cleanup),
                            AerialSettings.homeHoldCleanup, AerialSettings::chooseHomeHoldCleanup,
                        )
                        // Video wallpapers: a SurfaceView is cheapest, a TextureView is the only one
                        // that appears in screenshots and screen recordings.
                        Choices(
                            R.string.wp_video_mode, stringResource(R.string.wp_video_mode_hint), note,
                            listOf(false to R.string.wp_video_mode_smooth, true to R.string.wp_video_mode_capture),
                            AerialSettings.videoTextureView, AerialSettings::chooseVideoTextureView,
                        )
                    }

                    Spacer(Modifier.height(22.dp))
                    SectionTitle(R.string.wp_weather)
                    Group(stringResource(if (Weather.chosen) R.string.wp_weather_chosen else R.string.wp_weather_guessed)) { note ->
                        SettingRow(R.string.wp_weather_city, null, note, first = true) { WeatherValue() }
                    }

                    // One row says what it is; a title over it would only repeat it.
                    Spacer(Modifier.height(10.dp))
                    Group(stringResource(R.string.st_pin_hint)) { note ->
                        SettingRow(R.string.st_pin, null, note, first = true) {
                            // The last row that takes focus: bring the note under it into view too.
                            PinChoice(onPin, onFocused = { scope.launch { scroll.animateScrollTo(scroll.maxValue) } })
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }
                Spacer(Modifier.width(28.dp))
                PhoneCard(phoneUrl, qr)
            }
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
private fun WallpaperRows() {
    val items = Wallpapers.items
    val selected = Wallpapers.selectedId
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { first.requestFocus() }
    }
    val dailyTitle = stringResource(R.string.wp_daily_latest)
    val rotateTitle = stringResource(R.string.wp_photos_rotate)
    val list = remember(items, selected, dailyTitle, rotateTitle) {
        buildList {
            addAll(items.filter { it.kind == WallpaperKind.Live })
            if (items.any { it.kind == WallpaperKind.Daily }) add(Wallpaper(Wallpapers.LATEST_DAILY, WallpaperKind.Daily, dailyTitle))
            // Every daily photo on hand, the kept ones first: the row is where they are kept.
            addAll(items.filter { it.kind == WallpaperKind.Daily && it.id != Wallpapers.LATEST_DAILY })
                    // The owner's own picture, right after the daily photo.
                    addAll(items.filter { it.kind == WallpaperKind.Bundled })
                    // The owner's own films, from the phone page's videos.
                    addAll(items.filter { it.kind == WallpaperKind.Video })
            val photos = items.filter { it.kind == WallpaperKind.Photo }
            // With two or more, one card takes turns through all of them, one a day (#27).
            if (photos.size > 1) add(Wallpaper(Wallpapers.ROTATE_PHOTOS, WallpaperKind.Photo, rotateTitle))
            addAll(photos)
            addAll(items.filter { it.kind == WallpaperKind.Builtin && (it.id in Wallpapers.FEATURED_BUILTINS || it.id == selected) })
            addAll(items.filter { it.kind == WallpaperKind.Auto })
        }
    }
    var note by remember { mutableStateOf<String?>(null) }
    // A row clips to its bounds, and the focused card grows by 8%: room on the left for that,
    // with the row moved back by as much so the cards still line up with the titles.
    LazyRow(
        modifier = Modifier.offset(x = (-10).dp),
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
    wp.id == Wallpapers.LATEST_DAILY -> stringResource(R.string.wp_daily_note)
    wp.id == Wallpapers.ROTATE_PHOTOS -> stringResource(R.string.wp_photos_rotate_note)
    wp.kind == WallpaperKind.Photo -> stringResource(R.string.wp_photo_note)
    wp.kind == WallpaperKind.Video -> stringResource(R.string.wp_video_note)
    wp.kind == WallpaperKind.Auto -> stringResource(R.string.wp_auto_note)
    wp.kind == WallpaperKind.Daily && wp.id != Wallpapers.LATEST_DAILY ->
        (wp.caption ?: wp.title) + "　·　" + stringResource(R.string.wp_daily_keep)
    wp.kind == WallpaperKind.Daily -> wp.caption
    else -> null
}

@Composable
private fun WallpaperCard(wp: Wallpaper, focusRequester: FocusRequester?, onFocused: () -> Unit) {
    val selected = Wallpapers.selectedId == wp.id
    val dailyPast = wp.kind == WallpaperKind.Daily && wp.id != Wallpapers.LATEST_DAILY
    val favourite = dailyPast && Wallpapers.isFavourite(wp.id)
    val thumb by produceState<ImageBitmap?>(null, wp.id, Wallpapers.items) {
        value = withContext(Dispatchers.Default) { Wallpapers.thumbnail(wp.id)?.asImageBitmap() }
    }
    // 长按确定键 = 收藏；短按仍是选中。菜单键不能用：它被控制中心占了。
    // 按住到点就生效，松手才有反应等于让人猜自己按够了没有。
    val scope = rememberCoroutineScope()
    var holdJob by remember(wp.id) { mutableStateOf<Job?>(null) }
    var held by remember(wp.id) { mutableStateOf(false) }
    Pressable(
        onClick = { Wallpapers.select(wp.id) },
        focusRequester = focusRequester,
        focusedScale = 1.08f,
        onKey = { event ->
            val select = event.key == Key.DirectionCenter || event.key == Key.Enter
            if (!dailyPast || !select) {
                false
            } else when (event.type) {
                KeyEventType.KeyDown -> {
                    if (event.nativeKeyEvent.repeatCount == 0) {
                        held = false
                        holdJob?.cancel()
                        holdJob = scope.launch {
                            delay(600)
                            // Still down when the timer fires: keep or drop the photo now, and mark
                            // the press so the release does not also choose it.
                            held = true
                            Wallpapers.toggleFavourite(wp)
                        }
                    }
                    false
                }
                KeyEventType.KeyUp -> {
                    holdJob?.cancel()
                    holdJob = null
                    if (held) { held = false; true } else false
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
                    .clip(RoundedCornerShape(12.dp))
                    .background(Palette.Fill)
                    .border(
                        if (state.focused || selected) 3.dp else 1.dp,
                        when {
                            state.focused -> Palette.Focus
                            selected -> Palette.Focus.copy(alpha = 0.55f)
                            else -> Palette.Hairline
                        },
                        RoundedCornerShape(12.dp),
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
                if (wp.kind == WallpaperKind.Live) {
                    GlyphIcon(Glyph.Play, Color.White, 22.dp, Modifier.align(Alignment.BottomStart).padding(7.dp))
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
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.05f))
            .onFocusChanged { inside = it.hasFocus },
    ) { rows { focusedNote = it } }
    Box(Modifier.height(38.dp).padding(start = 16.dp, top = 7.dp)) {
        (if (inside) focusedNote ?: note else note)?.let {
            BasicText(it, style = Type.Caption.copy(color = Palette.TertiaryLabel), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** One row: the setting's name on the left, its control on the right, a hairline above all but the first. */
@Composable
private fun SettingRow(label: Int, hint: String?, note: (String?) -> Unit, first: Boolean = false, control: @Composable () -> Unit) {
    if (!first) Box(Modifier.padding(start = 18.dp).fillMaxWidth().height(1.dp).background(Palette.Hairline))
    Row(
        Modifier
            .fillMaxWidth()
            .height(58.dp)
            .padding(start = 18.dp, end = 10.dp)
            .onFocusChanged { if (it.hasFocus) note(hint) },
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
) {
    SettingRow(label, hint, note, first) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            options.forEach { (value, text) ->
                Chip(if (text is Int) stringResource(text) else text.toString(), on = current == value) { choose(value) }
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
private fun Chip(label: String, on: Boolean, onFocused: (() -> Unit)? = null, onClick: () -> Unit) {
    Pressable(onClick = onClick, focusedScale = 1.06f) { state ->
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
            Modifier.clip(RoundedCornerShape(50)).background(bg).height(40.dp).padding(horizontal = 20.dp),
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
            Modifier.clip(RoundedCornerShape(50)).background(bg).height(40.dp).padding(start = 20.dp, end = 14.dp),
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
            ScreensaverMode.FlipClock to R.string.ss_flip_clock,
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
                Modifier.clip(RoundedCornerShape(50)).background(bg).height(40.dp).padding(horizontal = 20.dp),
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
    Column(Modifier.width(220.dp).padding(top = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (qr != null) {
            // Hidden until asked for, like the code on the files page: it is recorded with Home.
            MaskedQr(qr = qr, size = 176.dp, corner = 18.dp)
        } else {
            Box(
                Modifier.size(176.dp).clip(RoundedCornerShape(18.dp)).background(Color.White).padding(14.dp),
                contentAlignment = Alignment.Center,
            ) {
                GlyphIcon(Glyph.Offline, Color.Black.copy(alpha = 0.35f), 40.dp)
            }
        }
        Spacer(Modifier.height(14.dp))
        BasicText(stringResource(R.string.wp_phone_title), style = Type.Headline)
        Spacer(Modifier.height(4.dp))
        BasicText(
            stringResource(if (url != null) R.string.wp_phone_body else R.string.wp_phone_offline),
            style = Type.Caption.copy(textAlign = androidx.compose.ui.text.style.TextAlign.Center),
        )
        if (url != null) {
            Spacer(Modifier.height(6.dp))
            BasicText(PhoneServer.display(url), style = Type.Caption.copy(color = Palette.TertiaryLabel))
        }
    }
}
