package de.aletschnavi.app

import de.aletschnavi.app.data.StatusParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Kotlin parser reads the saved status page exactly as the widget's JavaScript does (expected_status.tsv comes from it). */
class ParserTest {
    private fun resource(name: String) = javaClass.classLoader!!.getResource(name)!!.readText(Charsets.UTF_8)
    private fun num(s: String) = if (s == "-") null else s.toDouble()
    private fun str(s: String) = if (s == "-") null else s

    @Test
    fun `reads the page like the widget`() {
        val status = StatusParser.read(resource("winter.html"))
        val rows = resource("expected_status.tsv").lines().filter { it.isNotBlank() }.map { it.split("\t") }

        val r = rows.first { it[0] == "R" }
        assertEquals(r[1], status.run)
        assertEquals(num(r[2]), status.km)
        assertEquals(r[3], status.stamp?.let { "${it.day}.${it.month}.${it.time}" } ?: "-")

        val lifts = rows.filter { it[0] == "L" }
        assertEquals(lifts.size, status.lifts.size)
        lifts.zip(status.lifts).forEach { (e, l) ->
            assertEquals(e[1], l.id); assertEquals(e[2], l.name); assertEquals(e[3].toBoolean(), l.open); assertEquals(str(e[4]), l.hours)
        }

        val slopes = rows.filter { it[0] == "S" }
        assertEquals(slopes.size, status.slopes.size)
        slopes.zip(status.slopes).forEach { (e, p) ->
            assertEquals(e[1], p.id); assertEquals(e[2], p.name); assertEquals(num(e[3]), p.km); assertEquals(str(e[4]), p.level); assertEquals(e[5].toBoolean(), p.open)
        }

        val walks = rows.filter { it[0] == "W" }
        assertEquals(walks.size, status.walks.size)
        walks.zip(status.walks).forEach { (e, w) -> assertEquals(e[1], w.name); assertEquals(e[2].toBoolean(), w.open) }

        val sleds = rows.filter { it[0] == "D" }
        assertEquals(sleds.size, status.sleds.size)
        sleds.zip(status.sleds).forEach { (e, p) -> assertEquals(e[1], p.id); assertEquals(e[2], p.name); assertEquals(num(e[3]), p.km); assertEquals(e[5].toBoolean(), p.open) }
    }

    @Test
    fun `knows the main facts of the page`() {
        val status = StatusParser.read(resource("winter.html"))
        assertEquals(35, status.lifts.size)
        assertEquals("9:30–15:50", status.lifts.first { it.id == "X" }.hours)
        assertTrue(status.slopes.any { it.id == "18a" })
        assertTrue(status.slopes.any { it.name == "Speedstrecke Fiescheralp" })
        assertEquals(7, status.walks.size)
        assertEquals(4, status.sleds.size)
        assertEquals(11.0, status.km, 0.0)
    }
}
