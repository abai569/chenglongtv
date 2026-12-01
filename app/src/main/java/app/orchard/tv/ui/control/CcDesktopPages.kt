package app.orchard.tv.ui.control

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.orchard.tv.CcPage
import app.orchard.tv.HomeViewModel
import app.orchard.tv.Overlay
import app.orchard.tv.R
import app.orchard.tv.ui.home.MenuRow
import app.orchard.tv.ui.theme.Glyph
import app.orchard.tv.ui.theme.Type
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
        restoreFocus(vm, MEMO_DESKTOP, { key -> req(key) }, first)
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
                ClockWeatherSection()
                Spacer(Modifier.height(6.dp))
                SectionTitle(R.string.cc_desktop_feel)
                FeelSection()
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
        restoreFocus(vm, MEMO_PET, { key -> req(key) }, first)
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
        restoreFocus(vm, MEMO_WALLPAPER, ::req, first)
    }
    Column(Modifier.verticalScroll(rememberScrollState())) {
        MenuRow(
            Glyph.ChevronLeft,
            stringResource(R.string.cc_wallpaper),
            focusRequester = first,
            upRequester = FocusRequester.Cancel,
            downRequester = req("more"),
            onFocused = { vm.ccFocusMemo[MEMO_WALLPAPER] = "back" },
            onClick = { vm.overlay = Overlay.ControlCenter(CcPage.Main) },
        )
        Column(Modifier.padding(horizontal = 14.dp)) {
            val focus = remember(vm) {
                PageFocus({ key -> req(key) }, { key -> vm.ccFocusMemo[MEMO_WALLPAPER] = key },
                    { vm.ccFocusMemo[MEMO_WALLPAPER] })
            }
            CompositionLocalProvider(LocalCompactDesktop provides true, LocalPageFocus provides focus) {
                WallpaperScreensaverSection(false, onStartScreensaver,
                    onOpenLibrary = { vm.wallpaperLibraryOpen = true },
                    onOpenPond = { vm.overlay = Overlay.ControlCenter(CcPage.Pond) },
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
        PageFocus({ key -> req(key) }, { key -> vm.ccFocusMemo[MEMO_POND] = key },
            { vm.ccFocusMemo[MEMO_POND] })
    }
    LaunchedEffect(takeFocus) {
        if (!takeFocus) return@LaunchedEffect
        withFrameNanos { }
        restoreFocus(vm, MEMO_POND, ::req, first)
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
