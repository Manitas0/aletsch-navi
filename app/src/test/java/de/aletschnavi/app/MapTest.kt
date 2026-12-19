package de.aletschnavi.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import de.aletschnavi.app.data.FoodData
import de.aletschnavi.app.data.OsmData
import de.aletschnavi.app.data.Snapshot
import de.aletschnavi.app.data.StatusParser
import de.aletschnavi.app.map.BaseMap
import de.aletschnavi.app.map.Live
import de.aletschnavi.app.map.Pick
import de.aletschnavi.app.map.Proj
import de.aletschnavi.app.nav.Kind
import de.aletschnavi.app.nav.LatLon
import de.aletschnavi.app.nav.Means
import de.aletschnavi.app.nav.Network
import de.aletschnavi.app.nav.Plan
import de.aletschnavi.app.ui.Query
import de.aletschnavi.app.ui.buildUi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs
import kotlin.math.hypot

/** The map: its ground, the runs and lifts in the state of the report of 18 December 2026, the route, and taps. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MapTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private val base by lazy { BaseMap.load(ctx) }
    private val osm by lazy { OsmData.load(ctx) }
    private val status = StatusParser.read(javaClass.getResource("/winter.html")!!.readText())

    @Test fun theGroundIsThere() {
        assertTrue(base.areas.getValue("forest").size > 100)
        assertTrue(base.areas.getValue("water").size > 10)
        assertTrue(base.areas.getValue("building").size > 1000)
        assertTrue(base.lines.getValue("rail").size > 10)
        val b = base.box
        for (layer in base.areas.values + base.lines.values) for (r in layer) {
            assertTrue(r.size >= 4 && r.size % 2 == 0)
            // Ways crossing the edge are whole; each has a part on the map.
            assertTrue((r.indices step 2).any { i -> r[i] in b[0] - 500..b[2] + 500 && r[i + 1] in b[1] - 500..b[3] + 500 })
        }
        assertTrue(base.labels.any { it.text == "Eggishorn" && it.kind == "peak" && it.ele == 2926 })
        assertTrue(base.labels.any { it.text == "Fiesch" && it.kind == "village" })
    }

    @Test fun metresOnTheMap() {
        val p = LatLon(46.3906, 8.0628)
        val back = Proj.latLon(Proj.x(p), Proj.y(p))
        assertTrue(abs(back.lat - p.lat) < 1e-6 && abs(back.lon - p.lon) < 1e-6)
        // A kilometre east and north, as the map counts: y grows to the south.
        assertEquals(1000f, Proj.x(8.0628 + 1000 / Proj.KX) - Proj.x(8.0628), 0.5f)
        assertEquals(-1000f, Proj.y(46.3906 + 1000 / Proj.KY) - Proj.y(46.3906), 0.5f)
    }

    @Test fun everyLiftOfTheNavigationIsOnTheMap() {
        val codes = Network.EDGES.filter { it.kind == Kind.LIFT }.flatMap { it.groups.flatten() }.toSet()
        assertEquals(emptySet<String>(), codes.filter { Live.liftLine(osm, it) == null }.toSet())
        val lifts = Live.lifts(osm, status, 630)
        assertTrue(lifts.first { it.code == "M" }.open)       // 9:00 to 16:00
        assertTrue(!lifts.first { it.code == "X" }.open)      // closed that day
        assertTrue(!Live.lifts(osm, status, 1000).first { it.code == "M" }.open)   // after 16:00
    }

    @Test fun runsHaveTheirLevelAndState() {
        val pistes = Live.pistes(osm, status)
        assertTrue(pistes.filter { it.known }.size >= pistes.size * 0.9)
        pistes.filter { it.ref == "41" }.forEach { assertTrue(it.open); assertEquals("blau", it.level) }
        pistes.filter { it.ref == "13" }.forEach { assertTrue(!it.open); assertEquals("rot", it.level) }
        // Without a report nothing is known, and nothing shows as closed.
        assertTrue(Live.pistes(osm, null).all { !it.known && it.open })
        // A number without its letter stands for all its parts.
        assertEquals(setOf("45a", "45b").intersect(status.slopes.map { it.id }.toSet()), Live.slopesFor("45", status.slopes.filter { it.id != "45" }).map { it.id }.toSet().intersect(setOf("45a", "45b")))
    }

    @Test fun aTapFindsWhatIsThere() {
        val lifts = Live.lifts(osm, status, 630)
        val pistes = Live.pistes(osm, status)
        val foods = FoodData.load(ctx, Network::name)
        val bh = Network.BY_KEY.getValue("BH").points.first()
        assertEquals(Pick.OfPlace(Network.BY_KEY.getValue("BH")), Live.pick(Proj.x(bh), Proj.y(bh), 30f, null, emptyList(), lifts, pistes))
        val m = lifts.first { it.code == "M" }
        val mid = (m.ax + m.bx) / 2 to (m.ay + m.by) / 2
        assertEquals(Pick.OfLift(m), Live.pick(mid.first, mid.second, 30f, null, emptyList(), lifts, pistes))
        assertEquals(Pick.OfMe, Live.pick(mid.first, mid.second, 30f, mid, emptyList(), lifts, pistes))
        val f = foods.first { it.name == "Bergrestaurant Bettmerhorn" }
        assertEquals(Pick.OfFood(f), Live.pick(Proj.x(f.lon), Proj.y(f.lat), 20f, null, foods, lifts, pistes))
        // On a run, away from stations and lifts.
        val run = pistes.first { it.ref == "47" }
        val i = run.xy.size / 4 * 2
        val hit = Live.pick(run.xy[i], run.xy[i + 1], 15f, null, emptyList(), lifts, pistes)
        assertTrue("$hit", hit is Pick.OfPiste && (hit.piste.ref == "47" || Live.toLine(run.xy[i], run.xy[i + 1], hit.piste.xy) < 1f))
        // Far from everything: nothing.
        assertEquals(null, Live.pick(Proj.x(8.00), Proj.y(46.44), 30f, null, foods, lifts, pistes))
    }

    @Test fun theRouteFollowsLiftsRunsAndTheRailway() {
        val snap = Snapshot(status, System.currentTimeMillis())
        val ui = buildUi(snap, 630, Query(start = "RA", goal = "FA", means = Means.entries.toSet()), osm)
        val route = ui.plan as Plan.Route
        val lines = Live.route(route, osm, Live.pistes(osm, status), base.lines.getValue("rail"))
        assertTrue(lines.isNotEmpty())
        // The train runs along the rails: many short pieces, not one straight line through the mountain.
        val trainSteps = route.steps.count { it.edge.kind == Kind.TRAIN }
        assertTrue(trainSteps > 0)
        assertTrue(lines.size > route.steps.size + 5)
        // All of it near the ski area, from Riederalp to the Fiescheralp.
        val pts = lines.flatMap { l -> (l.xy.indices step 2).map { l.xy[it] to l.xy[it + 1] } }
        val ra = Network.BY_KEY.getValue("RA").points.map { Proj.x(it) to Proj.y(it) }
        val fa = Network.BY_KEY.getValue("FA").points.map { Proj.x(it) to Proj.y(it) }
        assertTrue(pts.any { p -> ra.any { hypot(p.first - it.first, p.second - it.second) < 300 } })
        assertTrue(pts.any { p -> fa.any { hypot(p.first - it.first, p.second - it.second) < 300 } })
        val stops = Live.stops(route)
        assertEquals(route.steps.size + 1, stops.size)
        assertEquals("RA", stops.first().first)
        assertEquals("FA", stops.last().first)
    }
}
