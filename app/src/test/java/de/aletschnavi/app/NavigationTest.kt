package de.aletschnavi.app

import androidx.test.core.app.ApplicationProvider
import de.aletschnavi.app.data.SkiData
import de.aletschnavi.app.data.Snapshot
import de.aletschnavi.app.data.StatusParser
import de.aletschnavi.app.nav.Geo
import de.aletschnavi.app.nav.LatLon
import de.aletschnavi.app.nav.Motion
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

    /** The cable cars from the valley have no hours on the page: from 6:00 to 23:00, like the trains. */
    @Test fun cableCarsFromTheValleyRunByDayOnly() {
        val planner = Planner(Ski(status.lifts, status.slopes, status.walks), Options())
        val early = planner.plan(listOf(listOf("MO"), listOf("RA")), 300) as Plan.Route
        assertEquals(360, early.steps.first().dep)   // waits for 6:00
        assertTrue(planner.plan(listOf(listOf("MO"), listOf("RA")), 1400) is Plan.Shut)
        val a3 = status.lifts.first { it.id == "A3" }
        assertTrue(a3.openAt(600))
        assertTrue(!a3.openAt(1400) && !a3.openAt(300))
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
