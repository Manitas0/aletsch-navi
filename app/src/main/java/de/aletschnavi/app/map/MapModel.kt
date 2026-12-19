package de.aletschnavi.app.map

import de.aletschnavi.app.data.Food
import de.aletschnavi.app.data.Lift
import de.aletschnavi.app.data.OsmData
import de.aletschnavi.app.data.Slope
import de.aletschnavi.app.data.Status
import de.aletschnavi.app.nav.Kind
import de.aletschnavi.app.nav.LatLon
import de.aletschnavi.app.nav.LiftLine
import de.aletschnavi.app.nav.Network
import de.aletschnavi.app.nav.Place
import de.aletschnavi.app.nav.Plan
import de.aletschnavi.app.nav.Step
import kotlin.math.hypot
import kotlin.math.max

/** A run on the map: the line of OpenStreetMap and what the report says of it; [known] is false without a report. */
class MapPiste(val ref: String, val xy: FloatArray, val slopes: List<Slope>, val level: String?, val open: Boolean, val known: Boolean) {
    val name: String? get() = slopes.firstOrNull { it.id == ref }?.name ?: slopes.firstOrNull()?.name
}

/** A lift on the map, from its valley station ([ax], [ay]) to the top ([bx], [by]); [open] now, by the report. */
class MapLift(val code: String, val name: String, val ax: Float, val ay: Float, val bx: Float, val by: Float, val lift: Lift?, val open: Boolean)

/** A piece of the route on the map; the winter walks [dashed]. */
class RouteLine(val xy: FloatArray, val dashed: Boolean = false)

/** What a tap on the map found. */
sealed interface Pick {
    data class OfPlace(val place: Place) : Pick
    data class OfFood(val food: Food) : Pick
    data class OfLift(val lift: MapLift) : Pick
    data class OfPiste(val piste: MapPiste) : Pick
    data object OfMe : Pick
}

/** The live layer: runs and lifts with the state of the report, the route, and what lies under a finger. */
object Live {
    /** The slopes of the report for a run of OpenStreetMap: the same number, else its parts ("12" for 12a and 12b). */
    fun slopesFor(ref: String, slopes: List<Slope>): List<Slope> {
        slopes.filter { it.id == ref }.takeIf { it.isNotEmpty() }?.let { return it }
        val base = ref.takeWhile { it.isDigit() }
        if (base.isEmpty()) return emptyList()
        return slopes.filter { it.id.takeWhile { c -> c.isDigit() } == base }
    }

    fun pistes(osm: OsmData, status: Status?): List<MapPiste> = osm.pistes.map { p ->
        val xy = FloatArray(p.points.size * 2).also { a -> p.points.forEachIndexed { i, q -> a[2 * i] = Proj.x(q); a[2 * i + 1] = Proj.y(q) } }
        val found = if (status == null) emptyList() else p.refs.flatMap { slopesFor(it, status.slopes) }.distinct()
        val level = found.groupingBy { it.level }.eachCount().maxByOrNull { it.value }?.key
        MapPiste(p.refs.first(), xy, found, level, status == null || found.any { it.open }, status != null && found.isNotEmpty())
    }

    /** Lifts this extract of OpenStreetMap lacks, from station to station. */
    val EXTRA: Map<String, LiftLine> = mapOf(
        "A1" to LiftLine("A1", "Mörel – Ried-Mörel", LatLon(46.35675, 8.04586), LatLon(46.36020, 8.03462)),
        "Q" to LiftLine("Q", "Schräglift Alpmatten", LatLon(46.38908, 8.06341), LatLon(46.39006, 8.06286)),
    )

    fun liftLine(osm: OsmData, code: String?): LiftLine? = code?.let { osm.lifts[it] ?: EXTRA[it] }

    fun lifts(osm: OsmData, status: Status?, now: Int): List<MapLift> = (osm.lifts.values + EXTRA.values.filter { it.code !in osm.lifts }).map { l ->
        val lift = status?.lifts?.firstOrNull { it.id == l.code }
        MapLift(l.code, lift?.name ?: l.name, Proj.x(l.from), Proj.y(l.from), Proj.x(l.to), Proj.y(l.to), lift, status == null || lift?.openAt(now) == true)
    }

    /** The point of place [key] nearest to ([x], [y]), in metres. */
    private fun near(key: String, x: Float, y: Float): Pair<Float, Float> =
        Network.BY_KEY.getValue(key).points.map { Proj.x(it) to Proj.y(it) }.minBy { (px, py) -> hypot(px - x, py - y) }

    /** The two points of places [a] and [b] nearest to each other. */
    private fun ends(a: String, b: String): Pair<Pair<Float, Float>, Pair<Float, Float>> {
        val pa = Network.BY_KEY.getValue(a).points.map { Proj.x(it) to Proj.y(it) }
        val pb = Network.BY_KEY.getValue(b).points.map { Proj.x(it) to Proj.y(it) }
        return pa.flatMap { p -> pb.map { q -> p to q } }.minBy { (p, q) -> hypot(p.first - q.first, p.second - q.second) }
    }

    /**
     * The route as lines on the map: lifts from station to station, runs along their lines of OpenStreetMap and the
     * train along the [rail], where these lie between the two places; the winter walks straight and dashed.
     */
    fun route(plan: Plan.Route, osm: OsmData, pistes: List<MapPiste>, rail: List<FloatArray> = emptyList()): List<RouteLine> =
        plan.steps.flatMap { step(it, osm, pistes, rail) }

    private fun step(s: Step, osm: OsmData, pistes: List<MapPiste>, rail: List<FloatArray>): List<RouteLine> {
        val (a, b) = ends(s.edge.a, s.edge.b)
        val straight = listOf(RouteLine(floatArrayOf(a.first, a.second, b.first, b.second), dashed = s.edge.kind == Kind.WALK))
        val span = hypot(a.first - b.first, a.second - b.second)
        // A point belongs to this way if it lies in an ellipse round the two places.
        fun detour(x: Float, y: Float): Float {
            val p = near(s.edge.a, x, y)
            val q = near(s.edge.b, x, y)
            return hypot(x - p.first, y - p.second) + hypot(x - q.first, y - q.second) - hypot(p.first - q.first, p.second - q.second)
        }
        return when (s.edge.kind) {
            Kind.LIFT -> {
                val l = liftLine(osm, s.lift?.id ?: s.edge.groups.flatten().firstOrNull()) ?: return straight
                listOf(RouteLine(floatArrayOf(Proj.x(l.from), Proj.y(l.from), Proj.x(l.to), Proj.y(l.to))))
            }
            Kind.RUN -> {
                val ids = s.slopes.flatten().map { it.id }.ifEmpty { s.edge.groups.flatten() }.toSet()
                val bases = ids.map { it.takeWhile { c -> c.isDigit() } }.toSet()
                val tol = max(250f, 0.6f * span)
                pistes.filter { p -> p.ref in ids || p.ref.takeWhile { it.isDigit() } in bases }
                    .filter { p -> (p.xy.indices step 2).all { i -> detour(p.xy[i], p.xy[i + 1]) <= tol } }
                    .map { RouteLine(it.xy) }
                    .ifEmpty { straight }
            }
            Kind.TRAIN -> {
                // The pieces of the railway between the two stations, along the valley.
                val tol = 150f + 0.08f * span
                rail.flatMap { r ->
                    (0 until r.size / 2 - 1).filter { i -> detour(r[2 * i], r[2 * i + 1]) <= tol && detour(r[2 * i + 2], r[2 * i + 3]) <= tol }
                        .map { i -> RouteLine(floatArrayOf(r[2 * i], r[2 * i + 1], r[2 * i + 2], r[2 * i + 3])) }
                }.ifEmpty { straight }
            }
            Kind.WALK -> straight
        }
    }

    /** The stops of the route on the map, by their place: where each step begins, and the goal. */
    fun stops(plan: Plan.Route): List<Pair<String, Pair<Float, Float>>> =
        plan.steps.map { it.edge.a to ends(it.edge.a, it.edge.b).first } +
            listOfNotNull(plan.steps.lastOrNull()?.let { it.edge.b to ends(it.edge.a, it.edge.b).second })

    private fun toSegment(x: Float, y: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
        val dx = bx - ax
        val dy = by - ay
        val l2 = dx * dx + dy * dy
        val t = if (l2 == 0f) 0f else (((x - ax) * dx + (y - ay) * dy) / l2).coerceIn(0f, 1f)
        return hypot(x - (ax + t * dx), y - (ay + t * dy))
    }

    fun toLine(x: Float, y: Float, xy: FloatArray): Float {
        var best = Float.MAX_VALUE
        var i = 0
        while (i + 3 < xy.size) {
            best = minOf(best, toSegment(x, y, xy[i], xy[i + 1], xy[i + 2], xy[i + 3]))
            i += 2
        }
        return best
    }

    /**
     * What lies within [tol] metres of ([x], [y]): yourself, a place to eat, a station, then the nearest lift or run.
     * [foods] only where they are shown.
     */
    fun pick(x: Float, y: Float, tol: Float, me: Pair<Float, Float>?, foods: List<Food>, lifts: List<MapLift>, pistes: List<MapPiste>): Pick? {
        if (me != null && hypot(x - me.first, y - me.second) <= tol) return Pick.OfMe
        foods.map { it to hypot(x - Proj.x(it.lon), y - Proj.y(it.lat)) }.filter { it.second <= tol }.minByOrNull { it.second }
            ?.let { return Pick.OfFood(it.first) }
        Network.PLACES.map { p -> p to p.points.minOf { q -> hypot(x - Proj.x(q), y - Proj.y(q)) } }.filter { it.second <= tol }
            .minByOrNull { it.second }?.let { return Pick.OfPlace(it.first) }
        val lift = lifts.map { it to toSegment(x, y, it.ax, it.ay, it.bx, it.by) }.minByOrNull { it.second }
        val piste = pistes.map { it to toLine(x, y, it.xy) }.minByOrNull { it.second }
        return when {
            lift != null && lift.second <= tol && (piste == null || lift.second <= piste.second) -> Pick.OfLift(lift.first)
            piste != null && piste.second <= tol -> Pick.OfPiste(piste.first)
            lift != null && lift.second <= tol -> Pick.OfLift(lift.first)
            else -> null
        }
    }
}
