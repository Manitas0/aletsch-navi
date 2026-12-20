package de.aletschnavi.app.ios

import de.aletschnavi.app.data.FoodData
import de.aletschnavi.app.data.SkiData
import de.aletschnavi.app.data.StatusParser
import de.aletschnavi.app.map.BaseMap
import de.aletschnavi.app.map.Layers
import de.aletschnavi.app.map.Terrain
import de.aletschnavi.app.map.Zone
import de.aletschnavi.app.nav.Kind
import de.aletschnavi.app.nav.Network
import de.aletschnavi.app.nav.Options
import de.aletschnavi.app.nav.Planner
import de.aletschnavi.app.nav.Ski
import de.aletschnavi.app.nav.Step
import de.aletschnavi.app.parity.Parity
import de.aletschnavi.app.platform.assetDir
import de.aletschnavi.app.platform.readFile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The shared code on an iPhone (the simulator) computes what it computes on Android. */
class IosTest {
    private fun text(path: String) = readFile("$REPO/$path").decodeToString()

    @Test
    fun computesWhatAndroidComputes() {
        val files = Parity.Files(
            html = text("app/src/test/resources/winter.html"),
            ski = text("app/src/main/assets/aletsch_ski.json"),
            food = text("app/src/main/assets/aletsch_food.json"),
            map = text("app/src/main/assets/aletsch_map.json"),
            zones = text("app/src/main/assets/aletsch_protected.json"),
            terrain = readFile("$REPO/app/src/main/assets/aletsch_terrain.bin"),
        )
        val golden = text("app/src/test/resources/parity.tsv").lines().filter { it.isNotBlank() }
        val bad = Parity.compare(golden, Parity.lines(files))
        assertTrue(bad.isEmpty(), "${bad.size} differences:\n" + bad.take(60).joinToString("\n"))
    }

    @Test
    fun loadsTheAppFiles() {
        assetDir = "$REPO/app/src/main/assets"
        assertTrue(SkiData.load().pistes.size > 100)
        assertTrue(FoodData.load(null, Network::name).size > 10)
        assertTrue(BaseMap.load().labels.isNotEmpty())
        assertTrue(Zone.load().isNotEmpty())
        val t = assertNotNull(Terrain.load())
        val relief = Layers.relief(t)
        assertEquals(t.w, relief.width)
        assertEquals(t.h, relief.height)
    }

    private fun enc(s: Step): String = listOf(
        when (s.edge.kind) { Kind.LIFT -> "L"; Kind.TRAIN -> "T"; Kind.WALK -> "W"; Kind.RUN -> "R" },
        s.edge.groups.joinToString("/") { it.joinToString(",") },
        s.edge.a + ">" + s.edge.b, s.ready, s.dep, s.arr, s.close ?: "-", s.lift?.id ?: "",
    ).joinToString(":")

    /** As in PlannerTest: the steps through a hub joined, as the widget joins them. */
    private fun joined(steps: List<Step>): List<Step> {
        val hubs = Network.PLACES.filter { it.hub }.map { it.key }.toSet()
        val out = ArrayList<Step>()
        for (s in steps) {
            val last = out.lastOrNull()
            if (last != null && last.edge.kind == Kind.RUN && s.edge.kind == Kind.RUN && last.edge.b in hubs && s.edge.a == last.edge.b) {
                out[out.lastIndex] = last.copy(edge = last.edge.copy(groups = last.edge.groups + s.edge.groups, b = s.edge.b, min = last.edge.min + s.edge.min), arr = s.arr, slopes = last.slopes + s.slopes)
            } else out += s
        }
        return out
    }

    /** The planner finds the same routes as the widget, as PlannerTest checks on Android (expected_routes.tsv). */
    @Test
    fun findsTheSameRoutesAsTheWidget() {
        val status = StatusParser.read(text("app/src/test/resources/winter.html"))
        val real = Ski(status.lifts, status.slopes, status.walks)
        val bad = ArrayList<String>()
        var checked = 0
        text("app/src/test/resources/expected_routes.tsv").lines().filter { it.isNotBlank() }.forEach { line ->
            val (mode, at, pace, way, end, rest) = line.split("\t")
            val ski = if (mode == "all") real.allOpen() else real
            val planner = Planner(ski, Options(pace = pace.toDouble(), day = mode.removePrefix("real").toIntOrNull() ?: 1))
            val stops = way.split(">").map { listOf(it) }
            val r = planner.legs(stops, at.toInt())
            val got = if (r == null) "-1\t" + planner.whyShut(stops, at.toInt()) else "${r.end}\t" + joined(r.steps).joinToString(" | ") { enc(it) }
            if (got != "$end\t$rest") bad += "$line\n  got $got"
            checked++
        }
        assertTrue(checked > 8000)
        assertTrue(bad.isEmpty(), "${bad.size} routes differ:\n" + bad.take(20).joinToString("\n"))
    }
}

private operator fun <T> List<T>.component6(): T = get(5)
