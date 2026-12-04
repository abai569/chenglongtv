package app.orchard.tv.ui.wallpaper

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.orchard.tv.R
import app.orchard.tv.settings.AerialSettings
import app.orchard.tv.settings.ClockPlace
import app.orchard.tv.settings.WeatherStyle

@Composable
internal fun ClockWeatherSection() {
    SectionTitle(R.string.desktop_clock_title)
    Group { note ->
        // 小时钟下问候语被自动关掉（chooseLargeClock 联动），这行也禁掉，
        // 不然小时钟下手动再开就自相矛盾了；切回大钟自动恢复并解锁。
        Choices(
            R.string.wx_greeting, null, note,
            listOf(true to R.string.wx_on, false to R.string.wx_off),
            AerialSettings.showGreeting, AerialSettings::chooseShowGreeting,
            enabled = AerialSettings.largeClock,
            subLabel = stringResource(R.string.wx_greeting_hint),
        )
        Choices(
            R.string.st_clock_size, null, note,
            listOf(false to R.string.st_clock_small, true to R.string.st_clock_large),
            AerialSettings.largeClock, AerialSettings::chooseLargeClock,
            subLabel = stringResource(R.string.st_clock_size_hint),
        )
        val largeClock = AerialSettings.largeClock
        SettingRow(R.string.st_clock_place, null, note) {
            // 跟其它行同一套：宽度跟字走、间距固定 6dp、整排贴右（统一走 ChipRow）。
            ChipRow {
                listOf(
                    ClockPlace.Left to R.string.clock_left,
                    ClockPlace.Center to R.string.clock_center,
                    ClockPlace.Right to R.string.clock_right,
                ).forEach { (place, label) ->
                    // 小时钟只有左/右两档（没有中间），也要能选：一并写 clockRight。
                    if (largeClock || place != ClockPlace.Center) {
                        Chip(stringResource(label), on = if (largeClock) AerialSettings.clockPlace == place
                             else (place == ClockPlace.Right) == AerialSettings.clockRight) {
                            // chooseClockPlace 内部已同步 clockRight（派生值）。
                            AerialSettings.chooseClockPlace(place)
                        }
                    }
                }
            }
        }
        Choices(
            R.string.wp_weather_show, null, note,
            listOf(true to R.string.st_on, false to R.string.st_off),
            AerialSettings.showWeather, AerialSettings::chooseShowWeather,
        )
        // 「显示天气」关掉之后，天气样式这一行没有意义，直接不显示。
        if (AerialSettings.showWeather) Choices(
            R.string.wx_style, null, note,
            listOf(
                WeatherStyle.Brief to R.string.wx_style_brief,
                WeatherStyle.Hours to R.string.wx_style_hours,
                WeatherStyle.Big to R.string.wx_style_big,
            ),
            AerialSettings.weatherStyle, AerialSettings::chooseWeatherStyle,
            enabled = largeClock,
            subLabel = stringResource(R.string.wx_style_hint),
        )
        var cityPicker by remember { mutableStateOf(false) }
        SettingRow(R.string.wp_weather_city, null, note,
            labelText = stringResource(R.string.wp_weather) + stringResource(R.string.wp_weather_city),
            subLabel = stringResource(R.string.wp_weather_city_hint)) {
            WeatherValue(onPick = { cityPicker = true })
        }
        Choices(
            R.string.st_device_capacity, null, note,
            listOf(true to R.string.st_on, false to R.string.st_off),
            AerialSettings.showDeviceCapacity, AerialSettings::chooseShowDeviceCapacity,
            subLabel = stringResource(R.string.st_device_capacity_hint),
        )
        if (cityPicker) WeatherCityPicker(onDismiss = { cityPicker = false })
    }
}
