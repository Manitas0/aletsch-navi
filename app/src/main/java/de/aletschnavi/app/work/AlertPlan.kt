package de.aletschnavi.app.work

import de.aletschnavi.app.data.hhmm
import de.aletschnavi.app.nav.Kind
import de.aletschnavi.app.nav.Network
import de.aletschnavi.app.nav.Plan

/** Warnings planned today for the route to [goal] (its key; [name] to show), at these minutes of the day. */
data class AlertPlan(val goal: String, val times: List<Int>, val name: String = Network.name(goal))

/** One warning: at minute [at] of today, its notification [id], what it says. */
data class AlertEntry(val at: Int, val id: Int, val title: String, val text: String)

/** What the warnings of a route say and when; each phone sets them in its own way. */
object Warnings {
    /** The number of the first warning; the others follow. */
    const val FIRST_CODE = 100

    /** At most this many warnings for a route. */
    const val MAX = 20

    /** A warning 15 minutes before each lift of [route] closes, while that lies after minute [now]; [name] is the goal. */
    fun entries(route: Plan.Route, now: Int, name: String): List<AlertEntry> {
        val entries = ArrayList<AlertEntry>()
        for (s in route.steps) {
            val close = s.close ?: continue
            val at = close - 15
            if (s.edge.kind != Kind.LIFT || at <= now || entries.any { it.at == at } || entries.size >= MAX) continue
            // A cable car from the valley closes with its last run.
            val title = (if (s.lift?.timetable == true) "Letzte Fahrt Lift ${s.lift.id} um ${hhmm(close)}" else "Lift ${s.lift?.id ?: ""} schliesst um ${hhmm(close)}").replace("  ", " ")
            val text = "${Network.name(s.edge.a)} → ${Network.name(s.edge.b)} auf deinem Weg nach $name: noch 15 Minuten."
            entries += AlertEntry(at, FIRST_CODE + entries.size, title, text)
        }
        return entries
    }
}
