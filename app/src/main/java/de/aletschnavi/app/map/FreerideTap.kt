package de.aletschnavi.app.map

import kotlin.math.roundToInt

/**
 * What a tap on the map sets in freeride: one rule, said in the panel. The plate that is marked there, the start or the
 * goal, is what the next tap sets; nothing else decides it.
 *
 * - The start: a lift starts at its top station, a station at the station, anything else at the point tapped.
 * - The goal: a station, a run (any point of it), a lift at its valley station, anything else the point tapped.
 */
sealed interface FreerideTap {
    data class Start(val x: Float, val y: Float, val name: String) : FreerideTap

    /** [goal] as the map keeps it: "S:" and a station, "P:" and a run, "X:" and a point "x;y" in metres. */
    data class Goal(val goal: String, val name: String) : FreerideTap

    companion object {
        /** A point as a goal. */
        fun point(x: Float, y: Float) = "X:$x;$y"

        /** The point of a goal "X:x;y", or null for a station or a run. */
        fun pointOf(goal: String): Pair<Float, Float>? =
            goal.takeIf { it.startsWith("X:") }?.drop(2)?.split(";")?.takeIf { it.size == 2 }?.let { (a, b) ->
                val x = a.toFloatOrNull() ?: return null
                val y = b.toFloatOrNull() ?: return null
                x to y
            }
    }
}

/** The tap at ([x], [y]) on [hit] (or on the ground), for the [goal] or for the start. */
fun freerideTap(hit: Pick?, goal: Boolean, x: Float, y: Float, t: Terrain?): FreerideTap {
    fun height(px: Float, py: Float) = t?.index(px, py)?.takeIf { it >= 0 }?.let { t.z(it).roundToInt() }
    fun pointName(px: Float, py: Float, piste: String?) = height(px, py).let { h ->
        when {
            piste != null && h != null -> "Piste $piste auf $h m"
            piste != null -> "Auf Piste $piste"
            h != null -> "Punkt auf $h m"
            else -> "Gewählter Punkt"
        }
    }
    val piste = (hit as? Pick.OfPiste)?.piste?.ref?.takeIf { it.isNotEmpty() }
    if (!goal) return when (hit) {
        is Pick.OfLift -> {
            val l = hit.lift
            // The higher end is the top station; without the ground, the line runs from the valley up.
            val bTop = t == null || t.index(l.bx, l.by).let { b -> b < 0 || t.index(l.ax, l.ay).let { a -> a < 0 || t.z(b) >= t.z(a) } }
            if (bTop) FreerideTap.Start(l.bx, l.by, "Bergstation Lift ${l.code}") else FreerideTap.Start(l.ax, l.ay, "Bergstation Lift ${l.code}")
        }
        is Pick.OfPlace -> hit.place.points.first().let { q -> FreerideTap.Start(Proj.x(q), Proj.y(q), hit.place.name) }
        else -> FreerideTap.Start(x, y, pointName(x, y, piste))
    }
    return when (hit) {
        is Pick.OfPlace -> FreerideTap.Goal("S:" + hit.place.key, hit.place.name)
        is Pick.OfPiste -> if (piste != null) FreerideTap.Goal("P:$piste", "Piste $piste") else FreerideTap.Goal(FreerideTap.point(x, y), pointName(x, y, null))
        is Pick.OfLift -> {
            val l = hit.lift
            // The lower end is the valley station: down there to ride up again.
            val aLow = t == null || t.index(l.ax, l.ay).let { a -> a < 0 || t.index(l.bx, l.by).let { b -> b < 0 || t.z(a) <= t.z(b) } }
            val (px, py) = if (aLow) l.ax to l.ay else l.bx to l.by
            FreerideTap.Goal(FreerideTap.point(px, py), "Talstation Lift ${l.code}")
        }
        else -> FreerideTap.Goal(FreerideTap.point(x, y), pointName(x, y, null))
    }
}
