package de.aletschnavi.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import de.aletschnavi.app.data.SkiData
import de.aletschnavi.app.map.Danger
import de.aletschnavi.app.map.Freeride
import de.aletschnavi.app.map.FreerideResult
import de.aletschnavi.app.map.Live
import de.aletschnavi.app.map.Proj
import de.aletschnavi.app.map.Terrain
import de.aletschnavi.app.map.Zone
import de.aletschnavi.app.nav.Network
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs
import kotlin.math.hypot

/** The terrain of the Aletsch Arena and the freeride lines over it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FreerideTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private val t by lazy { Terrain.load(ctx)!! }
    private val zones by lazy { Zone.load(ctx) }
    private fun pts(key: String) = Network.BY_KEY.getValue(key).points.map { Proj.x(it) to Proj.y(it) }
    private fun at(lat: Double, lon: Double) = t.index(Proj.x(lon), Proj.y(lat))
    /** The groomed runs, as the map passes them: ski routes are not groomed. */
    private val tracks by lazy { Live.pistes(SkiData.load(ctx), null).map { Freeride.Track(it.ref, it.xy, it.open) } }
    private fun plan(from: String, to: String, d: Danger): FreerideResult {
        val s = pts(from).first()
        return Freeride.plan(t, s.first, s.second, pts(to), d, tracks) { x, y -> Zone.at(zones, x, y)?.label }
    }
    private fun lines(from: String, to: String, d: Danger) = (plan(from, to, d) as FreerideResult.Lines).all

    /** The cells on an open run, as the planner marks them: within 15 m of its middle. The ski patrol secures them. */
    private val secured by lazy {
        val out = HashSet<Int>()
        for (tr in tracks) for (j in 0 until tr.xy.size / 2 - 1) {
            val ax = tr.xy[2 * j]; val ay = tr.xy[2 * j + 1]; val bx = tr.xy[2 * j + 2]; val by = tr.xy[2 * j + 3]
            val c0 = ((minOf(ax, bx) - 15 - t.x0) / t.cell).toInt() - 1
            val c1 = ((maxOf(ax, bx) + 15 - t.x0) / t.cell).toInt() + 1
            val r0 = ((minOf(ay, by) - 15 - t.y0) / t.cell).toInt() - 1
            val r1 = ((maxOf(ay, by) + 15 - t.y0) / t.cell).toInt() + 1
            for (r in maxOf(0, r0)..minOf(t.h - 1, r1)) for (c in maxOf(0, c0)..minOf(t.w - 1, c1)) {
                val i = r * t.w + c
                if (toSegment(t.x(i), t.y(i), ax, ay, bx, by) <= 15f) out += i
            }
        }
        out
    }

    private fun toSegment(px: Float, py: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
        val dx = bx - ax; val dy = by - ay; val l2 = dx * dx + dy * dy
        val u = if (l2 == 0f) 0f else (((px - ax) * dx + (py - ay) * dy) / l2).coerceIn(0f, 1f)
        return hypot(px - (ax + u * dx), py - (ay + u * dy))
    }

    /**
     * A line keeps the rules in every cell that it touches: no water; off the open runs no protected ground, never steeper
     * than [limit], and away from the ends no houses and nothing steeper within 20 m; in every cell that it runs through
     * never more than 3 m above its lowest point so far (12 m on an open run, which is made to be skied); and it ends at
     * the goal.
     */
    private fun assertKeepsTheRules(l: FreerideResult.Line, from: String, to: String, limit: Int, runs: Set<Int> = secured) {
        val goal = pts(to)
        // Near the ends (the cells within 60 m of the start's and the goal's cells) houses and steep ground close by count not.
        val near = HashSet<Int>()
        for ((x, y) in goal + pts(from).first()) {
            val e = t.index(x, y)
            if (e < 0) continue
            for (dr in -6..6) for (dc in -6..6) if (hypot(dc * t.cell, dr * t.cell) <= 60) near += (e / t.w + dr) * t.w + (e % t.w + dc)
        }
        var low = t.z(t.index(l.xy[0], l.xy[1]))
        var touched = 0
        for (k in 0 until l.xy.size / 2 - 1) {
            val whole = Freeride.cells(t, l.xy[2 * k], l.xy[2 * k + 1], l.xy[2 * k + 2], l.xy[2 * k + 3]) { i, metres, x, y ->
                touched++
                val run = i in runs
                assertTrue("water at $x $y", !t.has(i, Terrain.WATER))
                if (!run) {
                    assertTrue("protected at $x $y", !t.has(i, Terrain.PROTECTED))
                    assertTrue("${t.slopeAt(i)}° at $x $y", t.slopeAt(i) <= limit)
                    if (i !in near) assertTrue("house or steep ground near $x $y", !t.has(i, Terrain.BUILDING) && t.nearAt(i) <= limit)
                }
                // Downhill all the way: never more than 3 m above the lowest point so far, which speed carries a rider over;
                // by the height of each cell that the line runs through, not of one whose corner it grazes.
                if (metres >= Freeride.HEIGHT_SHARE) {
                    assertTrue("${t.z(i)} after a low of $low at $x $y", t.z(i) <= low + if (run) 12f else 3f)
                    low = minOf(low, t.z(i))
                }
                true
            }
            assertTrue(whole)
        }
        assertTrue(touched > l.length / t.cell)
        assertTrue(goal.any { hypot(l.xy[l.xy.size - 2] - it.first, l.xy[l.xy.size - 1] - it.second) <= 30 })
    }

    /** The walk over the grid touches each cell a piece passes through, and through a corner the 2 beside it. */
    @Test fun theWalkTouchesEveryCell() {
        fun touched(u0: Float, v0: Float, u1: Float, v1: Float): List<Triple<Int, Int, Float>> {
            val out = ArrayList<Triple<Int, Int, Float>>()
            Freeride.walk(u0, v0, u1, v1) { c, r, share, _ -> out += Triple(c, r, share); true }
            return out
        }
        // Straight, diagonal through a corner, and a knight's move.
        assertEquals(listOf(0 to 0, 1 to 0, 2 to 0), touched(0.5f, 0.5f, 2.5f, 0.5f).map { it.first to it.second })
        assertEquals(listOf(0 to 0, 0 to 1, 1 to 0, 1 to 1), touched(0.5f, 0.5f, 1.5f, 1.5f).map { it.first to it.second })
        assertEquals(listOf(0 to 0, 1 to 0, 1 to 1, 2 to 1), touched(0.5f, 0.5f, 2.5f, 1.5f).map { it.first to it.second })
        assertEquals(listOf(0 to 0, -1 to 0, -1 to -1, -2 to -1), touched(0.5f, 0.5f, -1.5f, -0.5f).map { it.first to it.second })
        // The shares add up to the whole piece, for any piece.
        val rnd = java.util.Random(7)
        repeat(500) {
            val u0 = rnd.nextFloat() * 20; val v0 = rnd.nextFloat() * 20
            val u1 = rnd.nextFloat() * 20; val v1 = rnd.nextFloat() * 20
            val cells = touched(u0, v0, u1, v1)
            assertEquals(1f, cells.sumOf { it.third.toDouble() }.toFloat(), 1e-3f)
            assertEquals(kotlin.math.floor(u0).toInt() to kotlin.math.floor(v0).toInt(), cells.first().first to cells.first().second)
            assertEquals(kotlin.math.floor(u1).toInt() to kotlin.math.floor(v1).toInt(), cells.last().first to cells.last().second)
            // Each next cell is a neighbour: a line leaves no gap.
            cells.zipWithNext().forEach { (a, b) -> assertTrue("$a $b", abs(a.first - b.first) + abs(a.second - b.second) <= 2) }
            // Every point of the piece lies in a cell touched.
            val set = cells.map { it.first to it.second }.toSet()
            for (j in 0..200) {
                val u = u0 + (u1 - u0) * j / 200; val v = v0 + (v1 - v0) * j / 200
                assertTrue(kotlin.math.floor(u).toInt() to kotlin.math.floor(v).toInt() in set)
            }
        }
    }

    @Test fun theTerrainIsTheAletschArena() {
        assertEquals(1308, t.w)
        // Known heights within a few metres: Bettmeralp, Bettmerhorn, Eggishorn top station, Fiescheralp, Moosfluh.
        for ((lat, lon, z) in listOf(
            Triple(46.3906, 8.0628, 1951f), Triple(46.41036, 8.07714, 2647f), Triple(46.42706, 8.09343, 2869f),
            Triple(46.41331, 8.10349, 2212f), Triple(46.39584, 8.04827, 2333f),
        )) assertEquals("$lat $lon", z, t.z(at(lat, lon)), 12f)
        // The plateau of Bettmeralp is gentle, the north face of the Bettmerhorn is not.
        assertTrue("${t.slopeAt(at(46.3906, 8.0628))}", t.slopeAt(at(46.3906, 8.0628)) < 20)
        val steep = (0 until t.w * t.h).count { t.slopeAt(it) >= 45 }
        assertTrue("$steep", steep > 10_000)
        // The lake is water, the village a village.
        assertTrue(t.has(at(46.39387, 8.06089), Terrain.WATER))     // Bettmersee
        assertTrue(t.has(at(46.3906, 8.0628), Terrain.VILLAGE))
    }

    @Test fun theProtectedAreasAreThere() {
        assertTrue(zones.size >= 10)
        assertTrue(zones.any { it.kind == "Wildruhezone" } && zones.any { it.kind == "Naturschutzgebiet" && it.name == "Aletsch" })
        // Every zone is marked on the terrain where it lies.
        for (z in zones) {
            val r = z.rings.first()
            var hits = 0
            var cells = 0
            for (i in r.indices step 2) {
                // a point just inside: towards the middle of the ring
                val mx = r.filterIndexed { k, _ -> k % 2 == 0 }.average().toFloat()
                val my = r.filterIndexed { k, _ -> k % 2 == 1 }.average().toFloat()
                val x = r[i] + (mx - r[i]) * 0.05f
                val y = r[i + 1] + (my - r[i + 1]) * 0.05f
                val c = t.index(x, y)
                if (c < 0 || !z.contains(x, y)) continue
                cells++
                if (t.has(c, Terrain.PROTECTED)) hits++
            }
            if (cells > 10) assertTrue("${z.label}: $hits of $cells", hits >= cells * 0.8)
        }
    }

    @Test fun fromTheBettmerhornToBettmeralp() {
        val found = plan("BH", "BA", Danger.MODERATE)
        assertTrue("$found", found is FreerideResult.Lines)
        found as FreerideResult.Lines
        assertEquals(3, found.all.size)
        for (l in found.all) {
            assertTrue(l.drop in 600f..720f)
            assertTrue(l.length in 2500f..5000f)
            assertTrue(l.maxSlope <= 35)
            assertKeepsTheRules(l, "BH", "BA", 35)
        }
        // All round the top station the ground is steeper than 35°: the lines leave it on the run, and no other way.
        val s = pts("BH").first()
        val blind = Freeride.plan(t, s.first, s.second, pts("BA"), Danger.MODERATE)
        assertTrue("$blind", blind is FreerideResult.None)
        assertTrue(found.all.all { it.onPiste > 100 && "55" in it.pistes })
    }

    /** The metres of a line on the open runs, away from its ends: where the planner counts them. */
    private fun onRuns(l: FreerideResult.Line, from: String, to: String): Float {
        val ends = pts(to) + pts(from).first()
        var on = 0f
        for (k in 0 until l.xy.size / 2 - 1) Freeride.cells(t, l.xy[2 * k], l.xy[2 * k + 1], l.xy[2 * k + 2], l.xy[2 * k + 3]) { i, m, x, y ->
            if (i in secured && ends.none { hypot(it.first - t.x(i), it.second - t.y(i)) <= 60 }) on += m
            x == x && y == y
        }
        return on
    }

    /** Freeride keeps off the groomed runs where the ground allows: from the Moosfluh to Riederalp it crosses them. */
    @Test fun offThePistes() {
        for ((from, to) in listOf("BH" to "BA", "MF" to "RA", "SB" to "BA")) {
            val l = lines(from, to, Danger.MODERATE).first()
            assertTrue("$from: ${l.onPiste} m of ${l.length} on runs ${l.pistes}", l.onPiste < 0.25f * l.length)
            assertEquals(l.onPiste, onRuns(l, from, to), 0.05f * l.onPiste + 20)
        }
        // Without the runs it would run on them longer: they are the easy ground.
        val s = pts("MF").first()
        val blind = (Freeride.plan(t, s.first, s.second, pts("RA"), Danger.MODERATE) as FreerideResult.Lines).all.first()
        val seeing = lines("MF", "RA", Danger.MODERATE).first()
        assertTrue("${onRuns(blind, "MF", "RA")} ${seeing.onPiste}", onRuns(blind, "MF", "RA") > 1.5f * seeing.onPiste)
    }

    /** Several lines where the ground allows: each keeps the rules, goes its own way and says what sets it apart. */
    @Test fun otherLinesGoTheirOwnWay() {
        val all = lines("MF", "RA", Danger.MODERATE)
        assertTrue("${all.size}", all.size in 2..3)
        all.forEach { assertKeepsTheRules(it, "MF", "RA", 35) }
        assertEquals(all.size, all.map { it.label }.distinct().size)
        assertTrue(all.all { it.label.isNotEmpty() })
        // The second keeps more than 100 m from the first for most of its way.
        val a = all[0]
        val b = all[1]
        val far = (0 until b.xy.size / 2).count { k ->
            (0 until a.xy.size / 2).none { j -> hypot(a.xy[2 * j] - b.xy[2 * k], a.xy[2 * j + 1] - b.xy[2 * k + 1]) < 100 }
        }
        assertTrue("$far of ${b.xy.size / 2}", far >= b.xy.size / 4)
        // Smoothed: rounded corners, not a step from cell to cell, and hardly a sharp turn.
        for (l in all) {
            assertTrue("${l.xy.size / 2} points for ${l.length} m", l.xy.size / 2 <= l.length / 10)
            val sharp = (1 until l.xy.size / 2 - 1).count { k ->
                val a1 = kotlin.math.atan2(l.xy[2 * k + 1] - l.xy[2 * k - 1], l.xy[2 * k] - l.xy[2 * k - 2])
                val a2 = kotlin.math.atan2(l.xy[2 * k + 3] - l.xy[2 * k + 1], l.xy[2 * k + 2] - l.xy[2 * k])
                val d = abs(Math.toDegrees((a2 - a1).toDouble())).let { if (it > 180) 360 - it else it }
                d > 30
            }
            assertTrue("$sharp sharp turns of ${l.xy.size / 2}", sharp <= l.xy.size / 20)
        }
    }

    @Test fun stricterWhenTheDangerIsHigher() {
        val moderate = lines("MF", "RA", Danger.MODERATE)[0]
        assertTrue(moderate.maxSlope <= 35)
        // At level 3 the slopes beside the runs are too steep: the lines keep under 30° and take the runs for longer.
        val considerable = lines("MF", "RA", Danger.CONSIDERABLE)
        considerable.forEach { assertKeepsTheRules(it, "MF", "RA", 30) }
        assertTrue(considerable[0].maxSlope <= 30 && considerable[0].onPiste > moderate.onPiste)
        // From the Bettmerhorn at level 3 the line keeps under 30° and goes round: longer than at level 2.
        val bh2 = lines("BH", "BA", Danger.MODERATE)[0]
        val bh3 = lines("BH", "BA", Danger.CONSIDERABLE)
        bh3.forEach { assertKeepsTheRules(it, "BH", "BA", 30) }
        assertTrue(bh3[0].maxSlope <= 30 && bh3[0].over35 == 0f && bh3[0].length > bh2.length)
        val high = plan("BH", "BA", Danger.HIGH)
        assertTrue(high is FreerideResult.None && "4 und 5" in high.why)
    }

    /**
     * Closed runs (after hours all of them) are closed to everyone: a line crosses one only where it must and never follows
     * it, and says so; where only a closed run leads down, there is no line.
     */
    @Test fun closedRunsAreOnlyCrossed() {
        val closed = tracks.map { Freeride.Track(it.ref, it.xy, false) }
        fun plan(from: String, to: String, d: Danger, tr: List<Freeride.Track>): FreerideResult {
            val s = pts(from).first()
            return Freeride.plan(t, s.first, s.second, pts(to), d, tr)
        }
        val night = plan("MF", "RA", Danger.MODERATE, closed) as FreerideResult.Lines
        for (l in night.all) {
            assertKeepsTheRules(l, "MF", "RA", 35, runs = emptySet())
            assertTrue("${l.closedStretch}", l.closedStretch <= 60f)
            assertEquals(0f, l.onPiste, 0f)
        }
        // By day the same line may run on open runs; at night it crosses them at most.
        val day = lines("MF", "RA", Danger.MODERATE).first()
        assertTrue(day.onPiste > 0f && night.all.first().onClosed < day.onPiste)
        // From the Eggishorn to the Flesch only run 70 leads down past the steep ground: closed, there is no line.
        val eggishorn = plan("EH", "FL", Danger.MODERATE, closed)
        assertTrue("$eggishorn", eggishorn is FreerideResult.None)
        // Lines that cross a closed run name it.
        val crossing = night.all.filter { it.onClosed > 0f }
        assertTrue(crossing.isNotEmpty() && crossing.all { it.closedPistes.isNotEmpty() })
    }

    /** Every line, from every top station to the villages below, at every level the app plans for, keeps the rules. */
    @Test fun everyLineKeepsTheRules() {
        var lines = 0
        for (d in listOf(Danger.LOW, Danger.MODERATE, Danger.CONSIDERABLE))
            for ((from, to) in listOf(
                "BH" to "BA", "BH" to "FA", "MF" to "RA", "MF" to "BA", "HF" to "RA", "SB" to "BA",
                "EH" to "FA", "EH" to "HM", "FA" to "FI", "FA" to "LA", "LO" to "FA",
            )) {
                val r = plan(from, to, d)
                if (r is FreerideResult.Lines) r.all.forEach { assertKeepsTheRules(it, from, to, d.maxSlope!!); lines++ }
            }
        assertTrue("$lines", lines >= 60)
    }

    /**
     * From Riederalp down to Mörel the ground above Ried-Mörel is 38° within 20 m of every way: at level 2 no line, but
     * how steep it gets and where, and that level 1 would give one; at level 1 the line.
     */
    @Test fun tooSteepSaysHowSteepAndWhere() {
        val r = plan("RA", "MO", Danger.MODERATE)
        assertTrue("$r", r is FreerideResult.None)
        r as FreerideResult.None
        assertTrue("${r.cruxSlope}", r.cruxSlope in 36..40)
        assertTrue(r.why, "${r.cruxSlope}°" in r.why && "35°" in r.why && "Stufe 1" in r.why)
        // The steep point lies on the way down, below Riederalp and above Mörel, and is that steep there or within 20 m.
        val i = t.index(r.cruxX, r.cruxY)
        assertTrue(t.z(i) < t.z(t.index(pts("RA").first().first, pts("RA").first().second)) && t.z(i) > 800)
        assertEquals(r.cruxSlope, maxOf(t.slopeAt(i), t.nearAt(i)))
        // At level 3 the same; at level 1 a line, no steeper than 40°.
        val three = plan("RA", "MO", Danger.CONSIDERABLE) as FreerideResult.None
        assertTrue(three.why, "30°" in three.why && "Stufe 1" in three.why)
        lines("RA", "MO", Danger.LOW).forEach { assertKeepsTheRules(it, "RA", "MO", 40) }
        // Steeper than any level allows: said so.
        val s = pts("BH").first()
        val none = Freeride.plan(t, s.first, s.second, pts("BA"), Danger.MODERATE)
        assertTrue("$none", none is FreerideResult.None && ("Stufe" in none.why || "jeder" in none.why))
    }

    @Test fun onlyDownhillAndNotFromProtectedGround() {
        val up = plan("BA", "BH", Danger.MODERATE)
        assertTrue(up is FreerideResult.None && "nicht tiefer" in up.why)
        val inside = zones.first { it.name == "Aletsch" }.rings.first().let { r ->
            // a point well inside the reserve
            val mx = r.filterIndexed { k, _ -> k % 2 == 0 }.average().toFloat()
            val my = r.filterIndexed { k, _ -> k % 2 == 1 }.average().toFloat()
            (0 until r.size / 2).asSequence().map { k -> r[2 * k] + (mx - r[2 * k]) * 0.3f to r[2 * k + 1] + (my - r[2 * k + 1]) * 0.3f }
                .first { (x, y) -> t.index(x, y) >= 0 && t.has(t.index(x, y), Terrain.PROTECTED) && t.slopeAt(t.index(x, y)) <= 35 }
        }
        val r = Freeride.plan(t, inside.first, inside.second, pts("RA"), Danger.MODERATE, tracks) { x, y -> Zone.at(zones, x, y)?.label }
        assertTrue("$r", r is FreerideResult.None && "Schutzgebiet" in r.why)
    }

    @Test fun quickEnough() {
        fun ms(block: () -> Unit): Long { val t0 = System.nanoTime(); block(); return (System.nanoTime() - t0) / 1_000_000 }
        val lines = ms { for ((a, b) in listOf("BH" to "BA", "MF" to "RA", "EH" to "FA", "FA" to "FI", "BH" to "FA")) plan(a, b, Danger.MODERATE) }
        assertTrue("$lines ms", lines < 5000)
        // Without a line it looks for the least steepness that gives one, halving: a few more searches.
        val none = ms { plan("RA", "MO", Danger.CONSIDERABLE) }
        println("TIMING lines=$lines none=$none")
        assertTrue("$none ms", none < 2000)
    }
}
