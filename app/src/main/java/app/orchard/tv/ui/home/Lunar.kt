package app.orchard.tv.ui.home

import android.os.Build
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * 农历 for the date under the clock: "农历九月廿三", next to the date and weekday.
 *
 * From the ICU Chinese calendar Android has had since 8.0: it carries the leap months and the
 * 29/30-day months itself, so nothing has to be kept right by hand. Older TVs (minSdk is 21) show
 * the date alone rather than a table of their own.
 */
object Lunar {
    private val MONTHS = arrayOf(
        "正月", "二月", "三月", "四月", "五月", "六月",
        "七月", "八月", "九月", "十月", "冬月", "腊月",
    )

    private val DAYS = arrayOf(
        "初一", "初二", "初三", "初四", "初五", "初六", "初七", "初八", "初九", "初十",
        "十一", "十二", "十三", "十四", "十五", "十六", "十七", "十八", "十九", "二十",
        "廿一", "廿二", "廿三", "廿四", "廿五", "廿六", "廿七", "廿八", "廿九", "三十",
    )

    /** "农历九月廿三", or null where the platform has no Chinese calendar (below Android 8). */
    fun text(now: LocalDateTime): String? {
        if (Build.VERSION.SDK_INT < 24) return null
        return runCatching {
            val calendar = android.icu.util.ChineseCalendar()
            calendar.timeInMillis = now.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            val leap = calendar.get(android.icu.util.ChineseCalendar.IS_LEAP_MONTH) == 1
            val month = calendar.get(android.icu.util.Calendar.MONTH)
            val day = calendar.get(android.icu.util.Calendar.DAY_OF_MONTH)
            val monthName = MONTHS.getOrNull(month) ?: return null
            val dayName = DAYS.getOrNull(day - 1) ?: return null
            "农历" + (if (leap) "闰" else "") + monthName + dayName
        }.getOrNull()
    }
}
