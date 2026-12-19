package de.aletschnavi.app

import androidx.test.core.app.ApplicationProvider
import de.aletschnavi.app.data.SkiData
import de.aletschnavi.app.data.Snapshot
import de.aletschnavi.app.data.StatusParser
import de.aletschnavi.app.nav.LatLon
import de.aletschnavi.app.nav.Levels
import de.aletschnavi.app.nav.Motion
import de.aletschnavi.app.nav.Network
import de.aletschnavi.app.nav.Plan
import de.aletschnavi.app.ui.Pace
import de.aletschnavi.app.ui.Query
import de.aletschnavi.app.ui.buildUi
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.random.Random

/**
 * Thousands of positions all over the ski area and around it, moving every way at every hour: the screen state
 * always comes out, with a start where there is a position, and a route or a reason where there is a goal.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RobustnessTest {
    private val status = StatusParser.read(javaClass.getResource("/winter.html")!!.readText())
    private val snap = Snapshot(status, System.currentTimeMillis())
    private val osm by lazy { SkiData.load(ApplicationProvider.getApplicationContext()) }

    @Test fun anyPositionAnyTime() {
        val pts = Network.PLACES.flatMap { it.points }
        val (lat0, lat1) = pts.minOf { it.lat } - 0.03 to pts.maxOf { it.lat } + 0.03
        val (lon0, lon1) = pts.minOf { it.lon } - 0.04 to pts.maxOf { it.lon } + 0.04
        val rnd = Random(2026)
        val goals = Network.PLACES.map { it.key }
        var located = 0
        repeat(4000) { i ->
            val here = LatLon(lat0 + rnd.nextDouble() * (lat1 - lat0), lon0 + rnd.nextDouble() * (lon1 - lon0))
            val motion = if (i % 3 == 0) null else Motion(rnd.nextDouble() * 12, rnd.nextDouble() * 360)
            val q = Query(
                goal = goals[i % goals.size], via = if (i % 7 == 0) goals[(i * 5) % goals.size] else null,
                departAt = if (i % 5 == 0) rnd.nextInt(0, 1440) else null, arriveBy = if (i % 6 == 0) rnd.nextInt(0, 1440) else null,
                pace = Pace.entries[i % 3], levels = Levels.entries[i % 3],
            )
            val now = rnd.nextInt(0, 1440)
            val ui = buildUi(snap, now, q, osm, gps = true, here = here, accuracy = (rnd.nextDouble() * 40).toFloat(), motion = motion)
            assertTrue("no note at $here", ui.startNote != null)
            if (ui.startKey != null) {
                located++
                assertTrue("no plan from ${ui.startKey} to ${q.goal} at $now", ui.plan != null)
                (ui.plan as? Plan.Route)?.let { r ->
                    assertTrue("time runs back", r.steps.zipWithNext().all { (a, b) -> b.dep >= a.arr })
                    assertTrue("arrival before start", r.end >= ui.startAt)
                }
            }
        }
        assertTrue("only $located of 4000 positions found a start", located > 1500)
    }
}
