package de.aletschnavi.app

import de.aletschnavi.app.data.StatusParser
import de.aletschnavi.app.nav.Kind
import de.aletschnavi.app.nav.Levels
import de.aletschnavi.app.nav.Options
import de.aletschnavi.app.nav.Plan
import de.aletschnavi.app.nav.Planner
import de.aletschnavi.app.nav.Ski
import de.aletschnavi.app.nav.Step
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The Kotlin planner finds the same routes as the widget's JavaScript, for every pair of places,
 * at 9:00, 10:00, 16:15 and 22:00, with the real state of tonight and with all open (expected_routes.tsv comes from the widget).
 */
class PlannerTest {
    private fun resource(name: String) = javaClass.classLoader!!.getResource(name)!!.readText(Charsets.UTF_8)
    private val status = StatusParser.read(resource("winter.html"))
    private val real = Ski(status.lifts, status.slopes, status.walks)

    private fun enc(s: Step): String = listOf(
        when (s.edge.kind) { Kind.LIFT -> "L"; Kind.TRAIN -> "T"; Kind.WALK -> "W"; Kind.RUN -> "R" },
        s.edge.groups.joinToString("/") { it.joinToString(",") },
        s.edge.a + ">" + s.edge.b, s.ready, s.dep, s.arr, s.close ?: "-", s.lift?.id ?: "",
    ).joinToString(":")

    @Test
    fun `finds the same routes as the widget`() {
        var checked = 0
        resource("expected_routes.tsv").lines().filter { it.isNotBlank() }.forEach { line ->
            val (mode, at, pace, way, end, rest) = line.split("\t")
            val ski = if (mode == "all") real.allOpen() else real
            val planner = Planner(ski, Options(pace = pace.toDouble()))
            val stops = way.split(">").map { listOf(it) }
            val r = planner.legs(stops, at.toInt())
            if (end == "-1") {
                assertEquals("$line: no route", null, r)
                assertEquals("$line: why", rest, planner.whyShut(stops, at.toInt()))
            } else {
                assertEquals("$line: end", end.toInt(), r?.end)
                assertEquals("$line: steps", rest, r!!.steps.joinToString(" | ") { enc(it) })
            }
            checked++
        }
        assertTrue(checked > 8000)
    }

    @Test
    fun `waits for a lift that opens later`() {
        val r = Planner(real.allOpen()).plan(listOf(listOf("FI"), listOf("EH")), 480)
        assertTrue(r is Plan.Route)
        r as Plan.Route
        val x = r.steps.last()
        assertEquals("X", x.lift?.id)
        assertEquals(570, x.dep)   // the Eggishorn cable car opens at 9:30
    }

    @Test
    fun `keeps to blue slopes when asked`() {
        val all = real.allOpen()
        val any = Planner(all).plan(listOf(listOf("BH"), listOf("BA")), 600) as Plan.Route
        val blue = Planner(all, Options(levels = Levels.BLUE)).plan(listOf(listOf("BH"), listOf("BA")), 600)
        assertTrue(any.steps.any { it.edge.kind == Kind.RUN })
        if (blue is Plan.Route) blue.steps.flatMap { it.slopes.flatten() }.forEach { assertEquals("blau", it.level) }
    }
}

private operator fun <T> List<T>.component6(): T = get(5)
