package de.aletschnavi.app.nav

import de.aletschnavi.app.data.SkiData
import de.aletschnavi.app.platform.decimal
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** Degrees to radians, as Java's Math.toRadians: the same on every phone. */
fun radians(deg: Double): Double = deg * 0.017453292519943295

/** Radians to degrees, as Java's Math.toDegrees. */
fun degrees(rad: Double): Double = rad * 57.29577951308232

/** A piste of OpenStreetMap: its numbers on the piste map (none on a link between pistes), its [difficulty] there, its line drawn downhill. */
data class PisteLine(val refs: List<String>, val points: List<LatLon>, val difficulty: String = "")

/** A lift by its code on the status page: its line through its stations, from the valley station (a middle station on the way) to the top. */
data class LiftLine(val code: String, val name: String, val points: List<LatLon>) {
    val from: LatLon get() = points.first()
    val to: LatLon get() = points.last()

    /** The part of the line from its station at place [a] to its station at place [b]; null if it has none there. */
    fun between(a: String, b: String): List<LatLon>? {
        fun at(key: String): Int? {
            val place = Network.BY_KEY[key] ?: return null
            val (i, d) = points.indices.map { i -> i to place.points.minOf { Geo.distance(it, points[i]) } }.minBy { it.second }
            return i.takeIf { d < 60 }
        }
        val i = at(a) ?: return null
        val j = at(b) ?: return null
        if (i == j) return null
        return if (i < j) points.subList(i, j + 1) else points.subList(j, i + 1).reversed()
    }
}

/** An official winter walk (SchweizMobil). */
data class WalkLine(val name: String, val points: List<LatLon>)

/** The line of a way of the network for one choice of pistes, [refs] one for each group of a run; none for lifts, walks and the train. */
data class WayLine(val refs: List<String>, val points: List<LatLon>)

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
        val p1 = radians(a.lat)
        val p2 = radians(b.lat)
        val dp = p2 - p1
        val dl = radians(b.lon - a.lon)
        val h = sin(dp / 2) * sin(dp / 2) + cos(p1) * cos(p2) * sin(dl / 2) * sin(dl / 2)
        return 2 * R * asin(sqrt(h.coerceIn(0.0, 1.0)))
    }

    /** Direction from [a] to [b] in degrees, 0 = north, 90 = east. */
    fun bearing(a: LatLon, b: LatLon): Double {
        val p1 = radians(a.lat)
        val p2 = radians(b.lat)
        val dl = radians(b.lon - a.lon)
        val y = sin(dl) * cos(p2)
        val x = cos(p1) * sin(p2) - sin(p1) * cos(p2) * cos(dl)
        return (degrees(atan2(y, x)) + 360) % 360
    }

    private val WORDS = listOf("Norden", "Nordosten", "Osten", "Südosten", "Süden", "Südwesten", "Westen", "Nordwesten")
    fun compass(deg: Double): String = WORDS[((deg + 22.5) / 45).toInt() % 8]

    /** "350 m" or "1,2 km". */
    fun meters(m: Double): String = if (m < 950) "${(m / 10).roundToInt() * 10} m" else decimal(m / 1000, 1) + " km"

    fun nearestPlace(p: LatLon): Pair<Place, Double> =
        Network.PLACES.map { pl -> pl to pl.points.minOf { distance(p, it) } }.minBy { it.second }

    /** Distance from [p] to the segment a–b in meters, and how far along it the nearest point lies (0..1). Flat earth around [p]. */
    fun toSegment(p: LatLon, a: LatLon, b: LatLon): Pair<Double, Double> {
        val phi = radians(p.lat)
        val kx = 111_412.84 * cos(phi) - 93.5 * cos(3 * phi)
        val ky = 111_132.954 - 559.822 * cos(2 * phi)
        val ax = (a.lon - p.lon) * kx; val ay = (a.lat - p.lat) * ky
        val bx = (b.lon - p.lon) * kx; val by = (b.lat - p.lat) * ky
        val dx = bx - ax; val dy = by - ay
        val len2 = dx * dx + dy * dy
        val t = if (len2 == 0.0) 0.0 else (-(ax * dx + ay * dy) / len2).coerceIn(0.0, 1.0)
        val x = ax + t * dx; val y = ay + t * dy
        return sqrt(x * x + y * y) to t
    }

    /**
     * Where the phone is: riding a lift (moving along it), on a run (within 40 m of its line), near a place, or far away.
     * Within 150 m of a station counts as being there, within 40 m of a meeting point of runs. On a lift or a run, the
     * route goes on from where it ends.
     */
    fun locate(p: LatLon, ski: SkiData, motion: Motion? = null): Where {
        val (place, d) = nearestPlace(p)
        if (d > 3000) return Where.Far(place, d / 1000)
        if (d <= if (place.hub) 40 else 150) return Where.AtPlace(place, d.roundToInt())
        var piste: PisteLine? = null
        var pisteDist = Double.MAX_VALUE
        for (line in ski.pistes) for ((a, b) in line.points.zipWithNext()) {
            val dist = toSegment(p, a, b).first
            if (dist < pisteDist) { pisteDist = dist; piste = line }
        }
        onLift(p, ski.lifts.values, motion, pisteDist)?.let { return it }
        if (pisteDist < 40) onRun(p, ski, motion, piste)?.let { return it }
        return Where.AtPlace(place, d.roundToInt())
    }

    /** Where [p] lies on [line]: metres off it, metres along it to there, its whole length, and its direction there. */
    private class OnLine(val off: Double, val along: Double, val length: Double, val bearing: Double)

    private fun onLine(p: LatLon, line: List<LatLon>): OnLine {
        var best = OnLine(Double.MAX_VALUE, 0.0, 0.0, 0.0)
        var walked = 0.0
        for ((a, b) in line.zipWithNext()) {
            val seg = distance(a, b)
            val (off, t) = toSegment(p, a, b)
            if (off < best.off) best = OnLine(off, walked + t * seg, 0.0, bearing(a, b))
            walked += seg
        }
        return OnLine(best.off, best.along, walked, best.bearing)
    }

    /**
     * On a run: the line of a run within 40 m, going your way if you move; of runs that share the place, the one that ends
     * first, since the others go on from there. Its number is that of the piste under you, if it is one of the run's.
     */
    private fun onRun(p: LatLon, ski: SkiData, m: Motion?, piste: PisteLine?): Where.OnPiste? {
        val moving = m != null && m.speed >= 1.5
        val found = Network.EDGES.filter { it.kind == Kind.RUN }.flatMap { e ->
            ski.ways[e.key].orEmpty().map { v -> Triple(e, v, onLine(p, v.points)) }
        }.filter { (_, _, o) -> o.off <= 40 && (!moving || angle(m!!.bearing, o.bearing) <= 70) }
        val best = found.minWithOrNull(compareBy<Triple<Edge, WayLine, OnLine>> { (it.third.off / 10).roundToInt() }.thenBy { it.third.length - it.third.along })
            ?: return null
        val (e, v, o) = best
        val refs = e.groups.flatten()
        val ref = piste?.refs?.firstOrNull { it in refs } ?: piste?.refs?.firstOrNull { r -> refs.any { it.startsWith(r) } }?.let { r -> refs.first { it.startsWith(r) } }
            ?: v.refs.firstOrNull() ?: refs.first()
        val share = if (o.length == 0.0) 0.0 else (o.length - o.along) / o.length
        return Where.OnPiste(ref, e, (share * e.min).roundToInt().coerceAtLeast(1), o.off.roundToInt())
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
            val o = onLine(p, l.points)
            val dist = o.off
            val t = if (o.length == 0.0) 0.0 else o.along / o.length
            if (dist > 35 || t < 0.03 || t > 0.97 || dist >= bestDist) continue
            val turn = angle(m.bearing, o.bearing)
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
}
