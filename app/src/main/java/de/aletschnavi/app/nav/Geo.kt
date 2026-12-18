package de.aletschnavi.app.nav

import kotlin.math.abs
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

/** How the phone moves: [speed] in metres a second and [bearing] in degrees (0 = north), as the GPS gives them. */
data class Motion(val speed: Double, val bearing: Double)

/** Where the phone is, as the planner needs it. */
sealed interface Where {
    /** Near a place of the network, [meters] away. */
    data class AtPlace(val place: Place, val meters: Int) : Where

    /** On a numbered piste that leads to [edge].b, about [minutesLeft] minutes before its end. */
    data class OnPiste(val ref: String, val edge: Edge, val minutesLeft: Int, val meters: Int) : Where

    /** Riding lift [code] along [edge] (up, or down a cable car), about [minutesLeft] minutes before its end. */
    data class OnLift(val code: String, val edge: Edge, val minutesLeft: Int, val meters: Int) : Where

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

    /** The run edges a piste number belongs to: the number itself, or its parts ("3" stands for 3a and 3b). */
    fun edgesOf(ref: String): List<Edge> {
        val runs = Network.EDGES.filter { it.kind == Kind.RUN }
        val exact = runs.filter { e -> e.groups.any { ref in it } }
        return exact.ifEmpty { runs.filter { e -> e.groups.any { g -> g.any { it.length == ref.length + 1 && it.startsWith(ref) && it.last().isLetter() } } } }
    }

    /**
     * Where the phone is: riding a lift (moving along it), on a numbered piste (within 40 m), near a place, or far away.
     * Within 150 m of a place counts as being there. On a lift or a piste, the route goes on from where it ends.
     */
    fun locate(p: LatLon, pistes: List<PisteLine>, lifts: Collection<LiftLine> = emptyList(), motion: Motion? = null): Where {
        val (place, d) = nearestPlace(p)
        if (d > 3000) return Where.Far(place, d / 1000)
        if (d <= 150) return Where.AtPlace(place, d.roundToInt())
        var piste: PisteLine? = null
        var pisteDist = Double.MAX_VALUE
        for (line in pistes) for ((a, b) in line.points.zipWithNext()) {
            val dist = toSegment(p, a, b).first
            if (dist < pisteDist) { pisteDist = dist; piste = line }
        }
        onLift(p, lifts, motion, pisteDist)?.let { return it }
        if (piste != null && pisteDist < 40) {
            for (ref in piste.refs) {
                val edge = edgesOf(ref).minByOrNull { detour(p, it) } ?: continue
                return Where.OnPiste(ref, edge, remaining(p, edge), pisteDist.roundToInt())
            }
        }
        return Where.AtPlace(place, d.roundToInt())
    }

    /**
     * On a lift: within 35 m of its line, away from its ends, and moving along it at 1.5 m/s or more. Up along any lift;
     * down only along a cable car that goes down too, right under its line (15 m) and with no piste within 25 m,
     * since a skier going down beside a lift moves the same way.
     */
    private fun onLift(p: LatLon, lifts: Collection<LiftLine>, m: Motion?, pisteDist: Double): Where.OnLift? {
        if (m == null || m.speed < 1.5) return null
        var best: Where.OnLift? = null
        var bestDist = Double.MAX_VALUE
        for (l in lifts) {
            val (dist, t) = toSegment(p, l.from, l.to)
            if (dist > 35 || t < 0.03 || t > 0.97 || dist >= bestDist) continue
            val turn = angle(m.bearing, bearing(l.from, l.to))
            val up = turn <= 35
            val down = turn >= 145 && dist <= 15 && pisteDist > 25
            if (!up && !down) continue
            val edge = liftEdge(l, up) ?: continue
            val share = if (up) 1 - t else t
            best = Where.OnLift(l.code, edge, (share * edge.min).roundToInt().coerceAtLeast(1), dist.roundToInt())
            bestDist = dist
        }
        return best
    }

    /** The edge of lift [l] going up (from its valley station) or down; null where the lift does not go that way. */
    fun liftEdge(l: LiftLine, up: Boolean): Edge? {
        val (from, to) = if (up) l.from to l.to else l.to to l.from
        return Network.EDGES
            .filter { e -> e.kind == Kind.LIFT && l.code in e.groups[0] && distance(near(from, e.a), from) < distance(near(from, e.b), from) }
            .minByOrNull { e -> distance(near(from, e.a), from) + distance(near(to, e.b), to) }
    }

    /** Difference of two directions in degrees, 0 to 180. */
    private fun angle(a: Double, b: Double): Double = abs(a - b).mod(360.0).let { if (it > 180) 360 - it else it }

    /** The point of place [key] nearest to [p]. */
    private fun near(p: LatLon, key: String): LatLon = Network.BY_KEY.getValue(key).points.minBy { distance(p, it) }

    /** How far [p] lies off the straight way from the start of [e] to its end, in metres: 0 on the way. */
    private fun detour(p: LatLon, e: Edge): Double {
        val a = near(p, e.a)
        val b = near(p, e.b)
        return distance(p, a) + distance(p, b) - distance(a, b)
    }

    /**
     * Minutes left on run [e] from [p], by the share of the way still ahead (straight lines to its start and its end),
     * so that a run drawn in several pieces counts as one.
     */
    private fun remaining(p: LatLon, e: Edge): Int {
        val ahead = distance(p, near(p, e.b))
        val behind = distance(p, near(p, e.a))
        val share = if (ahead + behind == 0.0) 0.0 else ahead / (ahead + behind)
        return (share * e.min).roundToInt().coerceAtLeast(1)
    }
}
