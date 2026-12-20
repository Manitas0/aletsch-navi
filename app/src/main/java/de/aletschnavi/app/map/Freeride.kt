package de.aletschnavi.app.map

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * The avalanche danger of the day, by the bulletin of the SLF, and the steepest slope a line may touch at it. Stricter
 * than the graphical reduction method (level 2 to 39°, level 3 to 34°), as the line comes from a computer.
 */
enum class Danger(val level: Int, val maxSlope: Int?) {
    LOW(1, 40), MODERATE(2, 35), CONSIDERABLE(3, 30), HIGH(4, null);

    val label: String get() = if (this == HIGH) "4 und 5" else "$level"
}

/** The lines found by [Freeride.plan], or why there is none. */
sealed interface FreerideResult {
    /**
     * One line, smoothed, in metres ([xy]), and the slope at each of its points ([slopes]); its length, how far down it
     * goes, the steepest point and the metres over 30° and 35° off the open runs, the share in forest, the metres on open
     * runs and their numbers (the most first), about how many minutes it takes; the metres on closed runs, the longest
     * stretch on one, and their numbers; and what sets it apart from the other lines.
     */
    class Line(
        val xy: FloatArray, val slopes: IntArray, val length: Float, val drop: Float, val maxSlope: Int,
        val steepX: Float, val steepY: Float, val over30: Float, val over35: Float, val forest: Float, val minutes: Int,
        val onPiste: Float, val pistes: List<String>, val onClosed: Float, val closedStretch: Float, val closedPistes: List<String>,
    ) {
        /**
         * "Kürzeste", "Flachste", "Wenig Piste" or "Wenig Wald"; else the first "Ausgewogen" and the others where they run
         * against it ("Westlicher"); empty for a single line.
         */
        var label: String = ""
            internal set
    }

    /** One to 3 lines, the best first; [note] says that a more direct way would be too steep, if it would be much shorter. */
    class Lines(val all: List<Line>, val note: String?) : FreerideResult

    /**
     * No line, and [why]. Where a line would need steeper ground than the danger allows, the point where it gets steepest
     * ([cruxX], [cruxY]; NaN without one) and how steep the ground is there or within 20 m of it ([cruxSlope]).
     */
    data class None(val why: String, val cruxX: Float = Float.NaN, val cruxY: Float = Float.NaN, val cruxSlope: Int = 0) : FreerideResult
}

/**
 * Lines off the runs, from the terrain alone: downhill all the way, never steeper than the [Danger] allows within 20 m
 * of the line, around cliffs, protected areas, water and houses, slower through forest, and away from the runs where the
 * ground allows; where it does not, along an open run, which the ski patrol secures. It knows nothing of the snow, of
 * avalanches that come from above, of cornices or of what has changed: it is an experiment, not advice.
 */
object Freeride {
    /** Near the start and the goal, houses, villages and runs do not count: lift stations stand among them. */
    private const val FREE_NEAR_ENDS = 60f
    /** The goal is reached within this distance of one of its points. */
    private const val GOAL_RADIUS = 25f
    /**
     * A line may rise this much above its lowest point before: speed carries a rider over a small counter-slope, and the
     * heights of the 10 m grid are rough by a metre or so. No more: a line never climbs.
     */
    private const val RISE = 3f
    /**
     * On an open run a line may rise this much above its lowest point: runs are made to be skied, over the odd counter-slope
     * and on snow built up above the ground of the grid; no more, so that it never follows a run uphill for long.
     */
    private const val RISE_ON_RUN = 12f
    /**
     * A cell counts for the height of a line where the line runs at least this far in it: the height of a cell is that
     * of its middle, and a line that only grazes its corner runs on the ground beside it.
     */
    internal const val HEIGHT_SHARE = 2f
    /** A cell this close to the middle of a groomed run lies on it. */
    private const val PISTE_HALF_WIDTH = 15f
    /** What a metre on a groomed run costs more than one in open ground: a freeride line takes a run only where it must. */
    private const val ON_PISTE = 1.5f
    /**
     * What a metre on a closed run costs more: closed runs are closed to everyone, and after hours the snow groomers pull
     * their winch cables across them. A line crosses one only where it must.
     */
    private const val ON_CLOSED = 20f
    /** The longest stretch a line may run on a closed run: crossing it at a slant. A line that would follow one is none. */
    private const val CROSSING = 60f
    /**
     * Cells this close to a line found already cost [AWAY] more a metre, so that the next search goes its own way; a line
     * that runs closer than this to the others for most of its way is the same line.
     */
    private const val APART = 100f
    private const val AWAY = 2f
    /** Another line counts if it costs at most this much more than the best and shares at most this part of its way. */
    private const val OTHER_COST = 1.6f
    private const val OTHER_SHARED = 0.5f
    /** A steeper, more direct way is worth a word if it is at most this long against the line. */
    private const val DIRECT = 0.75f
    /** Metres a minute in open ground, among trees, and on a run. */
    private const val SPEED_OPEN = 200f
    private const val SPEED_FOREST = 100f
    private const val SPEED_PISTE = 250f

    private val DC = intArrayOf(1, -1, 0, 0, 1, 1, -1, -1, 2, 2, -2, -2, 1, 1, -1, -1)
    private val DR = intArrayOf(0, 0, 1, -1, 1, -1, 1, -1, 1, -1, 1, -1, 2, -2, 2, -2)
    private val STEP = FloatArray(DC.size) { sqrt((DC[it] * DC[it] + DR[it] * DR[it]).toFloat()) }

    /**
     * The cells that the straight line of a step from the middle of a cell to the middle of another touches, by [walk],
     * as row and column offsets from where it starts (the first is that cell), and its length in each, in cells.
     */
    private class Move(val dr: IntArray, val dc: IntArray, val part: FloatArray)

    private val MOVES = Array(DC.size) { k ->
        val dr = ArrayList<Int>()
        val dc = ArrayList<Int>()
        val part = ArrayList<Float>()
        walk(0.5f, 0.5f, 0.5f + DC[k], 0.5f + DR[k]) { c, r, share, _ -> dc += c; dr += r; part += share * STEP[k]; true }
        Move(dr.toIntArray(), dc.toIntArray(), part.toFloatArray())
    }

    /**
     * Visits the cells of a grid of unit cells that the straight piece from (u0, v0) to (u1, v1) touches, in order: [visit]
     * gets the column, the row, the share of the piece in that cell and where the middle of that share lies on the piece (0
     * to 1). Through a corner, the 2 cells beside it are touched too, with no share: a line cuts no corner. Stops when
     * [visit] returns false, and returns whether it went all the way.
     */
    internal inline fun walk(u0: Float, v0: Float, u1: Float, v1: Float, visit: (c: Int, r: Int, share: Float, at: Float) -> Boolean): Boolean {
        var c = floor(u0).toInt()
        var r = floor(v0).toInt()
        val cEnd = floor(u1).toInt()
        val rEnd = floor(v1).toInt()
        val du = u1 - u0
        val dv = v1 - v0
        val sc = if (du > 0) 1 else -1
        val sr = if (dv > 0) 1 else -1
        // Where on the piece (0 to 1) the next column or row begins, and how far apart they lie.
        val stepC = if (du != 0f) 1f / kotlin.math.abs(du) else Float.POSITIVE_INFINITY
        val stepR = if (dv != 0f) 1f / kotlin.math.abs(dv) else Float.POSITIVE_INFINITY
        var nextC = if (du > 0) (c + 1 - u0) * stepC else if (du < 0) (u0 - c) * stepC else Float.POSITIVE_INFINITY
        var nextR = if (dv > 0) (r + 1 - v0) * stepR else if (dv < 0) (v0 - r) * stepR else Float.POSITIVE_INFINITY
        var from = 0f
        var left = kotlin.math.abs(cEnd - c) + kotlin.math.abs(rEnd - r) + 1
        while (true) {
            val last = (c == cEnd && r == rEnd) || left-- <= 0
            val to = if (last) 1f else min(1f, min(nextC, nextR))
            if (!visit(c, r, max(0f, to - from), (from + to) / 2)) return false
            if (last) return true
            from = to
            if (kotlin.math.abs(nextC - nextR) < 1e-5f) {
                if (!visit(c, r + sr, 0f, from) || !visit(c + sc, r, 0f, from)) return false
                c += sc; r += sr; nextC += stepC; nextR += stepR; left--
            } else if (nextC < nextR) {
                c += sc; nextC += stepC
            } else {
                r += sr; nextR += stepR
            }
        }
    }

    /**
     * The cells of [t] that the straight piece from (ax, ay) to (bx, by) touches, in order, by [walk]: [visit] gets each,
     * the metres of the piece in it and the point in the middle of them. False if it stops or leaves the terrain.
     */
    internal inline fun cells(t: Terrain, ax: Float, ay: Float, bx: Float, by: Float, visit: (i: Int, metres: Float, x: Float, y: Float) -> Boolean): Boolean {
        val len = hypot(bx - ax, by - ay)
        return walk((ax - t.x0) / t.cell, (ay - t.y0) / t.cell, (bx - t.x0) / t.cell, (by - t.y0) / t.cell) { c, r, share, at ->
            c in 0 until t.w && r in 0 until t.h && visit(r * t.w + c, share * len, ax + (bx - ax) * at, ay + (by - ay) * at)
        }
    }

    /**
     * A run or ski route: its number ("" for a link), its line in metres, and whether it is open. An open one is secured
     * by the ski patrol: a line may use it where the ground beside it is too steep, but keeps off it where it can. A closed
     * one is closed to everyone: a line crosses it only where it must, and never follows it.
     */
    class Track(val ref: String, val xy: FloatArray, val open: Boolean)

    /**
     * Up to 3 lines from ([sx], [sy]) to the nearest of [goal] (points in metres, e.g. a station or a run), with the slope
     * limit of [danger], off the groomed [tracks] where the ground allows. [protectedName] names the protected area at a
     * point, for the reason why there is no line.
     */
    fun plan(
        t: Terrain, sx: Float, sy: Float, goal: List<Pair<Float, Float>>, danger: Danger, tracks: List<Track> = emptyList(),
        protectedName: (Float, Float) -> String? = { _, _ -> null },
    ): FreerideResult {
        val limit = danger.maxSlope ?: return FreerideResult.None("Bei Lawinengefahr 4 und 5 plant die App keine Linien abseits der Pisten.")
        val s = t.index(sx, sy)
        if (s < 0) return FreerideResult.None("Der Start liegt ausserhalb der Karte.")
        if (goal.isEmpty()) return FreerideResult.None("Wähle ein Ziel.")
        val goalCells = goalCells(t, goal)
        if (goalCells.isEmpty()) return FreerideResult.None("Das Ziel liegt ausserhalb der Karte.")
        if (t.has(s, Terrain.PROTECTED)) return FreerideResult.None("Der Start liegt in einem Schutzgebiet" + (protectedName(sx, sy)?.let { " ($it)" } ?: "") + ".")
        if (t.has(s, Terrain.WATER)) return FreerideResult.None("Der Start liegt auf einem See.")
        if (t.slopeAt(s) > limit) return FreerideResult.None("Der Start ist ${t.slopeAt(s)}° steil, steiler als $limit° für Lawinenstufe ${danger.label}.")
        val lowest = goalCells.minOf { t.z(it) }
        if (lowest >= t.z(s) - 5) return FreerideResult.None("Das Ziel liegt nicht tiefer als der Start. Die Linie führt nur abwärts.")
        val steeper = min(45, limit + 5)

        val w = Window(t, s, goalCells, goal, limit, avoidProtected = true, tracks)
        val best = w.search(null)
        if (best == null) {
            // Why not: through a protected area, or only steeper?
            Window(t, s, goalCells, goal, limit, avoidProtected = false, tracks).search(null)?.let { path ->
                val inside = path.firstOrNull { t.has(it, Terrain.PROTECTED) }
                val name = inside?.let { protectedName(t.x(it), t.y(it)) }
                return FreerideResult.None("Nur durch ein Schutzgebiet" + (name?.let { " ($it)" } ?: "") + ". Dort ist Freeriden verboten oder unerwünscht.")
            }
            // Or only over steeper ground: the least steepness that gives a line, and where it gets that steep.
            val (x, y, slope) = steepest(t, s, goalCells, goal, limit, tracks)
                ?: return FreerideResult.None("Kein Weg bis zum Ziel, der nur abwärts führt, auch nicht über steilere Hänge.")
            val level = Danger.entries.filter { (it.maxSlope ?: 0) >= slope }.maxByOrNull { it.level }
            return FreerideResult.None(
                "Zu steil: Bis zum Ziel geht es nur über Hänge bis $slope° (rot markiert). " +
                    (level?.let { "Bei Lawinenstufe ${danger.label} gelten höchstens $limit°, eine Linie gäbe es erst bei Stufe ${it.label}." }
                        ?: "Das ist bei jeder Lawinenstufe zu steil."),
                x, y, slope,
            )
        }

        // Other ways: the cells near each line found cost more, and a line counts if it is not much dearer and goes its own way.
        val paths = arrayListOf(best)
        val away = FloatArray(w.size)
        val bestCost = w.cost(best)
        w.markNear(best, away)
        var tries = 0
        while (paths.size < 3 && tries++ < 4) {
            val p = w.search(away) ?: break
            if (w.cost(p) > OTHER_COST * bestCost) break
            if (w.shared(p, away) <= OTHER_SHARED) paths += p
            w.markNear(p, away)
        }
        // A line that would follow a closed run is none: closed runs are only crossed.
        val all = paths.map { w.line(it) }
        val lines = all.filter { it.closedStretch <= CROSSING }
        if (lines.isEmpty()) {
            val refs = all.first().closedPistes.take(3)
            return FreerideResult.None(
                "Nur entlang gesperrter Pisten" + (if (refs.isNotEmpty()) " (Nr. ${refs.joinToString(", ")})" else "") +
                    ". Gesperrte Pisten darf niemand befahren, die Linie quert sie höchstens.",
            )
        }
        label(lines)

        // Would a steeper way be much more direct? Then say so: the line goes round because of the danger.
        val note = if (limit >= 45) null else Window(t, s, goalCells, goal, steeper, avoidProtected = true, tracks).let { ws ->
            ws.search(null)?.takeIf { ws.length(it) <= DIRECT * w.length(best) }?.let {
                "Direkter ginge es nur über Hänge bis $steeper°, zu steil für Lawinenstufe ${danger.label}."
            }
        }
        return FreerideResult.Lines(lines, note)
    }

    /**
     * What each line does best of all: the shortest, the least steep, the least on runs, the least in forest; a line that
     * is best at none is named by where it runs against the first.
     */
    private fun label(lines: List<FreerideResult.Line>) {
        if (lines.size < 2) return
        fun share(l: FreerideResult.Line) = if (l.length > 0) l.onPiste / l.length else 0f
        // The one line that is best by a clear margin, else none.
        fun clear(key: (FreerideResult.Line) -> Float, margin: (Float) -> Float): Int? {
            val order = lines.indices.sortedBy { key(lines[it]) }
            return order[0].takeIf { key(lines[order[1]]) - key(lines[order[0]]) >= margin(key(lines[order[0]])) }
        }
        val wins = listOf(
            "Kürzeste" to clear({ it.length }) { it * 0.05f },
            "Flachste" to clear({ it.maxSlope + it.over30 / 1000f }) { 2f },
            "Wenig Piste" to clear({ share(it) }) { 0.1f },
            "Wenig Wald" to clear({ it.forest }) { 0.1f },
        )
        fun mean(l: FreerideResult.Line, off: Int) = (off until l.xy.size step 2).map { l.xy[it] }.average().toFloat()
        val taken = HashSet<String>()
        lines.forEachIndexed { k, l ->
            l.label = wins.firstOrNull { (name, at) -> at == k && name !in taken }?.first ?: run {
                if (k == 0) return@run "Ausgewogen"
                val dx = mean(l, 0) - mean(lines[0], 0)
                val dy = mean(l, 1) - mean(lines[0], 1)
                val ew = if (dx < 0) "Westlicher" else "Östlicher"
                val ns = if (dy < 0) "Nördlicher" else "Südlicher"
                (if (kotlin.math.abs(dx) >= kotlin.math.abs(dy)) listOf(ew, ns) else listOf(ns, ew)).firstOrNull { it !in taken } ?: "Linie ${k + 1}"
            }
            taken += l.label
        }
    }

    /**
     * Where no line keeps under [limit]: the least steepness up to 45° that gives one, found by halving, and where a line
     * must be that steep, by the rules of the window (on a run nothing, near the ends the slope alone): the first such
     * point of the line that keeps off that steep ground wherever a way leads round it. Null if not even 45° gives a line.
     */
    private fun steepest(t: Terrain, s: Int, goalCells: Set<Int>, goal: List<Pair<Float, Float>>, limit: Int, tracks: List<Track>): Triple<Float, Float, Int>? {
        if (limit >= 45) return null
        var found = Window(t, s, goalCells, goal, 45, avoidProtected = true, tracks).let { w -> w.search(null)?.let { w to it } } ?: return null
        var lo = limit + 1
        var hi = 45
        while (lo < hi) {
            val mid = (lo + hi) / 2
            val w = Window(t, s, goalCells, goal, mid, avoidProtected = true, tracks)
            val p = w.search(null)
            if (p != null) { found = w to p; hi = mid } else lo = mid + 1
        }
        val (w, path) = found
        // Every line touches ground that steep somewhere: with it dear, the line touches it only where it must.
        val dear = FloatArray(w.size) { l -> if (w.steepness(w.global(l)) >= hi) 1000f else 0f }
        val i = w.crux(w.search(dear) ?: path)
        return Triple(t.x(i), t.y(i), w.steepness(i))
    }

    private fun goalCells(t: Terrain, goal: List<Pair<Float, Float>>): Set<Int> {
        val out = HashSet<Int>()
        val k = ceil(GOAL_RADIUS / t.cell).toInt()
        for ((gx, gy) in goal) {
            val g = t.index(gx, gy)
            if (g < 0) continue
            val gc = g % t.w
            val gr = g / t.w
            for (dr in -k..k) for (dc in -k..k) {
                val r = gr + dr
                val c = gc + dc
                if (r !in 0 until t.h || c !in 0 until t.w) continue
                if (hypot(dc * t.cell, dr * t.cell) <= GOAL_RADIUS) out += r * t.w + c
            }
        }
        return out
    }

    /** The ground round the start and the goal, with 1.5 km about them: where a line may go, and what each metre costs. */
    private class Window(
        val t: Terrain, val s: Int, goals: Set<Int>, goal: List<Pair<Float, Float>>, val limit: Int, val avoidProtected: Boolean, tracks: List<Track>,
    ) {
        val c0: Int
        val c1: Int
        val r0: Int
        val r1: Int
        val ww: Int
        val wh: Int
        val size: Int get() = ww * wh
        private val gx = goal.map { it.first }.average().toFloat()
        private val gy = goal.map { it.second }.average().toFloat()
        private val reach = goal.maxOf { hypot(it.first - gx, it.second - gy) } + GOAL_RADIUS
        /** Near the start and the goal: lift stations among houses, runs, and steeper ground close by, are allowed. */
        private val free: BooleanArray
        private val isGoal: BooleanArray
        /** The run each cell lies on, by its place in the tracks, or -1. */
        private val piste: IntArray
        /** Whether each cell lies on an open run: secured, it may be steeper than the limit. */
        private val secured: BooleanArray
        private val refs = tracks.map { it.ref }
        /** Whether a line may touch each cell. */
        private val ok: BooleanArray
        /** What a metre in each cell costs, by [factor]. */
        private val fac: FloatArray

        init {
            val sx = t.x(s)
            val sy = t.y(s)
            val xs = goal.map { it.first } + sx
            val ys = goal.map { it.second } + sy
            c0 = max(0, ((xs.min() - 1500 - t.x0) / t.cell).toInt())
            c1 = min(t.w - 1, ((xs.max() + 1500 - t.x0) / t.cell).toInt())
            r0 = max(0, ((ys.min() - 1500 - t.y0) / t.cell).toInt())
            r1 = min(t.h - 1, ((ys.max() + 1500 - t.y0) / t.cell).toInt())
            ww = c1 - c0 + 1
            wh = r1 - r0 + 1
            free = BooleanArray(ww * wh)
            val k = ceil(FREE_NEAR_ENDS / t.cell).toInt()
            for ((px, py) in goal + (sx to sy)) {
                val i = t.index(px, py)
                if (i < 0) continue
                val pr = i / t.w
                val pc = i % t.w
                for (dr in -k..k) for (dc in -k..k) {
                    val r = pr + dr
                    val c = pc + dc
                    if (r in r0..r1 && c in c0..c1 && hypot(dc * t.cell, dr * t.cell) <= FREE_NEAR_ENDS) free[(r - r0) * ww + (c - c0)] = true
                }
            }
            isGoal = BooleanArray(ww * wh)
            for (i in goals) if (inside(i)) isGoal[local(i)] = true
            piste = IntArray(ww * wh) { -1 }
            secured = BooleanArray(ww * wh)
            tracks.forEachIndexed { ti, tr ->
                for (j in 0 until tr.xy.size / 2 - 1) {
                    val ax = tr.xy[2 * j]
                    val ay = tr.xy[2 * j + 1]
                    val bx = tr.xy[2 * j + 2]
                    val by = tr.xy[2 * j + 3]
                    val cMin = max(c0, floor((min(ax, bx) - PISTE_HALF_WIDTH - t.x0) / t.cell).toInt())
                    val cMax = min(c1, floor((max(ax, bx) + PISTE_HALF_WIDTH - t.x0) / t.cell).toInt())
                    val rMin = max(r0, floor((min(ay, by) - PISTE_HALF_WIDTH - t.y0) / t.cell).toInt())
                    val rMax = min(r1, floor((max(ay, by) + PISTE_HALF_WIDTH - t.y0) / t.cell).toInt())
                    for (r in rMin..rMax) for (c in cMin..cMax) {
                        val px = t.x0 + (c + 0.5f) * t.cell
                        val py = t.y0 + (r + 0.5f) * t.cell
                        if (toSegment(px, py, ax, ay, bx, by) > PISTE_HALF_WIDTH) continue
                        val l = (r - r0) * ww + (c - c0)
                        if (piste[l] < 0 || tr.open) piste[l] = ti
                        if (tr.open) secured[l] = true
                    }
                }
            }
            ok = BooleanArray(ww * wh) { l -> open(global(l), l) }
            fac = FloatArray(ww * wh) { l -> factor(global(l), l) }
        }

        fun inside(i: Int): Boolean { val r = i / t.w; val c = i % t.w; return r in r0..r1 && c in c0..c1 }
        fun local(i: Int) = (i / t.w - r0) * ww + (i % t.w - c0)
        fun global(l: Int) = (l / ww + r0) * t.w + (l % ww + c0)

        private fun open(i: Int, l: Int): Boolean {
            if (t.has(i, Terrain.NODATA) || t.has(i, Terrain.WATER)) return false
            // An open run: the ski patrol secures it, steep or not, through villages and protected areas alike.
            if (secured[l]) return true
            if (avoidProtected && t.has(i, Terrain.PROTECTED)) return false
            val near = free[l]
            if (!near && t.has(i, Terrain.BUILDING)) return false
            // The cell itself never steeper than the limit, and away from the ends not within 20 m of steeper ground.
            if (t.slopeAt(i) > limit) return false
            return near || t.nearAt(i) <= limit
        }

        /** What a metre in cell [i] costs, but for the push on flat ground: a margin from the limit, trees, villages, runs. */
        private fun factor(i: Int, l: Int): Float {
            var f = 1f
            val sl = t.slopeAt(i)
            if (sl > limit - 5) f += 0.25f * (sl - (limit - 5))  // keep a margin from the limit
            if (t.has(i, Terrain.FOREST)) f += 0.6f               // slower among trees
            if (!free[l]) {
                if (t.has(i, Terrain.VILLAGE)) f += 2f              // through a village only if need be
                // Off the open runs where the ground allows; across closed ones only where it must.
                if (piste[l] >= 0) f += if (secured[l]) ON_PISTE else ON_CLOSED
            }
            return f
        }

        /** How steep a line in cell [i] counts: by its slope and the ground within 20 m, near the ends its slope alone, on a run nothing. */
        fun steepness(i: Int): Int {
            val l = local(i)
            return if (secured[l]) 0 else if (free[l]) t.slopeAt(i) else max(t.slopeAt(i), t.nearAt(i))
        }

        /** The first cell that a path touches where it is steepest, by [steepness]. */
        fun crux(path: IntArray): Int {
            var best = path[0]
            for (k in 1 until path.size) cells(t, t.x(path[k - 1]), t.y(path[k - 1]), t.x(path[k]), t.y(path[k])) { i, _, _, _ ->
                if (steepness(i) > steepness(best)) best = i
                true
            }
            return best
        }

        /** How far above the lowest point before it a line may rise in a cell: more on an open run. */
        private fun rise(l: Int) = if (secured[l]) RISE_ON_RUN else RISE

        /** Too flat to glide: pushing. */
        private fun flat(drop: Float, d: Float) = if (d > 0 && drop / d < 0.05f) 1.5f else 0f

        private fun heuristic(i: Int) = max(0f, hypot(t.x(i) - gx, t.y(i) - gy) - reach)

        /**
         * A* over the cells of the window, [away] added to the cost of a metre where it is set; null if no line keeps the
         * rules. Downhill: no cell that a line runs through more than [RISE] above the lowest one before it ([RISE_ON_RUN]
         * on an open run).
         */
        fun search(away: FloatArray?): IntArray? {
            val g = FloatArray(size) { Float.MAX_VALUE }
            val from = IntArray(size) { -1 }
            val closed = BooleanArray(size)
            /** The lowest point of the best way to each cell. */
            val low = FloatArray(size)
            val heap = Heap()
            val ls = local(s)
            g[ls] = 0f
            low[ls] = t.z(s)
            heap.push(ls, heuristic(s))
            var expanded = 0
            while (heap.size > 0) {
                val cl = heap.pop()
                if (closed[cl]) continue
                closed[cl] = true
                if (isGoal[cl]) {
                    val path = ArrayList<Int>()
                    var l = cl
                    while (l >= 0) { path += global(l); l = from[l] }
                    return path.reversed().toIntArray()
                }
                if (++expanded > 600_000) return null
                val cur = global(cl)
                val cr = cur / t.w
                val cc = cur % t.w
                val zc = t.z(cur)
                val gc = g[cl]
                val lc = low[cl]
                steps@ for (k in DC.indices) {
                    val r = cr + DR[k]
                    val c = cc + DC[k]
                    if (r < r0 || r > r1 || c < c0 || c > c1) continue
                    val nl = (r - r0) * ww + (c - c0)
                    if (closed[nl] || !ok[nl]) continue
                    // Every cell that the straight step touches keeps the rules, in order, as along a line; its cost is
                    // what each metre in each of them costs.
                    val m = MOVES[k]
                    var lowest = lc
                    var cost = 0f
                    for (q in m.dr.indices) {
                        val ql = (cr + m.dr[q] - r0) * ww + (cc + m.dc[q] - c0)
                        if (q > 0) {
                            if (!ok[ql]) continue@steps
                            if (m.part[q] * t.cell >= HEIGHT_SHARE) {
                                val zq = t.z(global(ql))
                                if (zq > lowest + rise(ql)) continue@steps
                                lowest = min(lowest, zq)
                            }
                        }
                        cost += m.part[q] * t.cell * (fac[ql] + (away?.get(ql) ?: 0f))
                    }
                    val d = STEP[k] * t.cell
                    val ng = gc + cost + d * flat(zc - t.z(r * t.w + c), d)
                    if (ng < g[nl]) {
                        g[nl] = ng
                        from[nl] = cl
                        low[nl] = lowest
                        heap.push(nl, ng + heuristic(r * t.w + c))
                    }
                }
            }
            return null
        }

        /** What a path costs, step by step, as the search counts it without [AWAY]. */
        fun cost(path: IntArray): Float {
            var sum = 0f
            for (k in 1 until path.size) sum += stepCost(path[k - 1], path[k])
            return sum
        }

        private fun stepCost(a: Int, b: Int): Float {
            val d = hypot(t.x(b) - t.x(a), t.y(b) - t.y(a))
            var sum = d * flat(t.z(a) - t.z(b), d)
            cells(t, t.x(a), t.y(a), t.x(b), t.y(b)) { i, metres, _, _ -> sum += metres * fac[local(i)]; true }
            return sum
        }

        fun length(path: IntArray): Float {
            var sum = 0f
            for (k in 1 until path.size) sum += hypot(t.x(path[k]) - t.x(path[k - 1]), t.y(path[k]) - t.y(path[k - 1]))
            return sum
        }

        /** The cells within [APART] of a path cost [AWAY] more a metre for the next search; not near the ends. */
        fun markNear(path: IntArray, away: FloatArray) {
            val k = ceil(APART / t.cell).toInt()
            for (i in path) {
                val pr = i / t.w
                val pc = i % t.w
                for (dr in -k..k) for (dc in -k..k) {
                    val r = pr + dr
                    val c = pc + dc
                    if (r !in r0..r1 || c !in c0..c1 || hypot(dc * t.cell, dr * t.cell) > APART) continue
                    val l = (r - r0) * ww + (c - c0)
                    if (!free[l]) away[l] = AWAY
                }
            }
        }

        /** The part of a path, away from the ends, that runs near the lines found before it. */
        fun shared(path: IntArray, away: FloatArray): Float {
            var all = 0
            var near = 0
            for (i in path) {
                val l = local(i)
                if (free[l]) continue
                all++
                if (away[l] > 0f) near++
            }
            return if (all == 0) 1f else near.toFloat() / all
        }

        /** The cost of a straight piece of a line and the lowest point of the line after it. */
        private class Piece(val cost: Float, val low: Float)

        /**
         * The straight way from ([ax], [ay]) to ([bx], [by]), if every cell that it touches keeps the rules, in order: open
         * ground, and where it runs [HEIGHT_SHARE] or more never more than [RISE] above [low], the lowest point of the line
         * before it, or a lower one on it.
         */
        private fun along(ax: Float, ay: Float, bx: Float, by: Float, low: Float): Piece? {
            val ia = t.index(ax, ay)
            val ib = t.index(bx, by)
            if (ia < 0 || ib < 0) return null
            val len = hypot(bx - ax, by - ay)
            var lowest = low
            var cost = len * flat(t.z(ia) - t.z(ib), len)
            val keeps = cells(t, ax, ay, bx, by) { i, metres, _, _ ->
                if (!inside(i)) return@cells false
                val l = local(i)
                if (!ok[l]) return@cells false
                if (metres >= HEIGHT_SHARE) {
                    val z = t.z(i)
                    if (z > lowest + rise(l)) return@cells false
                    lowest = min(lowest, z)
                }
                cost += metres * fac[l]
                true
            }
            return if (keeps) Piece(cost, lowest) else null
        }

        /**
         * The path as a line one would ride: straight where a straight way keeps the rules and costs no more than the
         * cells it replaces, then with its corners rounded where the rounder line keeps them too.
         */
        private fun smooth(path: IntArray): FloatArray {
            val cum = FloatArray(path.size)
            for (k in 1 until path.size) cum[k] = cum[k - 1] + stepCost(path[k - 1], path[k])
            // The lowest point of the path up to each of its cells, as the search had it: a straight piece may not dip
            // below it, so that the steps of the path after it still keep the rules.
            val pathLow = FloatArray(path.size)
            pathLow[0] = t.z(path[0])
            for (k in 1 until path.size) {
                pathLow[k] = pathLow[k - 1]
                cells(t, t.x(path[k - 1]), t.y(path[k - 1]), t.x(path[k]), t.y(path[k])) { i, m, _, _ ->
                    if (m >= HEIGHT_SHARE) pathLow[k] = min(pathLow[k], t.z(i))
                    true
                }
            }
            val kept = arrayListOf(path[0])
            var a = 0
            var low = pathLow[0]
            while (a < path.size - 1) {
                var b = a + 1
                // The step itself, as the search took it.
                var lowAtB = along(t.x(path[a]), t.y(path[a]), t.x(path[b]), t.y(path[b]), low)?.low ?: pathLow[b]
                var j = a + 2
                while (j < path.size && j - a <= 60) {
                    val piece = along(t.x(path[a]), t.y(path[a]), t.x(path[j]), t.y(path[j]), low) ?: break
                    if (piece.cost > cum[j] - cum[a] + 1f || piece.low < pathLow[j]) break
                    b = j
                    lowAtB = piece.low
                    j++
                }
                kept += path[b]
                low = lowAtB
                a = b
            }
            var line = FloatArray(kept.size * 2) { if (it % 2 == 0) t.x(kept[it / 2]) else t.y(kept[it / 2]) }
            // Two rounds of corner cutting (Chaikin): each corner where the rounder line keeps the rules; and the whole
            // line checked once more, from its start, as a rider would follow it.
            repeat(2) { line = round(line).takeIf { keeps(it) } ?: return line }
            return line
        }

        /** Whether a line keeps the rules in every cell that it touches, from its first point. */
        private fun keeps(p: FloatArray): Boolean {
            var low = t.z(t.index(p[0], p[1]))
            for (k in 0 until p.size / 2 - 1) low = along(p[2 * k], p[2 * k + 1], p[2 * k + 2], p[2 * k + 3], low)?.low ?: return false
            return true
        }

        /**
         * One round of corner cutting: each corner is replaced by 2 points, a quarter of the way along the pieces beside
         * it, where the cut keeps the rules and leaves the line after it no lower than before, so that the rest still
         * keeps them; else the corner stays.
         */
        private fun round(line: FloatArray): FloatArray {
            val n = line.size / 2
            if (n < 3) return line
            val out = ArrayList<Float>(line.size * 2)
            out += line[0]; out += line[1]
            // The last point of the new line and its lowest point so far; the lowest point of the old line at its corner.
            var cx = line[0]
            var cy = line[1]
            var low = t.z(t.index(cx, cy))
            var oldLow = low
            for (k in 1 until n - 1) {
                val px = line[2 * k - 2]; val py = line[2 * k - 1]
                val qx = line[2 * k]; val qy = line[2 * k + 1]
                val rx = line[2 * k + 2]; val ry = line[2 * k + 3]
                oldLow = along(px, py, qx, qy, oldLow)?.low ?: min(oldLow, t.z(t.index(qx, qy)))
                val ax = 0.25f * px + 0.75f * qx; val ay = 0.25f * py + 0.75f * qy
                val bx = 0.75f * qx + 0.25f * rx; val by = 0.75f * qy + 0.25f * ry
                val toA = along(cx, cy, ax, ay, low)
                val cut = toA?.let { along(ax, ay, bx, by, it.low) }
                val oldAtB = along(qx, qy, bx, by, oldLow)?.low ?: oldLow
                if (cut != null && cut.low >= oldAtB) {
                    out += ax; out += ay; out += bx; out += by
                    cx = bx; cy = by; low = cut.low
                } else {
                    out += qx; out += qy
                    low = along(cx, cy, qx, qy, low)?.low ?: min(low, t.z(t.index(qx, qy)))
                    cx = qx; cy = qy
                }
            }
            out += line[2 * n - 2]; out += line[2 * n - 1]
            return out.toFloatArray()
        }

        /** The line of a path, smoothed, with its numbers. */
        fun line(path: IntArray): FreerideResult.Line {
            val xy = smooth(path)
            val slopes = IntArray(xy.size / 2) { t.slopeAt(t.index(xy[2 * it], xy[2 * it + 1])) }
            var length = 0f
            var over30 = 0f
            var over35 = 0f
            var forest = 0f
            var onPiste = 0f
            var onClosed = 0f
            var stretch = 0f
            var closedStretch = 0f
            var minutes = 0f
            var steep = -1
            var steepX = xy[0]
            var steepY = xy[1]
            val byRef = HashMap<String, Float>()
            val closedRefs = HashMap<String, Float>()
            for (k in 0 until xy.size / 2 - 1) {
                cells(t, xy[2 * k], xy[2 * k + 1], xy[2 * k + 2], xy[2 * k + 3]) { i, d, x, y ->
                    val l = local(i)
                    // Steepness counts off the open runs, where the limit of the day holds; the runs the ski patrol secures.
                    val sl = if (secured[l]) 0 else t.slopeAt(i)
                    if (sl > steep) { steep = sl; steepX = x; steepY = y }
                    if (sl >= 30) over30 += d
                    if (sl >= 35) over35 += d
                    val trees = t.has(i, Terrain.FOREST)
                    if (trees) forest += d
                    val run = !free[l] && piste[l] >= 0
                    val on = run && secured[l]
                    if (on) {
                        onPiste += d
                        refs[piste[l]].takeIf { it.isNotEmpty() }?.let { byRef[it] = (byRef[it] ?: 0f) + d }
                    }
                    // On a closed run: how long at a stretch, crossing it or following it.
                    if (run && !on) {
                        onClosed += d
                        stretch += d
                        closedStretch = max(closedStretch, stretch)
                        refs[piste[l]].takeIf { it.isNotEmpty() }?.let { closedRefs[it] = (closedRefs[it] ?: 0f) + d }
                    } else if (d > 0f) stretch = 0f
                    minutes += d / if (trees) SPEED_FOREST else if (on) SPEED_PISTE else SPEED_OPEN
                    length += d
                    true
                }
            }
            val drop = t.z(t.index(xy[0], xy[1])) - t.z(t.index(xy[xy.size - 2], xy[xy.size - 1]))
            return FreerideResult.Line(
                xy, slopes, length, drop, max(0, steep), steepX, steepY, over30, over35,
                if (length > 0) forest / length else 0f, max(1, ceil(minutes).toInt()), onPiste,
                byRef.entries.sortedByDescending { it.value }.map { it.key },
                onClosed, closedStretch, closedRefs.entries.sortedByDescending { it.value }.map { it.key },
            )
        }
    }

    /** The distance from a point to a piece of line. */
    private fun toSegment(px: Float, py: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
        val dx = bx - ax
        val dy = by - ay
        val len2 = dx * dx + dy * dy
        val u = if (len2 == 0f) 0f else (((px - ax) * dx + (py - ay) * dy) / len2).coerceIn(0f, 1f)
        return hypot(px - (ax + u * dx), py - (ay + u * dy))
    }

    /** A plain binary heap of cells by cost. */
    private class Heap {
        private var keys = FloatArray(1024)
        private var vals = IntArray(1024)
        var size = 0
            private set

        fun push(v: Int, k: Float) {
            if (size == keys.size) { keys = keys.copyOf(size * 2); vals = vals.copyOf(size * 2) }
            var i = size++
            while (i > 0) {
                val p = (i - 1) / 2
                if (keys[p] <= k) break
                keys[i] = keys[p]; vals[i] = vals[p]; i = p
            }
            keys[i] = k; vals[i] = v
        }

        fun pop(): Int {
            val top = vals[0]
            val k = keys[--size]
            val v = vals[size]
            var i = 0
            while (true) {
                var c = 2 * i + 1
                if (c >= size) break
                if (c + 1 < size && keys[c + 1] < keys[c]) c++
                if (keys[c] >= k) break
                keys[i] = keys[c]; vals[i] = vals[c]; i = c
            }
            if (size > 0) { keys[i] = k; vals[i] = v }
            return top
        }
    }
}
