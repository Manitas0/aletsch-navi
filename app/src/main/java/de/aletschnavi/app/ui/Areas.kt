package de.aletschnavi.app.ui

import de.aletschnavi.app.data.Lift
import de.aletschnavi.app.data.Slope

/** The three villages of the Aletsch Arena, and the valley below them: how places, lifts and slopes are grouped. */
enum class Area(val label: String) {
    RIEDERALP("Riederalp"),
    BETTMERALP("Bettmeralp"),
    FIESCH("Fiesch-Eggishorn"),
    VALLEY("Im Tal"),
    OTHER("Weitere"),
}

fun areaOfPlace(key: String): Area = when (key) {
    "RA", "RF", "HF", "MF", "BS", "GR", "SO" -> Area.RIEDERALP
    "BA", "BE", "AM", "BH", "SB", "BI", "WB" -> Area.BETTMERALP
    "FA", "EH", "FL", "TA", "HM", "LU", "LX", "LO" -> Area.FIESCH
    else -> Area.VALLEY
}

/** The lift codes follow the villages: A to G Riederalp (with the cable cars from Mörel), H to Q Bettmeralp, R to Z Fiesch. */
fun areaOfLift(l: Lift): Area = when (l.id.firstOrNull()) {
    in 'A'..'G' -> Area.RIEDERALP
    in 'H'..'Q' -> Area.BETTMERALP
    in 'R'..'Z' -> Area.FIESCH
    else -> Area.OTHER
}

/** The slope numbers too: below 40 Riederalp, below 70 Bettmeralp, then Fiesch-Eggishorn. */
fun areaOfSlope(p: Slope): Area {
    val n = p.id.takeWhile { it.isDigit() }.toIntOrNull() ?: return Area.OTHER
    return when {
        n < 40 -> Area.RIEDERALP
        n < 70 -> Area.BETTMERALP
        else -> Area.FIESCH
    }
}

/** The groups in the order of the areas, west to east. */
fun <V> Map<Area, V>.byArea(): Map<Area, V> = entries.sortedBy { it.key.ordinal }.associate { it.key to it.value }
