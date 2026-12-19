package de.aletschnavi.app

import androidx.test.core.app.ApplicationProvider
import de.aletschnavi.app.data.SkiData
import de.aletschnavi.app.data.Snapshot
import de.aletschnavi.app.data.StatusParser
import de.aletschnavi.app.nav.Kind
import de.aletschnavi.app.nav.Levels
import de.aletschnavi.app.nav.Means
import de.aletschnavi.app.nav.Network
import de.aletschnavi.app.nav.Options
import de.aletschnavi.app.nav.Plan
import de.aletschnavi.app.nav.Planner
import de.aletschnavi.app.nav.Ski
import de.aletschnavi.app.ui.DEFAULT_MEANS
import de.aletschnavi.app.ui.Query
import de.aletschnavi.app.ui.buildUi
import de.aletschnavi.app.ui.meansLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What a route may use: lifts always, runs, the valley train and the winter walks as chosen. With the report of 18 December 2026. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MeansTest {
    private val status = StatusParser.read(javaClass.getResource("/winter.html")!!.readText())
    private val snap = Snapshot(status, System.currentTimeMillis())
    private val osm by lazy { SkiData.load(ApplicationProvider.getApplicationContext()) }
    private val ski = Ski(status.lifts, status.slopes, status.walks)
    private val all = Means.entries.toSet()
    private fun ui(q: Query, now: Int) = buildUi(snap, now, q, osm)
    private fun kinds(p: Plan?) = (p as? Plan.Route)?.steps?.map { it.edge.kind }?.toSet()

    @Test fun atFirstOnlyLiftsAndRuns() {
        assertEquals(setOf(Means.SKI), Query().means)
        var routes = 0
        for (a in Network.PLACES) for (b in Network.PLACES) for (now in listOf(540, 660, 840)) {
            if (a == b) continue
            val k = kinds(ui(Query(start = a.key, goal = b.key), now).plan) ?: continue
            routes++
            assertTrue("${a.key} > ${b.key} at $now: $k", k.all { it == Kind.LIFT || it == Kind.RUN })
        }
        assertTrue("$routes", routes > 500)
    }

    @Test fun onlyLifts() {
        var routes = 0
        for (a in Network.PLACES) for (b in Network.PLACES) {
            if (a == b) continue
            val k = kinds(ui(Query(start = a.key, goal = b.key, means = emptySet()), 660).plan) ?: continue
            routes++
            assertEquals("${a.key} > ${b.key}", setOf(Kind.LIFT), k)
        }
        // Up and down with the cable cars that also go down: Moosfluh, Bettmerhorn, Eggishorn, and to the valley.
        assertTrue("$routes", routes > 20)
        assertTrue(ui(Query(start = "BA", goal = "BH", means = emptySet()), 660).plan is Plan.Route)
        assertTrue(ui(Query(start = "BH", goal = "BA", means = emptySet()), 660).plan is Plan.Route)
    }

    @Test fun theTrainOnlyWhenChosen() {
        // Riederalp to the Fiescheralp on 18 December: only through the valley.
        val without = ui(Query(start = "RA", goal = "FA"), 630)
        assertTrue(without.plan is Plan.Shut)
        assertEquals(setOf(Means.TRAIN), without.needs)
        val with = ui(Query(start = "RA", goal = "FA", means = setOf(Means.SKI, Means.TRAIN)), 630)
        assertTrue(Kind.TRAIN in kinds(with.plan)!!)
        assertEquals(with.arrival, without.altArrival)
        assertNull(with.needs)
        // The planner says so too.
        val why = (Planner(ski, Options(means = DEFAULT_MEANS)).plan(listOf(listOf("RA"), listOf("FA")), 630) as Plan.Shut).why
        assertEquals("Nur mit Zug im Tal", why)
    }

    @Test fun whatElseWouldDoIsTheFewestAndFastest() {
        // Without runs, from Riederalp to Bettmeralp. That day the runs from the Blausee were closed down to Scheene Bodu,
        // the middle station of the chairlift: the runs alone do not do it, the train is faster than the walk (61 min).
        assertEquals(setOf(Means.TRAIN), Planner(ski, Options(means = emptySet())).needs(listOf(listOf("RA"), listOf("BA")), 660))
        // With all open, the runs alone do it, and fastest.
        assertEquals(setOf(Means.SKI), Planner(ski.allOpen(), Options(means = emptySet())).needs(listOf(listOf("RA"), listOf("BA")), 660))
        // Nothing left out: nothing to add.
        assertNull(Planner(ski, Options(means = all)).needs(listOf(listOf("RA"), listOf("FA")), 660))
        // Closed whatever you choose, at night: nothing helps.
        assertNull(Planner(ski, Options(means = DEFAULT_MEANS)).needs(listOf(listOf("RA"), listOf("FA")), 1400))
    }

    @Test fun walksOnlyWhenChosen() {
        var walks = 0
        for (a in Network.PLACES) for (b in Network.PLACES) {
            if (a == b) continue
            val q = Query(start = a.key, goal = b.key, means = setOf(Means.SKI, Means.TRAIN))
            assertTrue(Kind.WALK !in (kinds(ui(q, 600).plan) ?: emptySet()))
            if (Kind.WALK in (kinds(ui(q.copy(means = all), 600).plan) ?: emptySet())) walks++
        }
        assertTrue("with the walks some routes use them: $walks", walks > 0)
    }

    @Test fun labels() {
        assertEquals("Lifte & Pisten", meansLabel(DEFAULT_MEANS))
        assertEquals("Lifte, Pisten & Zug", meansLabel(setOf(Means.SKI, Means.TRAIN)))
        assertEquals("Lifte, Pisten, Zug & zu Fuss", meansLabel(all))
        assertEquals("Lifte & zu Fuss", meansLabel(setOf(Means.WALK)))
        assertEquals("Nur Lifte", meansLabel(emptySet()))
        assertEquals("Lifte, blaue Pisten & Zug", meansLabel(setOf(Means.SKI, Means.TRAIN), Levels.BLUE))
        assertEquals("Nur Lifte", meansLabel(emptySet(), Levels.BLUE))
    }
}
