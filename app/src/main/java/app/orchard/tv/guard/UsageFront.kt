package app.orchard.tv.guard

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager

/**
 * What usage stats say is in front: the activity that last moved to the front, and whether it has
 * moved to the back since with nothing brought up after it. LeTV X4-50 (eUI, Android 6.0) shows no
 * launcher at all when the last app is backed out of: the screen stays black with no window, and
 * usage stats end with that app's MOVE_TO_BACKGROUND. Taking its MOVE_TO_FOREGROUND alone, the
 * guard thought the app was still open and left the black screen (issue #1023).
 */
internal object UsageFront {
    const val MOVE_TO_FOREGROUND = 1 // UsageEvents.Event.MOVE_TO_FOREGROUND / ACTIVITY_RESUMED
    const val MOVE_TO_BACKGROUND = 2 // UsageEvents.Event.MOVE_TO_BACKGROUND / ACTIVITY_PAUSED

    /**
     * Wall-clock margin above "now" when events are filtered: one stamped during the query itself
     * is kept, an event carrying a stale future timestamp is dropped.
     */
    const val FUTURE_SLACK_MS = 5_000L

    /**
     * Reads usage events from [begin] on, without capping the query at [now].
     *
     * AOSP's UserUsageStatsService.queryStats only includes the in-memory daily bucket when
     * `endTime > currentStats.beginTime`. A TV whose usage database holds a future-dated active
     * bucket (Xiaomi MiTV-MFTR0, Android 14, bucket dated 2027-12-15 while the clock read
     * 2026-11-22) keeps recording new events into it with real timestamps, yet
     * `queryEvents(begin, now)` skips that bucket and comes back empty. Asking for
     * `Long.MAX_VALUE` satisfies AOSP's validRange and includes it; callers then drop events
     * stamped past `now + FUTURE_SLACK_MS`. Falls back to `now` for firmware that refuses a
     * future end time.
     */
    fun queryEvents(usm: UsageStatsManager, begin: Long, now: Long): UsageEvents? =
        queryEvents(begin, now, usm::queryEvents, UsageEvents::hasNextEvent)

    internal inline fun <T> queryEvents(
        begin: Long,
        now: Long,
        query: (Long, Long) -> T?,
        hasNext: (T) -> Boolean,
    ): T? {
        val start = begin.coerceAtLeast(0L)
        val events = query(start, Long.MAX_VALUE)
        if (events != null && hasNext(events)) return events
        return query(start, now)
    }

    data class Front(val pkg: String, val cls: String, val at: Long, val closed: Boolean)

    class Picker(private val maxAt: Long = Long.MAX_VALUE) {
        private var front: Front? = null

        /** Whether an event past [maxAt] was dropped, for the diagnostics. */
        var skippedFuture: Boolean = false
            private set

        fun add(type: Int, pkg: String, cls: String?, at: Long) {
            if (at > maxAt) {
                skippedFuture = true
                return
            }
            if (cls == null) return
            val f = front
            when (type) {
                MOVE_TO_FOREGROUND -> if (f == null || at >= f.at) front = Front(pkg, cls, at, closed = false)
                MOVE_TO_BACKGROUND -> if (f != null && f.pkg == pkg && f.cls == cls && at >= f.at) front = f.copy(closed = true)
            }
        }

        fun result(): Front? = front
    }
}
