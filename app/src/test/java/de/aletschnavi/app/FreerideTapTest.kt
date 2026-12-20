package de.aletschnavi.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import de.aletschnavi.app.data.SkiData
import de.aletschnavi.app.map.Danger
import de.aletschnavi.app.map.Freeride
import de.aletschnavi.app.map.FreerideResult
import de.aletschnavi.app.map.FreerideTap
import de.aletschnavi.app.map.Live
import de.aletschnavi.app.map.Pick
import de.aletschnavi.app.map.Proj
import de.aletschnavi.app.map.Terrain
import de.aletschnavi.app.map.freerideTap
import de.aletschnavi.app.nav.Network
import de.aletschnavi.app.ui.MapState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * What a tap sets in freeride: the plate marked in the panel decides, start or goal, never what was set before; a lift
 * starts at its top station and is a goal at its valley station.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FreerideTapTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private val t by lazy { Terrain.load(ctx)!! }
    private val ski by lazy { SkiData.load(ctx) }
    private val lifts by lazy { Live.lifts(ski, null, 600, 1) }
    private val pistes by lazy { Live.pistes(ski, null) }

    @Test fun aLiftStartsAtItsTopAndIsAGoalAtItsFoot() {
        val m = lifts.first { it.code == "M" }
        val start = freerideTap(Pick.OfLift(m), goal = false, 0f, 0f, t) as FreerideTap.Start
        val goal = freerideTap(Pick.OfLift(m), goal = true, 0f, 0f, t) as FreerideTap.Goal
        assertEquals("Bergstation Lift M", start.name)
        assertEquals("Talstation Lift M", goal.name)
        val (gx, gy) = FreerideTap.pointOf(goal.goal)!!
        val top = t.z(t.index(start.x, start.y))
        val foot = t.z(t.index(gx, gy))
        assertTrue("top $top above the foot $foot", top > foot + 500)
    }

    @Test fun theMarkedPlateDecidesNotWhatWasSetBefore() {
        val ba = Network.BY_KEY.getValue("BA")
        // The same station: the start when the start is marked, the goal when the goal is.
        val s = freerideTap(Pick.OfPlace(ba), goal = false, 0f, 0f, t) as FreerideTap.Start
        assertEquals("Bettmeralp", s.name)
        assertEquals(Proj.x(ba.points.first()), s.x, 0.01f)
        assertEquals(FreerideTap.Goal("S:BA", "Bettmeralp"), freerideTap(Pick.OfPlace(ba), goal = true, 0f, 0f, t))
        // A run: as the goal all of it; as the start the point tapped on it.
        val run = pistes.first { it.ref == "45" }
        val x = run.xy[run.xy.size / 2 / 2 * 2]
        val y = run.xy[run.xy.size / 2 / 2 * 2 + 1]
        assertEquals(FreerideTap.Goal("P:45", "Piste 45"), freerideTap(Pick.OfPiste(run), goal = true, x, y, t))
        val onRun = freerideTap(Pick.OfPiste(run), goal = false, x, y, t) as FreerideTap.Start
        assertTrue(onRun.name, onRun.name.matches(Regex("Piste 45 auf \\d+ m")))
        // The ground: a point, start or goal, with its height.
        val g = freerideTap(null, goal = true, x + 200f, y, t) as FreerideTap.Goal
        assertTrue(g.name, g.name.matches(Regex("Punkt auf \\d+ m")))
        assertEquals(x + 200f to y, FreerideTap.pointOf(g.goal))
    }

    @Test fun afterTheStartTheNextTapSetsTheGoal() {
        val state = MapState(freeride = true)
        assertFalse(state.editGoal)
        state.set(FreerideTap.Start(1f, 2f, "Punkt"))
        assertTrue("a start without a goal marks the goal", state.editGoal)
        state.set(FreerideTap.Goal("S:BA", "Bettmeralp"))
        assertTrue("the goal stays marked, to move it", state.editGoal)
        // A new start only after its plate is marked; the goal stays.
        state.editGoal = false
        state.set(FreerideTap.Start(3f, 4f, "Anderer Punkt"))
        assertEquals("S:BA", state.goal)
        assertEquals(3f, state.startX)
        assertFalse("with a goal, the start stays marked", state.editGoal)
        // A goal before any start: the start is marked next.
        val fresh = MapState(freeride = true, editGoal = true)
        fresh.set(FreerideTap.Goal("S:RA", "Riederalp"))
        assertFalse(fresh.editGoal)
    }

    @Test fun aPointIsAGoalTheLineCanReach() {
        // From the Moosfluh to a point on the open slope above Bettmeralp, with no run secured.
        val mf = Network.BY_KEY.getValue("MF").points.first()
        val tracks = pistes.map { Freeride.Track(it.ref, it.xy, false) }
        val goal = FreerideTap.pointOf(FreerideTap.point(Proj.x(8.05804), Proj.y(46.38953)))
        assertNotNull(goal)
        val r = Freeride.plan(t, Proj.x(mf), Proj.y(mf), listOf(goal!!), Danger.MODERATE, tracks)
        assertTrue("a line to the point: $r", r is FreerideResult.Lines)
        // It ends at the point: within the few metres the goal takes round it.
        val l = (r as FreerideResult.Lines).all.first()
        val ex = l.xy[l.xy.size - 2]
        val ey = l.xy[l.xy.size - 1]
        assertTrue("ends ${kotlin.math.hypot(ex - goal.first, ey - goal.second)} m from the point", kotlin.math.hypot(ex - goal.first, ey - goal.second) < 40f)
    }
}
