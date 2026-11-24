package app.orchard.tv.ui.wallpaper

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.orchard.tv.ui.components.smoothBorder
import app.orchard.tv.ui.home.focusLens
import app.orchard.tv.ui.home.liquidRingScale
import app.orchard.tv.ui.home.rememberFocusGleam
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.orchard.tv.R
import app.orchard.tv.ui.components.Pressable
import app.orchard.tv.ui.components.consumeTaps
import app.orchard.tv.ui.theme.Palette
import app.orchard.tv.ui.theme.Type
import app.orchard.tv.weather.Cities
import app.orchard.tv.weather.Weather
import kotlinx.coroutines.launch

/**
 * 橙龙定制：在电视上直接选天气城市，不用手机页。Two steps in one sheet: the provinces, then that
 * province's cities, the names [Cities.find] takes, so 「苏州」 and 「江苏苏州」 are the same place.
 * The first chip each step is the way back — to the provinces, or to the automatic place the
 * system's network location and the IP services work out. A city picked here is the owner's
 * ([Weather.choose] marks it so): no guess replaces it, not on an upgrade either.
 */
@Composable
fun WeatherCityPicker(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var province by remember { mutableStateOf<String?>(null) }
    var waiting by remember { mutableStateOf(false) }
    val provinces = remember { runCatching { Cities.provinces(context) }.getOrDefault(emptyList()) }
    val cities = remember(province) {
        province?.let { p -> runCatching { Cities.ofProvince(context, p) }.getOrDefault(emptyList()) } ?: emptyList()
    }
    val first = remember { FocusRequester() }
    LaunchedEffect(province, waiting) { if (!waiting) runCatching { first.requestFocus() } }
    BackHandler { if (province != null) province = null else onDismiss() }

    val automatic = stringResource(R.string.wx_city_auto)
    val back = stringResource(R.string.wx_city_province)
    val entries: List<Pair<String, () -> Unit>> = if (province == null) {
        listOf(automatic to {
            Weather.useNetworkLocation()
            onDismiss()
        }) + provinces.map { p -> p to { province = p } }
    } else {
        listOf(back to { province = null }) + cities.map { c ->
            c.name to {
                if (!waiting) {
                    waiting = true
                    scope.launch {
                        runCatching { Weather.choose(c.name) }
                        waiting = false
                        onDismiss()
                    }
                }
            }
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.72f)).consumeTaps(),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                Modifier
                    .width(1040.dp)
                    .heightIn(max = 640.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF1C1C1E))
                    .padding(28.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                BasicText(stringResource(R.string.wx_city_title), style = Type.LargeTitle)
                Spacer(Modifier.height(8.dp))
                BasicText(
                    listOfNotNull(
                        stringResource(R.string.wx_city_pick_province),
                        Weather.place,
                        if (Weather.chosen) null else stringResource(R.string.wx_city_auto_on),
                    ).joinToString(" · "),
                    style = Type.Caption.copy(color = Palette.SecondaryLabel),
                )
                Spacer(Modifier.height(18.dp))
                if (waiting) {
                    BasicText(stringResource(R.string.wx_city_busy), style = Type.Body.copy(color = Palette.SecondaryLabel))
                    Spacer(Modifier.height(12.dp))
                }
                val perRow = if (province == null) 7 else 8
                entries.chunked(perRow).forEachIndexed { rowIndex, row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
                        row.forEachIndexed { index, (label, action) ->
                            PickChip(
                                label = label,
                                focusRequester = if (rowIndex == 0 && index == 0) first else null,
                                onClick = action,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** A pickable name: white on the focused one, a filled pill otherwise. */
@Composable
private fun PickChip(label: String, focusRequester: FocusRequester? = null, onClick: () -> Unit) {
    Pressable(
        onClick = onClick,
        focusRequester = focusRequester,
        focusedScale = 1.04f,
        modifier = Modifier.padding(end = 10.dp, bottom = 10.dp),
    ) { state ->
        // 焦点跟面板里其它行一致：白 0.08 填充 + 1.5dp 白 0.55 描边，文字变白（原来整块纯白底）。
        val background = if (state.focused) Color.White.copy(alpha = 0.08f) else Palette.Fill
        val edge by androidx.compose.animation.core.animateFloatAsState(
            if (state.focused) 1f else 0f, androidx.compose.animation.core.tween(140), label = "city-edge",
        )
        val foreground = if (state.focused) Color.White else Palette.Label
        Box(
            Modifier
                .smoothBorder(1.5.dp, Color.White.copy(alpha = 0.55f * edge * liquidRingScale), 21.dp)
                .focusLens(state.focused, 21.dp, rememberFocusGleam(state.focused))
                .clip(RoundedCornerShape(50))
                .background(background)
                .height(42.dp)
                .padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(label, style = Type.Body.copy(color = foreground))
        }
    }
}
