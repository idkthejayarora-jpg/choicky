package com.choicky.core

/** Minimal mirror of android.app.usage.UsageEvents.Event so the maths is testable on the JVM. [cls] is the activity's class name. */
data class UEvent(val pkg: String, val type: Int, val time: Long, val cls: String = "")

/**
 * Turns raw usage events into foreground time per app. Pairing RESUMED and
 * PAUSED events ourselves is more accurate than UsageStatsManager's daily
 * buckets, which straddle day boundaries and over-report.
 */
object UsageMath {
    const val ACTIVITY_RESUMED = 1
    const val ACTIVITY_PAUSED = 2
    const val SCREEN_NON_INTERACTIVE = 16
    const val ACTIVITY_STOPPED = 23
    const val DEVICE_SHUTDOWN = 26

    val RELEVANT = setOf(ACTIVITY_RESUMED, ACTIVITY_PAUSED, ACTIVITY_STOPPED, SCREEN_NON_INTERACTIVE, DEVICE_SHUTDOWN)

    /**
     * Milliseconds each package spent in the foreground, clipped to [windowStart, windowEnd).
     *
     * A package is in the foreground while any of its activities is resumed.
     * Activities are tracked by class because Android reports a screen change
     * inside one app as "A paused, B resumed, A stopped": pairing by package
     * alone would let A's late stop end the session while B is still on screen.
     * One app is assumed in front at a time, so a resume from another package
     * closes the previous one even if its pause was lost.
     */
    fun foregroundDurations(events: List<UEvent>, windowStart: Long, windowEnd: Long): Map<String, Long> {
        val totals = HashMap<String, Long>()
        var current: String? = null
        var currentStart = 0L
        val resumed = HashSet<String>()

        fun close(at: Long) {
            val pkg = current ?: return
            val start = maxOf(currentStart, windowStart)
            val end = minOf(at, windowEnd)
            if (end > start) totals[pkg] = (totals[pkg] ?: 0L) + (end - start)
            current = null
            resumed.clear()
        }

        for (e in events.sortedBy { it.time }) {
            if (e.time > windowEnd) break
            when (e.type) {
                ACTIVITY_RESUMED -> {
                    if (current != e.pkg) {
                        close(e.time)
                        current = e.pkg
                        currentStart = e.time
                    }
                    resumed.add(e.cls)
                }
                ACTIVITY_PAUSED, ACTIVITY_STOPPED -> if (current == e.pkg && resumed.remove(e.cls) && resumed.isEmpty()) close(e.time)
                SCREEN_NON_INTERACTIVE, DEVICE_SHUTDOWN -> close(e.time)
            }
        }
        close(windowEnd)
        return totals
    }
}
