package de.aletschnavi.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import de.aletschnavi.app.map.Danger
import de.aletschnavi.app.map.Freeride
import de.aletschnavi.app.map.FreerideResult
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
    private fun plan(from: String, to: String, d: Danger): FreerideResult {
        val s = pts(from).first()
        return Freeride.plan(t, s.first, s.second, pts(to), d) { x, y -> Zone.at(zones, x, y)?.label }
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
        val r = plan("BH", "BA", Danger.MODERATE)
        assertTrue("$r", r is FreerideResult.Line)
        r as FreerideResult.Line
        assertTrue(r.drop in 600f..720f)
        assertTrue(r.length in 2000f..8000f)
        assertTrue(r.maxSlope <= 35)
        val s = pts("BH").first()
        val goal = pts("BA")
        var prev: Int? = null
        for (k in r.slopes.indices) {
            val x = r.xy[2 * k]
            val y = r.xy[2 * k + 1]
            val i = t.index(x, y)
            assertTrue(!t.has(i, Terrain.PROTECTED) && !t.has(i, Terrain.WATER))
            assertTrue(t.slopeAt(i) <= 35)
            // Away from the start and the goal: no houses, and nothing steeper than 35° within 20 m.
            val farFromEnds = hypot(x - s.first, y - s.second) > 60 && goal.all { hypot(x - it.first, y - it.second) > 60 }
            if (farFromEnds) assertTrue(!t.has(i, Terrain.BUILDING) && t.nearAt(i) <= 35)
            // Downhill all the way, but for a metre of momentum and half a metre of the grid.
            prev?.let { p -> assertTrue("${t.z(i)} after ${t.z(p)}", t.z(i) <= t.z(p) + 1.5f) }
            prev = i
        }
        assertTrue(goal.any { hypot(r.xy[r.xy.size - 2] - it.first, r.xy[r.xy.size - 1] - it.second) <= 30 })
    }

    @Test fun stricterWhenTheDangerIsHigher() {
        val moderate = plan("MF", "RA", Danger.MODERATE) as FreerideResult.Line
        assertTrue(moderate.maxSlope <= 35)
        val considerable = plan("MF", "RA", Danger.CONSIDERABLE)
        assertTrue("$considerable", considerable is FreerideResult.None && "35°" in considerable.why)
        // From the Bettmerhorn at level 3 the line keeps under 30° and goes round: longer than at level 2.
        val bh2 = plan("BH", "BA", Danger.MODERATE) as FreerideResult.Line
        val bh3 = plan("BH", "BA", Danger.CONSIDERABLE) as FreerideResult.Line
        assertTrue(bh3.maxSlope <= 30 && bh3.over30 == 0f && bh3.length > bh2.length)
        val high = plan("BH", "BA", Danger.HIGH)
        assertTrue(high is FreerideResult.None && "4 und 5" in high.why)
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
        val r = Freeride.plan(t, inside.first, inside.second, pts("RA"), Danger.MODERATE) { x, y -> Zone.at(zones, x, y)?.label }
        assertTrue("$r", r is FreerideResult.None && "Schutzgebiet" in r.why)
    }

    @Test fun quickEnough() {
        val start = System.nanoTime()
        for ((a, b) in listOf("BH" to "BA", "MF" to "RA", "EH" to "FA", "FA" to "FI", "BH" to "FA")) plan(a, b, Danger.MODERATE)
        val ms = (System.nanoTime() - start) / 1_000_000
        assertTrue("$ms ms", ms < 5000)
        assertTrue(abs(0) == 0)
    }
}
