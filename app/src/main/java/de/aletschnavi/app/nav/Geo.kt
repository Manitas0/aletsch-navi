package de.aletschnavi.app.nav

import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** A piste of OpenStreetMap: its numbers on the piste map and its line, drawn downhill. */
data class PisteLine(val refs: List<String>, val points: List<LatLon>)

/** A lift of OpenStreetMap by its code on the status page, from its valley station to its top. */
data class LiftLine(val code: String, val name: String, val from: LatLon, val to: LatLon)

/** Where the phone is, as the planner needs it. */
sealed interface Where {
    /** Near a place of the network, [meters] away. */
    data class AtPlace(val place: Place, val meters: Int) : Where

    /** On a numbered piste that leads to [edge].b, about [minutesLeft] minutes before its end. */
    data class OnPiste(val ref: String, val edge: Edge, val minutesLeft: Int, val meters: Int) : Where

    /** Far from the ski area: [km] to the nearest place. */
    data class Far(val place: Place, val km: Double) : Where
}

object Geo {
    private const val R = 6_371_000.0

    fun distance(a: LatLon, b: LatLon): Double {
        val p1 = Math.toRadians(a.lat)
        val p2 = Math.toRadians(b.lat)
        val dp = p2 - p1
        val dl = Math.toRadians(b.lon - a.lon)
        val h = sin(dp / 2) * sin(dp / 2) + cos(p1) * cos(p2) * sin(dl / 2) * sin(dl / 2)
        return 2 * R * asin(sqrt(h.coerceIn(0.0, 1.0)))
    }

    /** Direction from [a] to [b] in degrees, 0 = north, 90 = east. */
    fun bearing(a: LatLon, b: LatLon): Double {
        val p1 = Math.toRadians(a.lat)
        val p2 = Math.toRadians(b.lat)
        val dl = Math.toRadians(b.lon - a.lon)
        val y = sin(dl) * cos(p2)
        val x = cos(p1) * sin(p2) - sin(p1) * cos(p2) * cos(dl)
        return (Math.toDegrees(atan2(y, x)) + 360) % 360
    }

    private val WORDS = listOf("Norden", "Nordosten", "Osten", "Südosten", "Süden", "Südwesten", "Westen", "Nordwesten")
    fun compass(deg: Double): String = WORDS[((deg + 22.5) / 45).toInt() % 8]

    /** "350 m" or "1,2 km". */
    fun meters(m: Double): String = if (m < 950) "${(m / 10).roundToInt() * 10} m" else String.format(java.util.Locale.GERMANY, "%.1f km", m / 1000)

    fun nearestPlace(p: LatLon): Pair<Place, Double> =
        Network.PLACES.map { pl -> pl to pl.points.minOf { distance(p, it) } }.minBy { it.second }

    /** Distance from [p] to the segment a–b in meters, and how far along it the nearest point lies (0..1). Flat earth around [p]. */
    fun toSegment(p: LatLon, a: LatLon, b: LatLon): Pair<Double, Double> {
        val kx = 111_320.0 * cos(Math.toRadians(p.lat))
        val ky = 110_540.0
        val ax = (a.lon - p.lon) * kx; val ay = (a.lat - p.lat) * ky
        val bx = (b.lon - p.lon) * kx; val by = (b.lat - p.lat) * ky
        val dx = bx - ax; val dy = by - ay
        val len2 = dx * dx + dy * dy
        val t = if (len2 == 0.0) 0.0 else (-(ax * dx + ay * dy) / len2).coerceIn(0.0, 1.0)
        val x = ax + t * dx; val y = ay + t * dy
        return sqrt(x * x + y * y) to t
    }

    private fun lineLength(pts: List<LatLon>) = pts.zipWithNext { a, b -> distance(a, b) }.sum()

    /** The run edges a piste number belongs to: the number itself, or its parts ("3" stands for 3a and 3b). */
    fun edgesOf(ref: String): List<Edge> {
        val runs = Network.EDGES.filter { it.kind == Kind.RUN }
        val exact = runs.filter { e -> e.groups.any { ref in it } }
        return exact.ifEmpty { runs.filter { e -> e.groups.any { g -> g.any { it.length == ref.length + 1 && it.startsWith(ref) && it.last().isLetter() } } } }
    }

    /**
     * Where the phone is: on a numbered piste (within 40 m, more than 150 m from a place), near a place, or far away.
     * On a piste, the route goes on from the end of that run.
     */
    fun locate(p: LatLon, pistes: List<PisteLine>): Where {
        val (place, d) = nearestPlace(p)
        if (d > 3000) return Where.Far(place, d / 1000)
        if (d <= 150) return Where.AtPlace(place, d.roundToInt())
        var best: Triple<PisteLine, Double, Double>? = null   // line, distance, metres along it
        for (line in pistes) {
            var along = 0.0
            for ((a, b) in line.points.zipWithNext()) {
                val (dist, t) = toSegment(p, a, b)
                val seg = distance(a, b)
                if (dist < 40 && (best == null || dist < best.second)) best = Triple(line, dist, along + t * seg)
                along += seg
            }
        }
        best?.let { (line, dist, along) ->
            val fraction = (along / lineLength(line.points)).coerceIn(0.0, 1.0)
            for (ref in line.refs) {
                val edge = edgesOf(ref).minByOrNull { e ->
                    val end = Network.BY_KEY.getValue(e.b).points.minOf { distance(it, line.points.last()) }
                    val start = Network.BY_KEY.getValue(e.a).points.minOf { distance(it, line.points.first()) }
                    end + start / 2
                } ?: continue
                return Where.OnPiste(ref, edge, ((1 - fraction) * edge.min).roundToInt().coerceAtLeast(1), dist.roundToInt())
            }
        }
        return Where.AtPlace(place, d.roundToInt())
    }
}
