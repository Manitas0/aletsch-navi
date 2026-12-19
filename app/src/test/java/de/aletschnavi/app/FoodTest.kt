package de.aletschnavi.app

import androidx.test.core.app.ApplicationProvider
import de.aletschnavi.app.data.Food
import de.aletschnavi.app.data.FoodData
import de.aletschnavi.app.data.OpeningHours
import de.aletschnavi.app.data.OsmData
import de.aletschnavi.app.data.Snapshot
import de.aletschnavi.app.data.StatusParser
import de.aletschnavi.app.nav.Means
import de.aletschnavi.app.nav.Network
import de.aletschnavi.app.nav.Options
import de.aletschnavi.app.nav.Pause
import de.aletschnavi.app.nav.Plan
import de.aletschnavi.app.nav.Planner
import de.aletschnavi.app.nav.Ski
import de.aletschnavi.app.ui.Query
import de.aletschnavi.app.ui.Spots
import de.aletschnavi.app.ui.buildUi
import de.aletschnavi.app.ui.foodMatches
import de.aletschnavi.app.ui.span
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/** Places to eat, and pauses on the way, with the report of 18 December 2026 (a Friday). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FoodTest {
    private val status = StatusParser.read(javaClass.getResource("/winter.html")!!.readText())
    private val snap = Snapshot(status, System.currentTimeMillis())
    private val osm by lazy { OsmData.load(ApplicationProvider.getApplicationContext()) }
    private val foods by lazy { FoodData.load(ApplicationProvider.getApplicationContext(), Network::name) }
    private val friday = LocalDate.of(2026, 12, 18)
    private val monday = LocalDate.of(2026, 12, 21)
    private fun food(name: String) = foods.single { it.name == name }
    // With the train and the walks, as many restaurants as possible can be reached.
    private fun ui(q: Query, now: Int, day: LocalDate = friday) = buildUi(snap, now, q.copy(means = Means.entries.toSet()), osm, foods = foods, day = day)
    private val planner by lazy { Planner(Ski(status.lifts, status.slopes, status.walks), Options()) }

    @Test fun theDataHoldsTogether() {
        assertEquals(47, foods.size)
        assertEquals(foods.size, foods.map { it.key }.toSet().size)
        assertEquals("each name once, with the station where two share one", foods.size, foods.map { it.label }.toSet().size)
        assertTrue(foods.any { it.label == "Alpina (Bettmeralp)" } && foods.any { it.label == "Alpina (Fiescheralp)" })
        for (f in foods) {
            assertTrue(f.place, f.place in Network.BY_KEY)
            assertTrue(f.name, f.meters in 0..1000 && f.walk in 1..15)
            f.hours?.let { assertNotNull("${f.name}: $it", OpeningHours.parse(it)) }
        }
    }

    @Test fun searchFindsNamesKindsCuisinesAndStations() {
        assertTrue(foodMatches(food("Bergrestaurant Bettmerhorn"), "bettmerh"))
        assertTrue(foodMatches(food("Pizza du Glacier"), "Pizza"))
        assertTrue(foodMatches(food("des Alpes"), "pizza"))   // by its cuisine
        assertTrue(foodMatches(food("Scappatina"), "bar"))
        assertTrue(foodMatches(food("Restaurant Chüestall"), "chuestall"))
        assertFalse(foodMatches(food("Restaurant Chüestall"), "pizza"))
    }

    @Test fun spotsKnowStationsAndPlacesToEat() {
        val spots = Spots(foods)
        val b = food("Bergrestaurant Bettmerhorn")
        assertTrue(spots.isKnown("BA") && spots.isKnown(b.key))
        assertFalse(spots.isKnown("F:none") || spots.isKnown("XX") || spots.isKnown(null))
        assertEquals("BH", spots.of(b.key)!!.place)
        assertEquals(b.walk, spots.of(b.key)!!.walk)
        assertEquals(0, spots.of("BH")!!.walk)
    }

    @Test fun aPauseOnTheWayComesBetweenTheLegs() {
        val stops = listOf(listOf("RA"), listOf("BH"), listOf("FA"))
        val first = planner.legs(stops.take(2), 600)!!
        val second = planner.legs(stops.drop(1), first.end + 60)!!
        val whole = planner.plan(stops, 600, listOf(60)) as Plan.Route
        assertEquals(second.end, whole.end)
        assertEquals(first.steps.size + second.steps.size, whole.steps.size)
        assertEquals(listOf(Pause(first.steps.size, first.end, 60)), whole.pauses)
        // Without stays it is the route as before.
        assertEquals((planner.plan(stops, 600) as Plan.Route).pauses, emptyList<Pause>())
    }

    @Test fun lunchOnTheWaySaysHowLongItMayLast() {
        val b = food("Bergrestaurant Bettmerhorn")
        val u = ui(Query(start = "RA", via = b.key, goal = "FA", viaStay = 60), now = 600)
        val route = u.plan as Plan.Route
        val there = planner.legs(listOf(listOf("RA"), listOf("BH")), 600)!!.end
        val p = u.pause!!
        assertEquals(there + b.walk, p.arrive)
        assertEquals(p.arrive + 60, p.leave)
        assertEquals(route.end, u.arrival)
        assertEquals(1, route.pauses.size)
        assertEquals(60 + 2 * b.walk, route.pauses.single().minutes)
        val latest = p.latest!!
        assertTrue("$latest", latest > p.leave)
        // The longest pause works, a minute more does not, and the screen says how long it may be.
        val most = latest - p.arrive
        assertTrue(ui(Query(start = "RA", via = b.key, goal = "FA", viaStay = most), now = 600).plan is Plan.Route)
        val tooLong = ui(Query(start = "RA", via = b.key, goal = "FA", viaStay = most + 1), now = 600).plan
        assertTrue("$tooLong", tooLong is Plan.Shut && "Höchstens ${span(most)}," in tooLong.why)
    }

    @Test fun aPauseTooLongForTheArrivalTime() {
        val b = food("Bergrestaurant Bettmerhorn")
        val plain = ui(Query(start = "RA", via = b.key, goal = "FA"), now = 600).arrival!!
        val u = ui(Query(start = "RA", via = b.key, goal = "FA", viaStay = 120, arriveBy = plain + 45), now = 600)
        assertTrue(u.plan is Plan.Route)
        assertTrue("${u.arrival}", u.arrival!! > plain + 45)
        val most = u.pause!!.latest!! - u.pause.arrive
        assertTrue("$most", most in 30..45)
        assertTrue(ui(Query(start = "RA", via = b.key, goal = "FA", viaStay = most, arriveBy = plain + 45), now = 600).arrival!! <= plain + 45)
    }

    @Test fun aRestaurantAsTheGoal() {
        val f = food("Bergfreund")   // Fiescheralp, closed on Mondays
        val u = ui(Query(start = "RA", goal = f.key), now = 600)
        val route = u.plan as Plan.Route
        assertEquals("FA", route.steps.last().edge.b)
        assertEquals(route.end + f.walk, u.arrival)
        assertEquals(OpeningHours.State.Open(1020), u.goalOpen)
        assertEquals(OpeningHours.State.Closed(null), ui(Query(start = "RA", goal = f.key), now = 600, day = monday).goalOpen)
        assertNull(ui(Query(start = "RA", goal = food("Horli-Hitta").key), now = 600).goalOpen)   // no hours known
    }

    @Test fun aRestaurantAsTheStart() {
        val f = food("Panorama")   // Bettmeralp
        val u = ui(Query(start = f.key, goal = "BH"), now = 600)
        assertEquals("BA", u.startKey)
        assertEquals(600 + f.walk, u.startAt)
        assertEquals("Panorama", u.startNote)
        assertTrue(u.plan is Plan.Route)
    }

    /** Every place to eat as the goal and as a stop on the way, from four villages at four times of the day. */
    @Test fun everyRestaurantEverywhere() {
        var routes = 0
        for (f in foods) for (start in listOf("RA", "BA", "FA", "FI")) for (now in listOf(450, 600, 840, 1000)) {
            val toIt = ui(Query(start = start, goal = f.key), now)
            (toIt.plan as? Plan.Route)?.let { r ->
                routes++
                assertEquals(r.end + f.walk, toIt.arrival)
                assertTrue(toIt.arrival!! >= toIt.startAt)
            }
            val goal = if (f.place == "BH") "FA" else "BH"
            val viaIt = ui(Query(start = start, via = f.key, goal = goal, viaStay = 60), now)
            when (val p = viaIt.plan) {
                is Plan.Route -> {
                    val pause = viaIt.pause!!
                    assertEquals(pause.arrive + 60, pause.leave)
                    pause.latest?.let { assertTrue("${f.name} $start $now: ${pause.latest} < ${pause.leave}", it >= pause.leave) }
                    assertTrue(viaIt.arrival!! >= pause.leave + f.walk)
                }
                is Plan.Shut -> if (viaIt.pause != null) assertTrue(p.why, "Pause" in p.why)
                null -> error("no plan")
            }
        }
        assertTrue("$routes", routes > 300)
    }

    @Test fun aPlaceOnTheWayWithAPause() {
        val u = ui(Query(start = "RA", via = "BH", goal = "FA", viaStay = 30), now = 600)
        val route = u.plan as Plan.Route
        assertEquals(30, route.pauses.single().minutes)
        assertEquals(u.pause!!.arrive, route.pauses.single().at)
        assertEquals(route.end, u.arrival)
    }
}
