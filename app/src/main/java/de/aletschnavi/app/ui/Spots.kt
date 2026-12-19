package de.aletschnavi.app.ui

import de.aletschnavi.app.data.Food
import de.aletschnavi.app.data.OpeningHours
import de.aletschnavi.app.nav.Network
import java.time.LocalDate

/** A place to go: a station of the network, or a place to eat near one, reached on foot in [walk] minutes from [place]. */
data class Spot(val key: String, val name: String, val place: String, val walk: Int, val food: Food? = null)

/** Finds stations by their key ("BH") and places to eat by theirs ("F:n9344521444"). */
class Spots(val foods: List<Food>) {
    private val byKey = foods.associateBy { it.key }

    fun of(key: String?): Spot? = when {
        key == null -> null
        key.startsWith(Food.KEY) -> byKey[key]?.let { Spot(key, it.label, it.place, it.walk, it) }
        key in Network.BY_KEY -> Spot(key, Network.name(key), key, 0)
        else -> null
    }

    fun isKnown(key: String?) = of(key) != null
}

/** Whether [food] is open on [day] at minute [minute] of the day, by OpenStreetMap; null where the hours are not known. */
fun openAt(food: Food, day: LocalDate, minute: Int): OpeningHours.State? {
    val oh = food.openingHours ?: return null
    // Times past midnight belong to the day before (a route can end after midnight only in theory).
    return oh.at(day.dayOfWeek.value, day.monthValue, minute.coerceIn(0, 1439))
}
