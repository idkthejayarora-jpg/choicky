package com.choicky.core

/** Minimal mirror of android.app.usage.UsageEvents.Event so the maths is testable on the JVM. */
data class UEvent(val pkg: String, val type: Int, val time: Long)

data class UsageSnapshot(
    val perApp: Map<String, Long>,
    val screenMinutes: Int,
    val hollowMinutes: Int,
    val pickups: Int,
)

/**
 * Turns raw usage events into foreground durations. We pair RESUMED/PAUSED
 * events ourselves because UsageStatsManager's daily buckets are known to
 * straddle day boundaries and over-report.
 */
object UsageMath {
    const val ACTIVITY_RESUMED = 1
    const val ACTIVITY_PAUSED = 2
    const val SCREEN_INTERACTIVE = 15
    const val SCREEN_NON_INTERACTIVE = 16
    const val KEYGUARD_HIDDEN = 18
    const val ACTIVITY_STOPPED = 23
    const val DEVICE_SHUTDOWN = 26

    /** Milliseconds each package spent in the foreground, clipped to [windowStart, windowEnd). */
    fun foregroundDurations(events: List<UEvent>, windowStart: Long, windowEnd: Long): Map<String, Long> {
        val totals = HashMap<String, Long>()
        var current: String? = null
        var currentStart = 0L

        fun close(at: Long) {
            val pkg = current ?: return
            val start = maxOf(currentStart, windowStart)
            val end = minOf(at, windowEnd)
            if (end > start) totals[pkg] = (totals[pkg] ?: 0L) + (end - start)
            current = null
        }

        for (e in events.sortedBy { it.time }) {
            if (e.time > windowEnd) break
            when (e.type) {
                ACTIVITY_RESUMED -> if (current != e.pkg) {
                    close(e.time)
                    current = e.pkg
                    currentStart = e.time
                }
                ACTIVITY_PAUSED, ACTIVITY_STOPPED -> if (current == e.pkg) close(e.time)
                SCREEN_NON_INTERACTIVE, DEVICE_SHUTDOWN -> close(e.time)
            }
        }
        close(windowEnd)
        return totals
    }

    /** The package currently in front, or null if the screen went off / app left. */
    fun currentForeground(events: List<UEvent>): String? {
        var current: String? = null
        for (e in events.sortedBy { it.time }) {
            when (e.type) {
                ACTIVITY_RESUMED -> current = e.pkg
                ACTIVITY_PAUSED, ACTIVITY_STOPPED -> if (current == e.pkg) current = null
                SCREEN_NON_INTERACTIVE, DEVICE_SHUTDOWN -> current = null
            }
        }
        return current
    }

    /** Unlocks (keyguard dismissed). Falls back to screen-on events on devices that lack them. */
    fun pickups(events: List<UEvent>, windowStart: Long, windowEnd: Long): Int {
        val inWindow = events.filter { it.time in windowStart until windowEnd }
        val unlocks = inWindow.count { it.type == KEYGUARD_HIDDEN }
        return if (unlocks > 0) unlocks else inWindow.count { it.type == SCREEN_INTERACTIVE }
    }

    fun snapshot(
        events: List<UEvent>,
        windowStart: Long,
        windowEnd: Long,
        hollow: Set<String>,
        excluded: Set<String>,
    ): UsageSnapshot {
        val per = foregroundDurations(events, windowStart, windowEnd).filterKeys { it !in excluded }
        val screen = per.values.sum()
        val hollowMs = per.filterKeys { it in hollow }.values.sum()
        return UsageSnapshot(
            perApp = per,
            screenMinutes = (screen / 60_000L).toInt(),
            hollowMinutes = (hollowMs / 60_000L).toInt(),
            pickups = pickups(events, windowStart, windowEnd),
        )
    }
}

/** Incremental version of [UsageMath.currentForeground] for the 1-second polling loop. */
class ForegroundTracker {
    var current: String? = null
        private set

    fun feed(events: List<UEvent>) {
        for (e in events.sortedBy { it.time }) {
            when (e.type) {
                UsageMath.ACTIVITY_RESUMED -> current = e.pkg
                UsageMath.ACTIVITY_PAUSED, UsageMath.ACTIVITY_STOPPED -> if (current == e.pkg) current = null
                UsageMath.SCREEN_NON_INTERACTIVE, UsageMath.DEVICE_SHUTDOWN -> current = null
            }
        }
    }
}
