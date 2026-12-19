package de.aletschnavi.app.map

import kotlin.math.ceil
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

/** A line found by [Freeride.plan], or why there is none. */
sealed interface FreerideResult {
    /**
     * The line from cell to cell in metres ([xy]), the slope of each point ([slopes]); its length, how far down it goes,
     * the steepest point, metres over 30° and 35°, the share in forest, and about how many minutes it takes.
     */
    class Line(
        val xy: FloatArray, val slopes: IntArray, val length: Float, val drop: Float, val maxSlope: Int,
        val steepX: Float, val steepY: Float, val over30: Float, val over35: Float, val forest: Float, val minutes: Int,
    ) : FreerideResult

    data class None(val why: String) : FreerideResult
}

/**
 * Lines off the runs, from the terrain alone: downhill all the way, never steeper than the [Danger] allows within 20 m
 * of the line, around cliffs, protected areas, water and houses, slower through forest. It knows nothing of the snow,
 * of avalanches that come from above, of cornices or of what has changed: it is an experiment, not advice.
 */
object Freeride {
    /** Near the start and the goal, houses and villages do not count: lift stations stand among them. */
    private const val FREE_NEAR_ENDS = 60f
    /** The goal is reached within this distance of one of its points. */
    private const val GOAL_RADIUS = 25f
    /** A step may rise this much: a metre of momentum and half a metre for the 10 m grid of heights, no more. */
    private const val RISE = 1.5f
    private const val SPEED_M_PER_MIN = 250f

    private val DC = intArrayOf(1, -1, 0, 0, 1, 1, -1, -1, 2, 2, -2, -2, 1, 1, -1, -1)
    private val DR = intArrayOf(0, 0, 1, -1, 1, -1, 1, -1, 1, -1, 1, -1, 2, -2, 2, -2)

    /**
     * The line from ([sx], [sy]) to the nearest of [goal] (points in metres, e.g. a station or a run), with the slope
     * limit of [danger]. [protectedName] names the protected area at a cell, for the reason why there is no line.
     */
    fun plan(t: Terrain, sx: Float, sy: Float, goal: List<Pair<Float, Float>>, danger: Danger, protectedName: (Float, Float) -> String? = { _, _ -> null }): FreerideResult {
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

        search(t, s, goalCells, goal, limit, avoidProtected = true)?.let { return line(t, it) }
        // Why not: through a protected area, or only steeper?
        search(t, s, goalCells, goal, limit, avoidProtected = false)?.let { path ->
            val inside = path.firstOrNull { t.has(it, Terrain.PROTECTED) }
            val name = inside?.let { protectedName(t.x(it), t.y(it)) }
            return FreerideResult.None("Nur durch ein Schutzgebiet" + (name?.let { " ($it)" } ?: "") + ". Dort ist Freeriden verboten oder unerwünscht.")
        }
        if (limit < 45) search(t, s, goalCells, goal, min(45, limit + 5), avoidProtected = true)?.let {
            return FreerideResult.None("Nur über Hänge bis ${min(45, limit + 5)}°, zu steil für Lawinenstufe ${danger.label}.")
        }
        return FreerideResult.None("Kein Weg abwärts unter $limit° bis zum Ziel.")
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

    /** A* over the cells, in a window round the start and the goal; null if no line keeps the rules. */
    private fun search(t: Terrain, s: Int, goals: Set<Int>, goal: List<Pair<Float, Float>>, limit: Int, avoidProtected: Boolean): IntArray? {
        val sx = t.x(s)
        val sy = t.y(s)
        // The window: start and goal with 1.5 km around them; cells are counted inside it.
        val xs = goal.map { it.first } + sx
        val ys = goal.map { it.second } + sy
        val c0 = max(0, ((xs.min() - 1500 - t.x0) / t.cell).toInt())
        val c1 = min(t.w - 1, ((xs.max() + 1500 - t.x0) / t.cell).toInt())
        val r0 = max(0, ((ys.min() - 1500 - t.y0) / t.cell).toInt())
        val r1 = min(t.h - 1, ((ys.max() + 1500 - t.y0) / t.cell).toInt())
        val ww = c1 - c0 + 1
        val wh = r1 - r0 + 1
        fun local(i: Int) = (i / t.w - r0) * ww + (i % t.w - c0)
        fun global(l: Int) = (l / ww + r0) * t.w + (l % ww + c0)
        val gx = goal.map { it.first }.average().toFloat()
        val gy = goal.map { it.second }.average().toFloat()
        val reach = goal.maxOf { hypot(it.first - gx, it.second - gy) } + GOAL_RADIUS

        // Near the start and the goal: lift stations among houses, and steeper ground close by, are allowed.
        val free = BooleanArray(ww * wh)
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
        val isGoal = BooleanArray(ww * wh)
        for (i in goals) { val r = i / t.w; val c = i % t.w; if (r in r0..r1 && c in c0..c1) isGoal[local(i)] = true }

        fun open(i: Int): Boolean {
            if (t.has(i, Terrain.NODATA) || t.has(i, Terrain.WATER)) return false
            if (avoidProtected && t.has(i, Terrain.PROTECTED)) return false
            val near = free[local(i)]
            if (!near && t.has(i, Terrain.BUILDING)) return false
            // The cell itself never steeper than the limit, and away from the ends not within 20 m of steeper ground.
            if (t.slopeAt(i) > limit) return false
            return near || t.nearAt(i) <= limit
        }

        val g = FloatArray(ww * wh) { Float.MAX_VALUE }
        val from = IntArray(ww * wh) { -1 }
        val closed = BooleanArray(ww * wh)
        val heap = Heap()
        g[local(s)] = 0f
        heap.push(local(s), max(0f, hypot(sx - gx, sy - gy) - reach))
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
            for (k2 in DC.indices) {
                val r = cr + DR[k2]
                val c = cc + DC[k2]
                if (r < r0 || r > r1 || c < c0 || c > c1) continue
                val nb = r * t.w + c
                val nl = (r - r0) * ww + (c - c0)
                if (closed[nl] || !open(nb)) continue
                // Do not cut a corner through closed ground: the cells beside the step must be open too.
                if (DC[k2] != 0 && DR[k2] != 0) {
                    val ar = cr + DR[k2] / (if (kotlin.math.abs(DR[k2]) == 2) 2 else 1)
                    val ac = cc + DC[k2] / (if (kotlin.math.abs(DC[k2]) == 2) 2 else 1)
                    if (!open(ar * t.w + cc) || !open(cr * t.w + ac)) continue
                }
                val dz = t.z(nb) - zc
                if (dz > RISE) continue
                val d = sqrt((DC[k2] * DC[k2] + DR[k2] * DR[k2]).toFloat()) * t.cell
                var f = 1f
                val sl = t.slopeAt(nb)
                if (sl > 25) f += 0.08f * (sl - 25)                       // prefer gentler ground
                if (t.has(nb, Terrain.FOREST)) f += 0.6f                   // slower among trees
                if (t.has(nb, Terrain.VILLAGE) && !free[nl]) f += 2f       // through a village only if need be
                if (-dz / d < 0.05f) f += 1.5f                             // too flat: pushing
                val ng = gc + d * f
                if (ng < g[nl]) {
                    g[nl] = ng
                    from[nl] = cl
                    heap.push(nl, ng + max(0f, hypot(t.x(nb) - gx, t.y(nb) - gy) - reach))
                }
            }
        }
        return null
    }

    private fun line(t: Terrain, path: IntArray): FreerideResult.Line {
        val xy = FloatArray(path.size * 2)
        val slopes = IntArray(path.size)
        var length = 0f
        var over30 = 0f
        var over35 = 0f
        var forest = 0f
        var steepest = 0
        for ((k, i) in path.withIndex()) {
            xy[2 * k] = t.x(i)
            xy[2 * k + 1] = t.y(i)
            slopes[k] = t.slopeAt(i)
            if (slopes[k] > slopes[steepest]) steepest = k
            if (k > 0) {
                val d = hypot(xy[2 * k] - xy[2 * k - 2], xy[2 * k + 1] - xy[2 * k - 1])
                length += d
                if (slopes[k] >= 30) over30 += d
                if (slopes[k] >= 35) over35 += d
                if (t.has(i, Terrain.FOREST)) forest += d
            }
        }
        val drop = t.z(path.first()) - t.z(path.last())
        return FreerideResult.Line(
            xy, slopes, length, drop, slopes[steepest], xy[2 * steepest], xy[2 * steepest + 1], over30, over35,
            if (length > 0) forest / length else 0f, max(1, ceil(length / SPEED_M_PER_MIN).toInt()),
        )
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
