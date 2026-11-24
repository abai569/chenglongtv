package app.orchard.tv.ui.components

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Rect
import kotlin.math.abs

/** Opt-in navigation for one Control Center page; other screens keep their own navigation. */
internal val LocalControlFocusCycle = staticCompositionLocalOf<ControlFocusCycle?> { null }

internal class ControlFocusCycle {
    private data class Target(val requester: FocusRequester, val bounds: Rect)
    private val targets = mutableMapOf<Any, Target>()

    fun update(key: Any, requester: FocusRequester, bounds: Rect) {
        if (bounds.width > 0f && bounds.height > 0f) targets[key] = Target(requester, bounds)
        else targets.remove(key)
    }

    fun remove(key: Any) { targets.remove(key) }

    fun move(key: Any, forward: Boolean): Boolean {
        val origin = targets[key] ?: return false
        val ordered = targets.entries.sortedWith(compareBy({ it.value.bounds.top }, { it.value.bounds.left }))
        // Chips and side-by-side actions wrap within their row. A single-column list cycles its rows.
        val row = ordered.filter {
            abs(it.value.bounds.center.y - origin.bounds.center.y) <
                minOf(it.value.bounds.height, origin.bounds.height) / 2f
        }.sortedBy { it.value.bounds.left }
        val ring = if (row.size > 1) row else ordered
        val index = ring.indexOfFirst { it.key === key }
        if (index < 0) return false
        for (step in 1..ring.size) {
            val offset = if (forward) step else -step
            val candidate = ring[((index + offset) % ring.size + ring.size) % ring.size].value
            if (runCatching { candidate.requester.requestFocus() }.getOrDefault(false)) return true
        }
        return false
    }
}
