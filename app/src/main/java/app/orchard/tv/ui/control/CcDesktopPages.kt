package app.orchard.tv.ui.control

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.unit.sp
import app.orchard.tv.ui.theme.Palette
import app.orchard.tv.ui.wallpaper.LocalCompactDesktop
import app.orchard.tv.ui.wallpaper.LocalPageFocus
import app.orchard.tv.ui.wallpaper.PageFocus
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.orchard.tv.CcPage
import app.orchard.tv.HomeViewModel
import app.orchard.tv.Overlay
import app.orchard.tv.R
import app.orchard.tv.ui.home.MenuRow
import app.orchard.tv.ui.theme.Glyph
import app.orchard.tv.ui.theme.Type
import app.orchard.tv.ui.control.MEMO_CATFISH
import androidx.compose.runtime.withFrameNanos
import app.orchard.tv.ui.wallpaper.Group
import app.orchard.tv.ui.wallpaper.ClockWeatherSection
import app.orchard.tv.ui.wallpaper.DesktopLooksSection
import app.orchard.tv.ui.wallpaper.FeelSection
import app.orchard.tv.ui.wallpaper.PetSection
import app.orchard.tv.ui.wallpaper.PondSection
import app.orchard.tv.ui.wallpaper.SectionTitle
import app.orchard.tv.ui.wallpaper.WallpaperScreensaverSection
import androidx.compose.runtime.withFrameNanos

/**
 * Control Center's「桌面设置」: how Home looks — layout, rows, tray, names, icons, hidden apps,
 * long press — and how the remote feels. The rows themselves are the personalize sheet's, so the
 * two pages cannot drift apart; this page only adds the way back.
 */
@Composable
internal fun DesktopSettingsPage(
    vm: HomeViewModel,
    takeFocus: Boolean,
    onHiddenApps: (() -> Unit)?,
) {
    val reqs = remember { mutableMapOf<String, FocusRequester>() }
    fun req(key: String) = reqs.getOrPut(key) { FocusRequester() }
    val first = req("back")
    LaunchedEffect(takeFocus) {
        if (!takeFocus) return@LaunchedEffect
        withFrameNanos { }
        restoreFocus(vm, MEMO_DESKTOP, { key -> req(key) }, first, has = { reqs.containsKey(it) })
    }
    val scroll = rememberScrollState()
    // 这页里每个 chip / 动作按钮都按自己的 key 记进 memo，重开就回到上次那一个按钮。
    val focus = remember(vm) {
        PageFocus(
            requester = { key -> req(key) },
            remember = { key -> vm.ccFocusMemo[MEMO_DESKTOP] = key },
        )
    }
    Column(Modifier.fillMaxSize().focusGroup()) {
        MenuRow(
            Glyph.ChevronLeft,
            stringResource(R.string.cc_title),
            focusRequester = first,
            upRequester = FocusRequester.Cancel,
            onFocused = { vm.ccFocusMemo[MEMO_DESKTOP] = "back" },
            onClick = { vm.overlay = Overlay.ControlCenter(CcPage.Main) },
        )
        BasicText(stringResource(R.string.cc_desktop_settings), style = Type.Title.copy(fontSize = 23.sp))
        Spacer(Modifier.height(6.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.Hairline))
        Column(Modifier.weight(1f).verticalScroll(scroll)) {
            CompositionLocalProvider(LocalCompactDesktop provides true, LocalPageFocus provides focus) {
                Spacer(Modifier.height(5.dp))
                SectionTitle(R.string.cc_desktop_look)
                DesktopLooksSection(upTo = first, hiddenCount = vm.hiddenApps.size, onHiddenApps = onHiddenApps,
                    hiddenRequester = req("hidden"), onHiddenFocused = { vm.ccFocusMemo[MEMO_DESKTOP] = "hidden" })
                Spacer(Modifier.height(6.dp))
                SectionTitle(R.string.cc_desktop_feel)
                FeelSection()
                Spacer(Modifier.height(6.dp))
                ClockWeatherSection()
            }
        }
    }
}

/** Control Center's「桌面宠物」: the same pet rows the personalize sheet has. */
@Composable
internal fun PetPage(vm: HomeViewModel, takeFocus: Boolean) {
    val reqs = remember { mutableMapOf<String, FocusRequester>() }
    fun req(key: String) = reqs.getOrPut(key) { FocusRequester() }
    val first = req("back")
    LaunchedEffect(takeFocus) {
        if (!takeFocus) return@LaunchedEffect
        withFrameNanos { }
        restoreFocus(vm, MEMO_PET, { key -> req(key) }, first, has = { reqs.containsKey(it) })
    }
    Column(Modifier.verticalScroll(rememberScrollState())) {
        MenuRow(
            Glyph.ChevronLeft,
            stringResource(R.string.cc_pet),
            focusRequester = first,
            upRequester = FocusRequester.Cancel,
            onFocused = { vm.ccFocusMemo[MEMO_PET] = "back" },
            onClick = { vm.overlay = Overlay.ControlCenter(CcPage.Main) },
        )
        Column(Modifier.padding(horizontal = 14.dp)) {
            Spacer(Modifier.height(10.dp))
            val focus = remember(vm) {
                PageFocus({ key -> req(key) }, { key -> vm.ccFocusMemo[MEMO_PET] = key })
            }
            CompositionLocalProvider(LocalCompactDesktop provides true, LocalPageFocus provides focus) {
                PetSection()
            }
        }
    }
}

/** Control Center's「壁纸屏保」: the personalize sheet's wallpaper rows, with a way back. */
@Composable
internal fun WallpaperPage(vm: HomeViewModel, takeFocus: Boolean, onStartScreensaver: () -> Unit) {
    val reqs = remember { mutableMapOf<String, FocusRequester>() }
    fun req(key: String) = reqs.getOrPut(key) { FocusRequester() }
    val first = req("back")
    LaunchedEffect(takeFocus) {
        if (!takeFocus) return@LaunchedEffect
        withFrameNanos { }
        restoreFocus(vm, MEMO_WALLPAPER, ::req, first, has = { reqs.containsKey(it) })
    }
    Column(Modifier.verticalScroll(rememberScrollState())) {
        MenuRow(
            Glyph.ChevronLeft,
            stringResource(R.string.cc_wallpaper),
            focusRequester = first,
            upRequester = FocusRequester.Cancel,
            // 从第一行按「下」第一个落到小猫钓鱼，不是「更多」。
            downRequester = req("catfish"),
            onFocused = { vm.ccFocusMemo[MEMO_WALLPAPER] = "back" },
            onClick = { vm.overlay = Overlay.ControlCenter(CcPage.Main) },
        )
        Column(Modifier.padding(horizontal = 14.dp)) {
            val focus = remember(vm) {
                PageFocus({ key -> req(key) }, { key -> vm.ccFocusMemo[MEMO_WALLPAPER] = key })
            }
            CompositionLocalProvider(LocalCompactDesktop provides true, LocalPageFocus provides focus) {
                WallpaperScreensaverSection(false, onStartScreensaver,
                    onOpenLibrary = { vm.wallpaperLibraryOpen = true },
                    onOpenSaverLibrary = { vm.saverLibraryOpen = true },
                    onOpenPond = { vm.overlay = Overlay.ControlCenter(CcPage.Pond) },
                    onOpenCatfish = { vm.overlay = Overlay.ControlCenter(CcPage.Catfish) },
                    moreRequester = req("more"), topRequester = first)
            }
        }
    }
}

/** Dedicated pond controls: Back returns to the wallpaper card, with independent focus memory. */
@Composable
internal fun PondPage(vm: HomeViewModel, takeFocus: Boolean) {
    val reqs = remember { mutableMapOf<String, FocusRequester>() }
    fun req(key: String) = reqs.getOrPut(key) { FocusRequester() }
    val first = req("back")
    val focus = remember(vm) {
        PageFocus({ key -> req(key) }, { key -> vm.ccFocusMemo[MEMO_POND] = key })
    }
    LaunchedEffect(takeFocus) {
        if (!takeFocus) return@LaunchedEffect
        withFrameNanos { }
        restoreFocus(vm, MEMO_POND, ::req, first, has = { reqs.containsKey(it) })
    }
    Column(Modifier.fillMaxSize().focusGroup()) {
        MenuRow(
            Glyph.ChevronLeft,
            stringResource(R.string.st_pond),
            focusRequester = first,
            upRequester = FocusRequester.Cancel,
            downRequester = req("s${R.string.st_pond_switch}.c0"),
            onFocused = { vm.ccFocusMemo[MEMO_POND] = "back" },
            onClick = { vm.overlay = Overlay.ControlCenter(CcPage.Wallpaper) },
        )
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 14.dp)) {
            CompositionLocalProvider(LocalCompactDesktop provides true, LocalPageFocus provides focus) {
                PondSection(topRequester = first, showTitle = false)
            }
        }
    }
}

/** 小猫钓鱼的二级设置页：跟锦鲤池塘一样在控制中心里，返回到壁纸页，独立焦点记忆。 */
@Composable
internal fun CatfishPage(vm: HomeViewModel, takeFocus: Boolean) {
    val context = androidx.compose.ui.platform.LocalContext.current
    app.orchard.tv.fish.FishSettings.init(context)
    val reqs = remember { mutableMapOf<String, FocusRequester>() }
    fun req(key: String) = reqs.getOrPut(key) { FocusRequester() }
    val first = req("back")
    val focus = remember(vm) {
        PageFocus({ key -> req(key) }, { key -> vm.ccFocusMemo[MEMO_CATFISH] = key })
    }
    LaunchedEffect(takeFocus) {
        if (!takeFocus) return@LaunchedEffect
        withFrameNanos { }
        restoreFocus(vm, MEMO_CATFISH, ::req, first, has = { reqs.containsKey(it) })
    }
    Column(Modifier.fillMaxSize().focusGroup()) {
        // 这一页的行也要一条条接上：几何搜索在这个长列表里靠不住（会跳过行）。
        val switchOnReq = focus.requester("s${R.string.st_catfish_switch}.c1")
        val countReq = focus.requester("s${R.string.st_catfish_count}.c0")
        val tempoReq = focus.requester("s${R.string.st_catfish_tempo}.c0")
        val qualityReq = focus.requester("s${R.string.st_catfish_quality}.c0")
        val fpsReq = focus.requester("s${R.string.st_catfish_fps}.c0")
        val soundReq = focus.requester("s${R.string.st_catfish_sound}.c0")
        val soundOnReq = focus.requester("s${R.string.st_catfish_sound}.c1")
        val volumeReq = focus.requester("s${R.string.st_catfish_volume}.c0")
        MenuRow(
            Glyph.ChevronLeft,
            stringResource(R.string.st_catfish),
            focusRequester = first,
            upRequester = FocusRequester.Cancel,
            // 「下」先到开关行（以前直接指到养几条鱼，把开关跳过了）。
            downRequester = req("s${R.string.st_catfish_switch}.c0"),
            onFocused = { vm.ccFocusMemo[MEMO_CATFISH] = "back" },
            onClick = { vm.overlay = Overlay.ControlCenter(CcPage.Wallpaper) },
        )
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 14.dp)) {
            CompositionLocalProvider(LocalCompactDesktop provides true, LocalPageFocus provides focus) {
                Group { note ->
                    // 开关：跟锦鲤池塘一样，把小猫钓鱼设成壁纸（关掉还原之前那张）。
                    app.orchard.tv.ui.wallpaper.Choices(
                        R.string.st_catfish_switch, null, note,
                        listOf("off" to R.string.pond_off, "on" to R.string.pond_on),
                        if (app.orchard.tv.wallpaper.Wallpapers.catfishSelected) "on" else "off",
                        { key -> app.orchard.tv.wallpaper.Wallpapers.chooseCatfish(key == "on") },
                        first = true,
                        firstChipModifier = Modifier.focusProperties { up = first },
                        // 「下」到「养几条鱼」行。
                        downRequester = countReq,
                    )
                    // 养几条鱼：默认 20，前面 −5、后面 +5，中间显示当前条数（跟锦鲤池塘同一套）。
                    val alive = app.orchard.tv.fish.FishSettings.count
                    app.orchard.tv.ui.wallpaper.SettingRow(
                        R.string.st_catfish_count,
                        String.format(java.util.Locale.getDefault(), "现在 %d 尾，最多 40 尾", alive),
                        note,
                    ) {
                        val page = LocalPageFocus.current
                        app.orchard.tv.ui.wallpaper.ChipRow {
                            listOf(-5, 5).forEachIndexed { index, step ->
                                if (index == 1) BasicText(
                                    "$alive",
                                    style = Type.Body.copy(color = Palette.Label, textAlign = androidx.compose.ui.text.style.TextAlign.Center),
                                    modifier = Modifier.widthIn(min = 32.dp),
                                )
                                val key = "s${R.string.st_catfish_count}.c$index"
                                app.orchard.tv.ui.wallpaper.Chip(
                                    if (step > 0) "+5" else "−5",
                                    on = false,
                                    focusRequester = page?.requester(key),
                                    onFocused = page?.let { p -> { p.remember(key) } },
                                    modifier = Modifier.focusProperties {
                                        if (index == 0) left = FocusRequester.Cancel
                                        if (index == 1) right = FocusRequester.Cancel
                                        // 上下键：往上是开关，往下是节奏那行。
                                        if (index == 0) up = switchOnReq
                                        if (index == 1) down = tempoReq
                                    },
                                ) { app.orchard.tv.fish.FishSettings.chooseCount(alive + step) }
                            }
                        }
                    }
                    app.orchard.tv.ui.wallpaper.Choices(
                        R.string.st_catfish_tempo, null, note,
                        listOf(0.7f to R.string.pond_speed_slow, 1f to R.string.pond_speed_normal, 1.3f to R.string.pond_speed_fast),
                        app.orchard.tv.fish.FishSettings.tempo,
                        { app.orchard.tv.fish.FishSettings.chooseTempo(it) },
                        downRequester = qualityReq,
                    )
                    app.orchard.tv.ui.wallpaper.Choices(
                        R.string.st_catfish_quality, null, note,
                        listOf(720 to "720p · 更省资源", 1080 to "1080p · 更细腻"),
                        app.orchard.tv.fish.FishSettings.quality,
                        { app.orchard.tv.fish.FishSettings.chooseQuality(it) },
                        downRequester = fpsReq,
                    )
                    app.orchard.tv.ui.wallpaper.Choices(
                        R.string.st_catfish_fps, null, note,
                        listOf(30 to "30 帧 · 标准", 60 to "60 帧 · 流畅"),
                        app.orchard.tv.fish.FishSettings.fps,
                        { app.orchard.tv.fish.FishSettings.chooseFps(it) },
                        downRequester = soundReq,
                    )
                    // 声音（水声 + 猫打盹的呼噜声）总开关，跟锦鲤池塘的「声音」同一套样式。
                    app.orchard.tv.ui.wallpaper.Choices(
                        R.string.st_catfish_sound, null, note,
                        listOf(true to R.string.pond_on, false to R.string.pond_off),
                        app.orchard.tv.fish.FishSettings.sound,
                        { app.orchard.tv.fish.FishSettings.chooseSound(it) },
                        // 「下」到背景音量条；声音关着时音量条不渲染，「下」就交给几何搜索。
                        // 跟锦鲤池塘的声音行同一套处理（WallpaperSheet 里 pondSound 的判断）。
                        downRequester = if (app.orchard.tv.fish.FishSettings.sound) volumeReq else null,
                    )
                    // 声音开着才显示音量条，关着时整行不占地方——音量本来就是声音的一部分。
                    if (app.orchard.tv.fish.FishSettings.sound) {
                        // 背景音量条：跟锦鲤池塘同一套滑块（单行左右键调值，5% 一档吸附，默认 50%）。
                        app.orchard.tv.ui.wallpaper.PondVolumeSlider(
                            labelRes = R.string.st_catfish_volume,
                            label = stringResource(R.string.st_catfish_volume),
                            value = app.orchard.tv.fish.FishSettings.volume / 100f,
                            // 滑块也得有自己的 requester：不然记了位置也回不来，还白等半秒。
                            focusRequester = volumeReq,
                            up = soundOnReq,
                            onChange = { app.orchard.tv.fish.FishSettings.chooseVolume(Math.round(it * 100)) },
                        )
                    }
                }
            }
        }
    }
}

/**
 * The donate code that used to sit beside the wallpaper rows, now at the foot of the phone-setup
 * page: the page the owner opens when they want something from the phone.
 */
@Composable
internal fun DonateBlock() {
    Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
        Spacer(Modifier.height(8.dp))
        BasicText(
            stringResource(R.string.donate_title),
            style = Type.Title.copy(fontSize = 23.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(6.dp))
        androidx.compose.foundation.Image(
            painter = androidx.compose.ui.res.painterResource(R.drawable.donate),
            contentDescription = null,
            modifier = Modifier
                .size(216.dp),
            contentScale = androidx.compose.ui.layout.ContentScale.Fit,
        )
        Spacer(Modifier.height(6.dp))
        BasicText(
            stringResource(R.string.donate_line1),
            style = Type.Caption.copy(
                color = app.orchard.tv.ui.theme.Palette.SecondaryLabel,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            ),
        )
        BasicText(
            stringResource(R.string.donate_line2),
            style = Type.Caption.copy(
                color = app.orchard.tv.ui.theme.Palette.SecondaryLabel,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            ),
        )
    }
}
