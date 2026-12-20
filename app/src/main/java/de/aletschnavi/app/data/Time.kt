package de.aletschnavi.app.data

import de.aletschnavi.app.platform.nowMillis
import de.aletschnavi.app.platform.zurich

/** A day of the calendar, as it is in Switzerland. */
data class Day(val year: Int, val month: Int, val day: Int) {
    /** The day of the week, 1 Monday … 7 Sunday. */
    val dow: Int
        get() {
            val y = if (month < 3) year - 1 else year
            val d = (y + y / 4 - y / 100 + y / 400 + SHIFT[month - 1] + day) % 7   // 0 Sunday … 6 Saturday
            return if (d == 0) 7 else d
        }

    /** As 2026-12-18. */
    override fun toString() = "$year-${two(month)}-${two(day)}"

    private companion object {
        /** Sakamoto's offsets of the months, for the day of the week. */
        val SHIFT = intArrayOf(0, 3, 2, 5, 0, 3, 5, 1, 4, 6, 2, 4)
        fun two(n: Int) = if (n < 10) "0$n" else "$n"
    }
}

/** A moment in Swiss time: its [day], hour and minute. */
data class ZTime(val day: Day, val hour: Int, val minute: Int) {
    val minuteOfDay: Int get() = hour * 60 + minute
}

/** Today in Switzerland. */
fun today(): Day = zurich(nowMillis()).day

/** The minute of the day in Switzerland, 0–1439. */
fun minutesNow(): Int = zurich(nowMillis()).minuteOfDay
