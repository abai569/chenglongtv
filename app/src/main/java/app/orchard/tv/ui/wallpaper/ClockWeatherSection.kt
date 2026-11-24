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
        Choices(
            R.string.wx_greeting, stringResource(R.string.wx_greeting_hint), note,
            listOf(true to R.string.wx_on, false to R.string.wx_off),
            AerialSettings.showGreeting, AerialSettings::chooseShowGreeting,
        )
        Choices(
            R.string.st_clock_size, stringResource(R.string.st_clock_size_hint), note,
            listOf(false to R.string.st_clock_small, true to R.string.st_clock_large),
            AerialSettings.largeClock, AerialSettings::chooseLargeClock,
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
                    Chip(stringResource(label), on = AerialSettings.clockPlace == place, enabled = largeClock) {
                        AerialSettings.chooseClockPlace(place)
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
            R.string.wx_style, stringResource(R.string.wx_style_hint), note,
            listOf(
                WeatherStyle.Brief to R.string.wx_style_brief,
                WeatherStyle.Hours to R.string.wx_style_hours,
                WeatherStyle.Big to R.string.wx_style_big,
            ),
            AerialSettings.weatherStyle, AerialSettings::chooseWeatherStyle,
            enabled = largeClock,
        )
        var cityPicker by remember { mutableStateOf(false) }
        SettingRow(R.string.wp_weather_city, stringResource(R.string.wp_weather_city_hint), note,
            labelText = stringResource(R.string.wp_weather) + stringResource(R.string.wp_weather_city)) {
            WeatherValue(onPick = { cityPicker = true })
        }
        Choices(
            R.string.st_device_capacity, stringResource(R.string.st_device_capacity_hint), note,
            listOf(true to R.string.st_on, false to R.string.st_off),
            AerialSettings.showDeviceCapacity, AerialSettings::chooseShowDeviceCapacity,
        )
        if (cityPicker) WeatherCityPicker(onDismiss = { cityPicker = false })
    }
}
