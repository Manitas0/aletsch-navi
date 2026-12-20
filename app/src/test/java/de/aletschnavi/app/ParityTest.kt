package de.aletschnavi.app

import de.aletschnavi.app.parity.Parity
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * The facts that the iOS build must compute just as Android does (parity.tsv). Written anew when it is missing or with
 * -Dparity.write=true; else Android must still agree with it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])   // for Android's org.json
class ParityTest {
    private fun files() = Parity.Files(
        html = File("src/test/resources/winter.html").readText(),
        ski = File("src/main/assets/aletsch_ski.json").readText(),
        food = File("src/main/assets/aletsch_food.json").readText(),
        map = File("src/main/assets/aletsch_map.json").readText(),
        zones = File("src/main/assets/aletsch_protected.json").readText(),
        terrain = File("src/main/assets/aletsch_terrain.bin").readBytes(),
    )

    @Test
    fun `computes what iOS must compute`() {
        val lines = Parity.lines(files())
        val golden = File("src/test/resources/parity.tsv")
        if (!golden.exists() || System.getProperty("parity.write") == "true") golden.writeText(lines.joinToString("\n") + "\n")
        val bad = Parity.compare(golden.readLines().filter { it.isNotBlank() }, lines)
        assertEquals(bad.joinToString("\n"), 0, bad.size)
    }
}
