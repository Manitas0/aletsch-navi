package de.aletschnavi.app.map

import de.aletschnavi.app.data.Food
import de.aletschnavi.app.data.Lift
import de.aletschnavi.app.data.SkiData
import de.aletschnavi.app.data.Slope
import de.aletschnavi.app.data.Status
import de.aletschnavi.app.nav.Geo
import de.aletschnavi.app.nav.Kind
import de.aletschnavi.app.nav.LatLon
import de.aletschnavi.app.nav.Network
import de.aletschnavi.app.nav.Place
import de.aletschnavi.app.nav.Plan
import de.aletschnavi.app.nav.Step
import kotlin.math.hypot

/**
 * A run on the map: the line of OpenStreetMap and what the report says of it; [known] is false without a report.
 * [ref] is empty on a link between pistes, which takes its state from the pistes it joins.
 */
class MapPiste(val ref: String, val xy: FloatArray, val slopes: List<Slope>, val level: String?, val open: Boolean, val known: Boolean) {
    val name: String? get() = slopes.firstOrNull { it.id == ref }?.name ?: slopes.firstOrNull()?.name
}

/**
 * A lift on the map along its line [xy], from the valley station ([ax], [ay]) to the top ([bx], [by]), with the indices of
 * its [stations] in the line (a middle station in between); [open] now, by the report.
 */
class MapLift(val code: String, val name: String, val xy: FloatArray, val lift: Lift?, val open: Boolean, val stations: IntArray = intArrayOf(0, xy.size / 2 - 1)) {
    val ax: Float get() = xy[0]
    val ay: Float get() = xy[1]
    val bx: Float get() = xy[xy.size - 2]
    val by: Float get() = xy[xy.size - 1]

    /** The longest stretch between two stations, where its code goes: on the line, not on a middle station. */
    fun longestSection(): FloatArray = stations.toList().zipWithNext().map { (i, j) -> xy.copyOfRange(2 * i, 2 * j + 2) }
        .maxByOrNull { sec -> (0 until sec.size / 2 - 1).sumOf { k -> Math.hypot((sec[2 * k + 2] - sec[2 * k]).toDouble(), (sec[2 * k + 3] - sec[2 * k + 1]).toDouble()) } }
        ?: xy
}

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

/** The points of a line in the metres of the map. */
fun xyOf(points: List<LatLon>): FloatArray = FloatArray(points.size * 2).also { a -> points.forEachIndexed { i, q -> a[2 * i] = Proj.x(q); a[2 * i + 1] = Proj.y(q) } }

/** The live layer: runs and lifts with the state of the report, the route, and what lies under a finger. */
object Live {
    /** The slopes of the report for a run of OpenStreetMap: the same number, else its parts ("12" for 12a and 12b). */
    fun slopesFor(ref: String, slopes: List<Slope>): List<Slope> {
        slopes.filter { it.id == ref }.takeIf { it.isNotEmpty() }?.let { return it }
        val base = ref.takeWhile { it.isDigit() }
        if (base.isEmpty()) return emptyList()
        return slopes.filter { it.id.takeWhile { c -> c.isDigit() } == base }
    }

    /** The level of a piece with no number, by its difficulty in OpenStreetMap. */
    private fun levelOf(difficulty: String): String? = when (difficulty) {
        "novice", "easy" -> "blau"
        "intermediate" -> "rot"
        "advanced", "expert" -> "schwarz"
        "freeride" -> "Skiroute"
        else -> null
    }

    /**
     * All pistes with the state of the report. A link between pistes is open where a piste it joins is open (through
     * other links too), so that the open way down reads as one line.
     */
    fun pistes(ski: SkiData, status: Status?): List<MapPiste> {
        val base = ski.pistes.map { p ->
            val found = if (status == null) emptyList() else p.refs.flatMap { slopesFor(it, status.slopes) }.distinct()
            val level = found.groupingBy { it.level }.eachCount().maxByOrNull { it.value }?.key ?: levelOf(p.difficulty)
            Triple(p, found, level)
        }
        val open = BooleanArray(base.size) { i -> status == null || base[i].second.any { it.open } }
        if (status != null) {
            val links = base.indices.filter { base[it].first.refs.isEmpty() }
            repeat(3) { for (i in links) if (!open[i]) open[i] = ski.joins[i].any { open[it] } }
        }
        // A link of no difficulty takes the level of the pistes it joins.
        val levels = base.map { it.third }.toMutableList()
        repeat(2) { for (i in levels.indices) if (levels[i] == null) levels[i] = ski.joins[i].toList().mapNotNull { levels[it] }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key }
        return base.mapIndexed { i, (p, found, _) ->
            MapPiste(p.refs.firstOrNull() ?: "", xyOf(p.points), found, levels[i], open[i], status != null && found.isNotEmpty())
        }
    }

    /** The lifts at minute [now] of weekday [day] (1 Monday … 7 Sunday): open by the report, in their hours or by their timetable. */
    fun lifts(ski: SkiData, status: Status?, now: Int, day: Int): List<MapLift> = ski.lifts.values.map { l ->
        val lift = status?.lifts?.firstOrNull { it.id == l.code }
        val middle = l.points.indices.filter { i ->
            i > 0 && i < l.points.lastIndex && Network.PLACES.any { p -> !p.hub && p.points.any { Geo.distance(it, l.points[i]) < 25 } }
        }
        MapLift(l.code, lift?.name ?: l.name, xyOf(l.points), lift, status == null || lift?.openAt(now, day) == true,
            (listOf(0) + middle.take(1) + listOf(l.points.lastIndex)).toIntArray())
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

    /** The line of step [s]: a run along its open pistes, a lift through its stations, a walk along the winter walk, the train along the railway. */
    fun line(s: Step, ski: SkiData): FloatArray {
        val open = s.slopes.map { g -> g.map { it.id } }
        ski.line(s.edge, open, s.lift?.id ?: s.edge.groups.first().firstOrNull { it in ski.lifts }.takeIf { s.edge.kind == Kind.LIFT })?.let { return xyOf(it) }
        val (a, b) = ends(s.edge.a, s.edge.b)
        return floatArrayOf(a.first, a.second, b.first, b.second)
    }

    /** The route as lines on the map, exact along pistes, lifts, winter walks and the railway; the winter walks dashed. */
    fun route(plan: Plan.Route, ski: SkiData): List<RouteLine> = plan.steps.map { RouteLine(line(it, ski), dashed = it.edge.kind == Kind.WALK) }

    /** The stops of the route on the map, by their place: where each step begins, and the goal. */
    fun stops(plan: Plan.Route, ski: SkiData): List<Pair<String, Pair<Float, Float>>> = plan.steps.map { s ->
        val xy = line(s, ski)
        s.edge.a to (xy[0] to xy[1])
    } + listOfNotNull(plan.steps.lastOrNull()?.let { s -> val xy = line(s, ski); s.edge.b to (xy[xy.size - 2] to xy[xy.size - 1]) })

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
        Network.PLACES.filter { !it.hub }.map { p -> p to p.points.minOf { q -> hypot(x - Proj.x(q), y - Proj.y(q)) } }.filter { it.second <= tol }
            .minByOrNull { it.second }?.let { return Pick.OfPlace(it.first) }
        val lift = lifts.map { it to toLine(x, y, it.xy) }.minByOrNull { it.second }
        val piste = pistes.map { it to toLine(x, y, it.xy) }.minByOrNull { it.second }
        return when {
            lift != null && lift.second <= tol && (piste == null || lift.second <= piste.second) -> Pick.OfLift(lift.first)
            piste != null && piste.second <= tol -> Pick.OfPiste(piste.first)
            lift != null && lift.second <= tol -> Pick.OfLift(lift.first)
            else -> null
        }
    }
}
