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
 * The Kotlin planner finds the same routes as the widget's JavaScript, for every pair of places, at 5:00, 9:00, 10:00,
 * 16:15, 22:00 and 23:20 on a Monday, with the real state of the saved page and with all open; and between the places
 * the cable cars from the valley reach on Fridays, Saturdays and Sundays (expected_routes.tsv comes from the widget).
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

    /**
     * The widget joins the runs that meet where no station is (a hub) into one step: the app shows the hub as a stop. For
     * the comparison, the app's steps through a hub joined the same way.
     */
    private fun joined(steps: List<Step>): List<Step> {
        val hubs = de.aletschnavi.app.nav.Network.PLACES.filter { it.hub }.map { it.key }.toSet()
        val out = ArrayList<Step>()
        for (s in steps) {
            val last = out.lastOrNull()
            if (last != null && last.edge.kind == Kind.RUN && s.edge.kind == Kind.RUN && last.edge.b in hubs && s.edge.a == last.edge.b) {
                out[out.lastIndex] = last.copy(edge = last.edge.copy(groups = last.edge.groups + s.edge.groups, b = s.edge.b, min = last.edge.min + s.edge.min), arr = s.arr, slopes = last.slopes + s.slopes)
            } else out += s
        }
        return out
    }

    @Test
    fun `finds the same routes as the widget`() {
        var checked = 0
        resource("expected_routes.tsv").lines().filter { it.isNotBlank() }.forEach { line ->
            val (mode, at, pace, way, end, rest) = line.split("\t")
            val ski = if (mode == "all") real.allOpen() else real
            // "real5", "real6", "real7": another weekday (Friday, Saturday, Sunday); else Monday.
            val planner = Planner(ski, Options(pace = pace.toDouble(), day = mode.removePrefix("real").toIntOrNull() ?: 1))
            val stops = way.split(">").map { listOf(it) }
            val r = planner.legs(stops, at.toInt())
            if (end == "-1") {
                assertEquals("$line: no route", null, r)
                assertEquals("$line: why", rest, planner.whyShut(stops, at.toInt()))
            } else {
                assertEquals("$line: end", end.toInt(), r?.end)
                assertEquals("$line: steps", rest, joined(r!!.steps).joinToString(" | ") { enc(it) })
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
        // From Schönbiel only runs go down: the red Kanzel or the blue 47.
        val all = real.allOpen()
        val any = Planner(all).plan(listOf(listOf("SB"), listOf("BA")), 600) as Plan.Route
        val blue = Planner(all, Options(levels = Levels.BLUE)).plan(listOf(listOf("SB"), listOf("BA")), 600) as Plan.Route
        assertTrue(any.steps.any { it.edge.kind == Kind.RUN })
        blue.steps.flatMap { it.slopes.flatten() }.forEach { assertEquals("blau", it.level) }
        assertTrue(blue.steps.flatMap { it.slopes.flatten() }.any { it.id == "47" })
    }

    @Test
    fun `runs keep their order and go down`() {
        val runs = de.aletschnavi.app.nav.Network.EDGES.filter { it.kind == Kind.RUN }
        // The Panorama (11) runs from the Moosfluh side towards Riederalp, not from Hohfluh up to the Blausee;
        // from the Bättmerhitta nothing goes up to the Laxeralp.
        assertTrue(runs.none { it.a == "HF" && it.b == "BS" })
        assertTrue(runs.none { it.a == "BI" && it.b == "LX" })
        // 77 runs along the Laxeralp 1 lift, 79 begins on 92 below the Fiescheralp.
        assertTrue(runs.filter { "77" in it.groups.flatten() }.all { it.a == "LX" && it.b == "LU" })
        assertEquals(listOf(listOf("92"), listOf("79")), runs.single { "79" in it.groups.flatten() }.groups)
        // From the Moosfluh to Bettmeralp: Biel (21) and then Aletsch 2 (54), not either of them.
        assertEquals("AJ", runs.single { it.groups == listOf(listOf("21")) }.b)
        val closed54 = Ski(real.lifts, real.slopes.map { it.copy(open = it.id != "54") }, real.walks)
        val r = Planner(closed54, Options(means = setOf(de.aletschnavi.app.nav.Means.SKI))).plan(listOf(listOf("MF"), listOf("BA")), 600)
        if (r is Plan.Route) assertTrue(r.steps.none { it.edge.a == "AJ" && it.edge.b == "BA" })
    }

    @Test
    fun `takes the train by its timetable`() {
        // Mörel 9:33, Betten Talstation 9:39, Lax 9:50, Fiesch 9:55; back from Fiesch at 9:29 and 9:55.
        assertEquals(573 to 590, de.aletschnavi.app.nav.Network.train("MO", "LA", 560))
        assertEquals(597 to 622, de.aletschnavi.app.nav.Network.train("MO", "FI", 574))
        assertEquals(595 to 621, de.aletschnavi.app.nav.Network.train("FI", "MO", 570))
        assertEquals(null, de.aletschnavi.app.nav.Network.train("MO", "FI", 1400))
        // In the evening one an hour: from Mörel at 19:50 the next is 20:33 (no 19:57), from Fiesch at 20:40 the 21:31.
        assertEquals(1233 to 1255, de.aletschnavi.app.nav.Network.train("MO", "FI", 1190))
        assertEquals(1291 to 1313, de.aletschnavi.app.nav.Network.train("FI", "MO", 1240))
        // It waits a minute at Betten Talstation: there at 21:38, on at 21:39.
        assertEquals(1293 to 1298, de.aletschnavi.app.nav.Network.train("MO", "BT", 1290))
        assertEquals(1299 to 1315, de.aletschnavi.app.nav.Network.train("BT", "FI", 1294))
        // The first at 5:57; the last at 22:57, on Sundays at 23:19.
        assertEquals(357 to 382, de.aletschnavi.app.nav.Network.train("MO", "FI", 300))
        assertEquals(null, de.aletschnavi.app.nav.Network.train("MO", "FI", 1380))
        assertEquals(1399 to 1421, de.aletschnavi.app.nav.Network.train("MO", "FI", 1380, sunday = true))
        assertEquals(1377, de.aletschnavi.app.nav.Network.lastTrain("MO", "FI"))
        assertEquals(1405, de.aletschnavi.app.nav.Network.lastTrain("FI", "MO"))
        assertEquals(1425, de.aletschnavi.app.nav.Network.lastTrain("FI", "MO", sunday = true))
        assertEquals(65, de.aletschnavi.app.nav.Network.TRIPS.size)
        val r = Planner(real.allOpen()).plan(listOf(listOf("MO"), listOf("LA")), 560)
        assertTrue(r is Plan.Route)
        r as Plan.Route
        assertTrue(r.steps.any { it.edge.kind == Kind.TRAIN && it.dep == 573 && it.arr == 590 } || r.end <= 590)
    }
}

private operator fun <T> List<T>.component6(): T = get(5)
