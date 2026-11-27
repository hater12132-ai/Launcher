package io.kitsuri.pelauncher.hud

import android.os.SystemClock

/** Counts screen taps in a sliding one-second window. Main-thread only. */
class ClickTracker {
    private val times = ArrayDeque<Long>()

    fun record() {
        times.addLast(SystemClock.uptimeMillis())
    }

    fun cps(): Int {
        val cutoff = SystemClock.uptimeMillis() - 1000
        while (times.isNotEmpty() && times.first() < cutoff) times.removeFirst()
        return times.size
    }
}
