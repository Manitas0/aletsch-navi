package de.aletschnavi.app

import androidx.test.core.app.ApplicationProvider
import de.aletschnavi.app.data.SkiData
import de.aletschnavi.app.data.Snapshot
import de.aletschnavi.app.data.StatusParser
import de.aletschnavi.app.nav.Geo
import de.aletschnavi.app.nav.LatLon
import de.aletschnavi.app.nav.Motion
import de.aletschnavi.app.nav.Kind
import de.aletschnavi.app.nav.Network
import de.aletschnavi.app.nav.Options
import de.aletschnavi.app.nav.Plan
import de.aletschnavi.app.nav.Planner
import de.aletschnavi.app.nav.Ski
import de.aletschnavi.app.nav.Where
import de.aletschnavi.app.ui.Query
import de.aletschnavi.app.ui.buildUi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Where the phone is (lift, piste, place) and what the screen makes of it, with the report of 18 December 2026. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NavigationTest {
    private val html = javaClass.getResource("/winter.html")!!.readText()
    private val status = StatusParser.read(html)
    private val snap = Snapshot(status, System.currentTimeMillis())
    private val osm by lazy { SkiData.load(ApplicationProvider.getApplicationContext()) }
    private fun locate(p: LatLon, m: Motion? = null) = Geo.locate(p, osm, m)

    private val midM = LatLon(46.40131, 8.07075)   // halfway up lift M, Bettmeralp – Bettmerhorn, which runs at 26°
    private val midH3 = LatLon(46.37882, 8.06756)  // halfway along the cable car H3, Betten Talstation – Bettmeralp, at 318.6°

    @Test fun ridingUpALift() {
        val w = locate(midM, Motion(4.5, 26.0))
        assertTrue("$w", w is Where.OnLift)
        w as Where.OnLift
        assertEquals("M", w.code)
        assertEquals("BA" to "BH", w.edge.a to w.edge.b)
        assertTrue("${w.minutesLeft}", w.minutesLeft in 5..7)   // half of 12 minutes
    }

    @Test fun beneathALiftWithoutMovingIsNoRide() {
        assertTrue(locate(midM) !is Where.OnLift)
        assertTrue(locate(midM, Motion(0.5, 26.0)) !is Where.OnLift)   // standing
        assertTrue(locate(midM, Motion(4.5, 116.0)) !is Where.OnLift)  // across the line
    }

    @Test fun ridingDownACableCar() {
        val w = locate(midH3, Motion(6.0, 138.6))
        assertTrue("$w", w is Where.OnLift)
        assertEquals("BA" to "BT", (w as Where.OnLift).edge.a to w.edge.b)
    }

    @Test fun skiingDownAPiste() {
        val w = locate(LatLon(46.40454, 8.07635), Motion(8.0, 200.0))
        assertTrue("$w", w is Where.OnPiste)
        assertEquals("56", (w as Where.OnPiste).ref)
        assertEquals("BA", w.edge.b)
    }

    /** The time left counts the whole run, not the piece of it that OpenStreetMap drew: high up more than low down. */
    @Test fun timeLeftOnAPisteFollowsTheWholeRun() {
        // On the Derby (56), 180 m below the Hohbalm where it begins, and near its end.
        val high = locate(LatLon(46.40610, 8.07718)) as Where.OnPiste
        val low = locate(LatLon(46.39951, 8.07401)) as Where.OnPiste
        assertTrue("${high.minutesLeft} > ${low.minutesLeft}", high.minutesLeft > low.minutesLeft)
        assertTrue(high.minutesLeft <= high.edge.min)
        assertEquals("56", high.ref)
        assertEquals("HB" to "BA", high.edge.a to high.edge.b)
    }

    @Test fun atAMeetingPointOfRunsOnlyRightThere() {
        // The Hohbalm, where the runs from the Bettmerhorn part: there within 40 m, else on the run.
        assertEquals("HB", (locate(LatLon(46.40756, 8.07828)) as Where.AtPlace).place.key)
        assertTrue(locate(LatLon(46.40610, 8.07718)) is Where.OnPiste)
    }

    @Test fun nearAStationAndFarAway() {
        assertTrue(locate(LatLon(46.37788, 8.03329)) is Where.AtPlace)
        assertTrue(locate(LatLon(46.94809, 7.44744)) is Where.Far)   // Bern
    }

    @Test fun onALiftTheRouteGoesOnFromItsTop() {
        val ui = buildUi(snap, 630, Query(goal = "BA"), osm, gps = true, here = midM, accuracy = 5f, motion = Motion(4.5, 26.0))
        assertEquals("BH", ui.startKey)
        assertTrue(ui.startNote!!, ui.startNote!!.startsWith("Im Lift M Richtung Bettmerhorn"))
        val route = ui.plan as Plan.Route
        assertEquals("BH", route.steps.first().edge.a)
    }

    @Test fun aDepartureInThePastMeansNow() {
        val ui = buildUi(snap, 700, Query(goal = "BH", start = "RA", departAt = 600), osm)
        assertNull(ui.departAt)
        assertEquals(700, ui.startAt)
        val ahead = buildUi(snap, 700, Query(goal = "BH", start = "RA", departAt = 720), osm)
        assertEquals(720, ahead.departAt)
        assertEquals(720, ahead.startAt)
    }

    @Test fun theApproximateLocationIsNoStart() {
        val ui = buildUi(snap, 630, Query(goal = "BH"), osm, gps = true, precise = false, here = midM, accuracy = 2000f)
        assertNull(ui.startKey)
        assertNull(ui.plan)
        assertTrue(ui.roughOnly)
        assertTrue(ui.startNote!!, ui.startNote!!.contains("ungefähr"))
    }

    @Test fun anOldFixIsNoStart() {
        val ui = buildUi(snap, 630, Query(goal = "BH"), osm, gps = true, stale = true)
        assertNull(ui.startKey)
        assertTrue(ui.startNote!!, ui.startNote!!.contains("Kein aktuelles GPS-Signal"))
    }

    /** The cable cars from the valley have no hours on the page: they run by their timetable 2026/27, by weekday. */
    @Test fun cableCarsFromTheValleyRunByTheirTimetable() {
        val ski = Ski(status.lifts, status.slopes, status.walks)
        fun first(from: String, to: String, at: Int, day: Int) = Planner(ski, Options(day = day)).plan(listOf(listOf(from), listOf(to)), at)
        // Monday 5:00: the first cable car leaves Mörel for Riederalp Mitte at 5:52 and takes 12 minutes.
        val early = first("MO", "RA", 300, 1) as Plan.Route
        assertEquals(listOf("A3"), early.steps.map { it.lift?.id })
        assertEquals(352 to 364, early.steps.first().dep to early.steps.first().arr)
        // Monday 10:05: the gondola via Ried-Mörel leaves at once (5 + 9 minutes); the cable car not before 10:39.
        val day = first("MO", "RA", 605, 1) as Plan.Route
        assertEquals(listOf("A1", "A2"), day.steps.map { it.lift?.id })
        assertEquals(619, day.end)
        // The last: 23:05 on weekdays, 23:30 on Sundays; then no way up.
        assertEquals(1385, (first("MO", "RA", 1370, 1) as Plan.Route).steps.first().dep)
        assertTrue(first("MO", "RA", 1390, 1) is Plan.Shut)
        assertEquals(1410, (first("MO", "RA", 1390, 7) as Plan.Route).steps.first().dep)
        // The step closes with the last run, for the warning.
        assertEquals(1385, early.steps.first().close)
        // Betten: the direct cable car runs from 7:50 to 17:50 on weekdays, on Fridays till 21:50, on Saturdays from 5:50.
        assertEquals(1190, (first("BT", "BA", 1190, 5) as Plan.Route).steps.first().dep)
        // On Monday it has stopped: by Betten Dorf (H1 is closed on the page of the test, so no way at all).
        assertTrue(first("BT", "BA", 1190, 1) is Plan.Shut)
        val viaBetten = Planner(ski.allOpen(), Options(day = 1)).plan(listOf(listOf("BT"), listOf("BA")), 1190) as Plan.Route
        assertEquals(listOf("H1", "H2"), viaBetten.steps.map { it.lift?.id })
        assertEquals(1190 to 1200, viaBetten.steps.first().dep to viaBetten.end)   // 19:50 to Betten Dorf, 19:55 on, 20:00 up
        // Down to Mörel from Ried-Mörel the first leaves at 6:00.
        assertEquals(360 to 365, (first("RM", "MO", 300, 3) as Plan.Route).steps.first().let { it.dep to it.arr })
        // The hours of each lift, its own stretch of a line: the gondola's A2 runs till 21:39, its A1 till the 23:20 to Ried-Mörel.
        assertEquals(352..1385, Network.valleyHours("A3", 1))
        assertEquals(352..1410, Network.valleyHours("A3", 7))
        assertEquals(360..1400, Network.valleyHours("A1", 1))
        assertEquals(399..1299, Network.valleyHours("A2", 1))
        assertEquals(470..1310, Network.valleyHours("H3", 5))
        assertEquals(639, Network.nextValley("A3", 605, 1))
        assertEquals(605, Network.nextValley("A1", 605, 1))
        // Every way of a cable car from the valley runs on every day of the week.
        for (e in Network.EDGES.filter { it.kind == Kind.LIFT && it.groups[0].any(Network::inValley) }) for (d in 1..7)
            assertTrue("$e on $d", e.groups[0].any { Network.valley(it, e.a, e.b, 0, d) != null })
        // Open now: from the first run to the last.
        val a3 = status.lifts.first { it.id == "A3" }
        assertTrue(a3.openAt(600, 1) && a3.openAt(352, 1) && a3.openAt(1385, 1))
        assertTrue(!a3.openAt(1390, 1) && !a3.openAt(300, 1) && a3.openAt(1390, 7))
    }

    @Test fun aPageWithoutLiftsIsRefused() {
        val noLifts = html.replace(Regex("<p>[A-Z]{1,2}\\d? - [^<]*</p>"), "")
        val e = runCatching { StatusParser.read(noLifts) }.exceptionOrNull()
        assertTrue("$e", e is StatusParser.ParseException)
    }

    @Test fun everyLiftOfTheMapHasItsWayUp() {
        val missing = osm.lifts.values.filter { l -> Network.EDGES.any { l.code in it.groups[0] } && Geo.liftEdge(l, up = true) == null }
        assertTrue("$missing", missing.isEmpty())
    }
}
