package de.aletschnavi.app.data

import de.aletschnavi.app.platform.nowMillis
import de.aletschnavi.app.platform.zurich

/** The status report and when it was fetched (milliseconds). */
data class Snapshot(val status: Status, val fetchedAt: Long)

/** A lift from the status page: its code ("A1", "X"), name, state and hours ("9:00–16:30", null when the page gives none). */
data class Lift(val id: String, val name: String, val open: Boolean, val hours: String?) {
    /** Opening and closing minute of the day, or null without hours. */
    val span: IntRange?
        get() = hours?.split("–")?.takeIf { it.size == 2 }?.let { minuteOf(it[0])..minuteOf(it[1]) }

    /** Without hours on the page: a cable car from the valley, running to a timetable. */
    val timetable: Boolean get() = span == null

    /**
     * Open at minute [at] of weekday [day] (1 Monday … 7 Sunday): open on the page, and within its hours. The cable cars
     * from the valley have no hours on the page: they run from their first departure to their last by the timetable.
     */
    fun openAt(at: Int, day: Int): Boolean = open && when (val sp = span) {
        null -> de.aletschnavi.app.nav.Network.valleyHours(id, day)?.let { at in it } ?: (at >= TIMETABLE.first && at < TIMETABLE.last)
        else -> at >= sp.first && at < sp.last
    }

    val closes: String? get() = hours?.substringAfter("–")

    companion object {
        /** When a cable car from the valley without a timetable is taken to run: 6:00 to 23:00. */
        val TIMETABLE = 360..1380
    }
}

/** A slope (or a sledging run) with its number ("47a", or "" without), name, length, level and state. */
data class Slope(val id: String, val name: String, val km: Double?, val level: String?, val open: Boolean)

/** A winter walk with its name and state. */
data class Walk(val name: String, val open: Boolean)

/** The time of the report: day, month and "21:28". */
data class Stamp(val day: Int, val month: Int, val time: String)

/** All the status page says. [run] is "open", "soon" or "closed" for the sledging run Fiescheralp – Lax. */
data class Status(
    val run: String,
    val km: Double,
    val stamp: Stamp?,
    val lifts: List<Lift>,
    val slopes: List<Slope>,
    val walks: List<Walk>,
    val sleds: List<Slope>,
)

fun minuteOf(hhmm: String): Int {
    val parts = hhmm.trim().split(":")
    return (parts.getOrNull(0)?.toIntOrNull() ?: 0) * 60 + (parts.getOrNull(1)?.toIntOrNull() ?: 0)
}

/** "9:05" for a minute of the day. */
fun hhmm(m: Int): String {
    val d = ((m % 1440) + 1440) % 1440
    return "${d / 60}:${(d % 60).toString().padStart(2, '0')}"
}

/** When the report was loaded: "Stand 9:58", or with the date when that was not today ("Stand 17.12. 16:05"). */
fun standOf(fetchedAt: Long, now: Long = nowMillis()): String {
    val at = zurich(fetchedAt)
    val time = "${at.hour}:${at.minute.toString().padStart(2, '0')}"
    return if (at.day == zurich(now).day) "Stand $time" else "Stand ${at.day.day}.${at.day.month}. $time"
}
