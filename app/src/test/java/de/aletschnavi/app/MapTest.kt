package de.aletschnavi.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import de.aletschnavi.app.data.FoodData
import de.aletschnavi.app.data.SkiData
import de.aletschnavi.app.data.Snapshot
import de.aletschnavi.app.data.StatusParser
import de.aletschnavi.app.map.BaseMap
import de.aletschnavi.app.map.Live
import de.aletschnavi.app.map.Pick
import de.aletschnavi.app.map.Proj
import de.aletschnavi.app.map.Terrain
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

/**
 * The map: its ground, the runs and lifts in the state of the report of 18 December 2026, the exact lines of the network,
 * the route, and taps.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MapTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private val base by lazy { BaseMap.load(ctx) }
    private val osm by lazy { SkiData.load(ctx) }
    private val terrain by lazy { Terrain.load(ctx)!! }
    private val status = StatusParser.read(javaClass.getResource("/winter.html")!!.readText())

    /** LV95 metres (swisstopo's approximate formulas, about 1 m), to check the metres of the map. */
    private fun lv95(p: LatLon): Pair<Double, Double> {
        val phi = (p.lat * 3600 - 169028.66) / 10000
        val lam = (p.lon * 3600 - 26782.5) / 10000
        val e = 2600072.37 + 211455.93 * lam - 10938.51 * lam * phi - 0.36 * lam * phi * phi - 44.54 * lam * lam * lam
        val n = 1200147.07 + 308807.95 * phi + 3745.25 * lam * lam + 76.63 * phi * phi - 194.56 * lam * lam * phi + 119.79 * phi * phi * phi
        return e to n
    }

    private fun height(p: LatLon) = terrain.z(terrain.index(Proj.x(p), Proj.y(p)))

    private fun metres(a: LatLon, b: LatLon) = de.aletschnavi.app.nav.Geo.distance(a, b)

    @Test fun theGroundIsThere() {
        assertTrue(base.areas.getValue("forest").size > 200)
        assertTrue(base.areas.getValue("water").size > 20)
        assertTrue(base.areas.getValue("building").size > 4000)
        assertTrue(base.lines.getValue("rail").size > 20)
        val b = base.box
        for (layer in base.areas.values + base.lines.values) for (r in layer) {
            assertTrue(r.size >= 4 && r.size % 2 == 0)
            // Ways crossing the edge are whole; each has a part on the map.
            assertTrue((r.indices step 2).any { i -> r[i] in b[0] - 500..b[2] + 500 && r[i + 1] in b[1] - 500..b[3] + 500 })
        }
        assertTrue(base.labels.any { it.text == "Eggishorn" && it.kind == "peak" && it.ele == 2926 })
        for (v in listOf("Fiesch", "Mörel", "Riederalp", "Bettmeralp", "Lax")) assertTrue(v, base.labels.any { it.text == v && it.kind == "village" })
        // The whole box has its ground, the valley of Mörel and Fiesch in the east too: houses near both stations.
        for (key in listOf("MO", "FI", "LA", "BT")) {
            val q = Network.BY_KEY.getValue(key).points.last()
            val near = base.areas.getValue("building").count { r -> hypot(r[0] - Proj.x(q), r[1] - Proj.y(q)) < 400 }
            assertTrue("$key $near", near > 5)
        }
    }

    @Test fun metresOnTheMap() {
        val p = LatLon(46.3906, 8.0628)
        val back = Proj.latLon(Proj.x(p), Proj.y(p))
        assertTrue(abs(back.lat - p.lat) < 1e-6 && abs(back.lon - p.lon) < 1e-6)
        // A kilometre east and north, as the map counts: y grows to the south.
        assertEquals(1000f, Proj.x(8.0628 + 1000 / Proj.KX) - Proj.x(8.0628), 0.5f)
        assertEquals(-1000f, Proj.y(46.3906 + 1000 / Proj.KY) - Proj.y(46.3906), 0.5f)
        // The metres of the map are true metres: across the whole map within 0.15 %, against LV95 of swisstopo.
        val pairs = listOf(LatLon(46.35667, 8.04589) to LatLon(46.42709, 8.09344), LatLon(46.37477, 8.01554) to LatLon(46.40600, 8.13407),
            LatLon(46.345, 7.985) to LatLon(46.445, 8.155))
        for ((a, b) in pairs) {
            val (ea, na) = lv95(a)
            val (eb, nb) = lv95(b)
            val truth = hypot(ea - eb, na - nb)
            val map = hypot((Proj.x(a) - Proj.x(b)).toDouble(), (Proj.y(a) - Proj.y(b)).toDouble())
            assertEquals("$a $b", 0.0, (map - truth) / truth, 0.0015)
        }
    }

    @Test fun stationsLieWhereTheOfficialDataHasThem() {
        // Stations of the federal register of cable cars and stops (BAV) and of swissTLM3D: each place has its point there.
        val official = mapOf(
            "BH" to LatLon(46.41029, 8.07715), "MF" to LatLon(46.39584, 8.04831), "BS" to LatLon(46.39008, 8.04493), "SO" to LatLon(46.38799, 8.05043),
            "HF" to LatLon(46.38614, 8.02784), "RF" to LatLon(46.37477, 8.01554), "SB" to LatLon(46.40368, 8.07922), "WB" to LatLon(46.39693, 8.07897),
            "EH" to LatLon(46.42709, 8.09344), "FL" to LatLon(46.42133, 8.09043), "HM" to LatLon(46.41544, 8.11926), "GR" to LatLon(46.36703, 8.03971),
            "RM" to LatLon(46.36024, 8.03458), "BD" to LatLon(46.37510, 8.06807), "TA" to LatLon(46.42375, 8.09922), "LO" to LatLon(46.40882, 8.09254),
            "FA" to LatLon(46.41328, 8.10367), "FI" to LatLon(46.40604, 8.13386), "MO" to LatLon(46.35620, 8.04727), "LA" to LatLon(46.38688, 8.11701),
            "BT" to LatLon(46.37117, 8.07656), "BA" to LatLon(46.38611, 8.05794), "RA" to LatLon(46.37796, 8.03325),
        )
        for ((key, q) in official) assertTrue(key, Network.BY_KEY.getValue(key).points.minOf { metres(it, q) } < 25)
        // The lifts end at their stations.
        for (e in Network.EDGES.filter { it.kind == Kind.LIFT }) {
            val line = e.groups[0].mapNotNull { osm.lifts[it]?.between(e.a, e.b) }.firstOrNull()
            assertTrue(e.key, line != null)
            assertTrue(e.key, Network.BY_KEY.getValue(e.a).points.minOf { metres(it, line!!.first()) } < 30)
            assertTrue(e.key, Network.BY_KEY.getValue(e.b).points.minOf { metres(it, line!!.last()) } < 30)
        }
    }

    @Test fun everyWayOfTheNetworkHasItsExactLine() {
        for (e in Network.EDGES) {
            if (e.kind == Kind.LIFT) continue
            val ways = osm.ways[e.key]
            assertTrue(e.key, !ways.isNullOrEmpty())
            for (v in ways!!) {
                val line = v.points
                // From a point of its start to a point of its end, with no jump.
                assertTrue(e.key, Network.BY_KEY.getValue(e.a).points.minOf { metres(it, line.first()) } < 150)
                assertTrue(e.key, Network.BY_KEY.getValue(e.b).points.minOf { metres(it, line.last()) } < 150)
                line.zipWithNext().forEach { (a, b) -> assertTrue("${e.key} jumps", metres(a, b) < 600) }
                when (e.kind) {
                    // A run goes down, and each choice of pistes is one of the run's.
                    Kind.RUN -> {
                        assertTrue("${e.key} ${v.refs}", height(line.first()) > height(line.last()) + 15)
                        assertEquals(e.key, e.groups.size, v.refs.size)
                        v.refs.forEachIndexed { i, r -> assertTrue("${e.key} $r", r in e.groups[i]) }
                    }
                    Kind.WALK -> assertTrue(e.key, line.size > 20)
                    Kind.TRAIN -> assertTrue(e.key, line.size > 15)
                    else -> {}
                }
            }
        }
        // Each choice of open pistes of a run has its own line: one for each of the runs from Hohbalm to Bettmeralp.
        val hb = osm.ways.getValue("55,55a,55b,56/45a,45b,46,46a HB>BA")
        assertTrue(hb.map { it.points }.distinct().size >= 4)
    }

    @Test fun everyLiftOfTheNavigationIsOnTheMap() {
        val codes = Network.EDGES.filter { it.kind == Kind.LIFT }.flatMap { it.groups.flatten() }.toSet()
        assertEquals(emptySet<String>(), codes.filter { osm.lifts[it] == null }.toSet())
        // All lifts of the report have their line.
        assertEquals(emptySet<String>(), status.lifts.map { it.id }.filter { osm.lifts[it] == null }.toSet())
        val lifts = Live.lifts(osm, status, 630, 5)
        assertTrue(lifts.first { it.code == "M" }.open)       // 9:00 to 16:00
        assertTrue(!lifts.first { it.code == "X" }.open)      // closed that day
        assertTrue(!Live.lifts(osm, status, 1000, 5).first { it.code == "M" }.open)   // after 16:00
        // The Blausee chairlift and the Moosfluh gondola stop on the way, the Greich cable car too.
        for (code in listOf("I1", "E", "A3")) assertEquals(code, 3, lifts.first { it.code == code }.stations.size)
    }

    @Test fun runsHaveTheirLevelAndState() {
        val pistes = Live.pistes(osm, status)
        val numbered = pistes.filter { it.ref.isNotEmpty() }
        assertTrue("${numbered.count { !it.known }} of ${numbered.size} unknown: ${numbered.filter { !it.known }.map { it.ref }}", numbered.filter { it.known }.size >= numbered.size * 0.9)
        pistes.filter { it.ref == "41" }.forEach { assertTrue(it.open); assertEquals("blau", it.level) }
        pistes.filter { it.ref == "13" }.forEach { assertTrue(!it.open); assertEquals("rot", it.level) }
        // Without a report nothing is known, and nothing shows as closed.
        assertTrue(Live.pistes(osm, null).all { !it.known && it.open })
        // A number without its letter stands for all its parts.
        assertEquals(setOf("45a", "45b").intersect(status.slopes.map { it.id }.toSet()), Live.slopesFor("45", status.slopes.filter { it.id != "45" }).map { it.id }.toSet().intersect(setOf("45a", "45b")))
        // Links between pistes have a level, and are open where they join an open piste.
        val links = pistes.filter { it.ref.isEmpty() }
        assertTrue("${links.count { it.level == null }} links of no level", links.isNotEmpty() && links.all { it.level != null })
        assertTrue(links.any { it.open } && links.any { !it.open })
    }

    @Test fun liftCodesSitOnTheirLineBetweenStations() {
        // A lift that bends at its middle station (I1 through Scheene Bodu) has its code on the line, not beside it.
        for (l in Live.lifts(osm, status, 630, 5)) {
            val sec = l.longestSection()
            var len = 0.0
            for (k in 0 until sec.size / 2 - 1) len += Math.hypot((sec[2 * k + 2] - sec[2 * k]).toDouble(), (sec[2 * k + 3] - sec[2 * k + 1]).toDouble())
            var d = 0.0
            var mid: Pair<Float, Float>? = null
            for (k in 0 until sec.size / 2 - 1) {
                val seg = Math.hypot((sec[2 * k + 2] - sec[2 * k]).toDouble(), (sec[2 * k + 3] - sec[2 * k + 1]).toDouble())
                if (mid == null && d + seg >= len / 2 && seg > 0) {
                    val t = ((len / 2 - d) / seg).toFloat()
                    mid = (sec[2 * k] + t * (sec[2 * k + 2] - sec[2 * k])) to (sec[2 * k + 1] + t * (sec[2 * k + 3] - sec[2 * k + 1]))
                }
                d += seg
            }
            val (mx, my) = mid ?: continue
            assertTrue("${l.code} code off its line", Live.toLine(mx, my, l.xy) < 1f)
            for (st in l.stations) {
                val far = Math.hypot((mx - l.xy[2 * st]).toDouble(), (my - l.xy[2 * st + 1]).toDouble())
                assertTrue("${l.code} code on a station ($far m)", far > 0.2 * len)
            }
        }
        val i1 = Live.lifts(osm, status, 630, 5).first { it.code == "I1" }
        assertEquals(3, i1.stations.size)
    }

    @Test fun aTapFindsWhatIsThere() {
        val lifts = Live.lifts(osm, status, 630, 5)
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
        // A meeting point of runs is no station to tap.
        val aj = Network.BY_KEY.getValue("AJ").points.first()
        assertTrue(Live.pick(Proj.x(aj), Proj.y(aj), 30f, null, emptyList(), lifts, pistes) !is Pick.OfPlace)
        // Far from everything: nothing.
        assertEquals(null, Live.pick(Proj.x(8.00), Proj.y(46.44), 30f, null, foods, lifts, pistes))
    }

    @Test fun theRouteFollowsLiftsRunsWalksAndTheRailway() {
        val snap = Snapshot(status, System.currentTimeMillis())
        val ui = buildUi(snap, 630, Query(start = "RA", goal = "FA", means = Means.entries.toSet()), osm)
        val route = ui.plan as Plan.Route
        val lines = Live.route(route, osm)
        assertEquals(route.steps.size, lines.size)
        // The train runs along the rails: many short pieces, not one straight line through the mountain.
        val train = route.steps.indexOfFirst { it.edge.kind == Kind.TRAIN }
        assertTrue(train >= 0)
        assertTrue(lines[train].xy.size > 30)
        // Each piece begins where the one before ended, or at another station of the same place.
        for (i in 1 until route.steps.size) {
            val end = lines[i - 1].xy.let { it[it.size - 2] to it[it.size - 1] }
            val start = lines[i].xy[0] to lines[i].xy[1]
            val place = Network.BY_KEY.getValue(route.steps[i].edge.a).points.map { Proj.x(it) to Proj.y(it) }
            assertTrue(place.any { hypot(it.first - end.first, it.second - end.second) < 150 } && place.any { hypot(it.first - start.first, it.second - start.second) < 150 })
        }
        val stops = Live.stops(route, osm)
        assertEquals(route.steps.size + 1, stops.size)
        assertEquals("RA", stops.first().first)
        assertEquals("FA", stops.last().first)
        // On skis from the Bettmerhorn to Bettmeralp: the line keeps to the open pistes of the report.
        val down = buildUi(snap, 630, Query(start = "BH", goal = "BA"), osm).plan as Plan.Route
        for (s in down.steps.filter { it.edge.kind == Kind.RUN }) {
            val v = osm.ways.getValue(s.edge.key).first { w -> w.points == osm.line(s.edge, s.slopes.map { g -> g.map { it.id } }) }
            v.refs.forEachIndexed { g, r -> assertTrue("${s.edge.key} $r", s.slopes[g].any { it.id == r }) }
        }
    }
}
