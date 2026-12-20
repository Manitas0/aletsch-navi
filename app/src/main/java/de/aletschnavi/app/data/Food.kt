package de.aletschnavi.app.data

import de.aletschnavi.app.platform.readAsset
import org.json.JSONObject
import kotlin.math.roundToInt

/**
 * A place to eat or drink, from OpenStreetMap (© OpenStreetMap contributors, ODbL): [meters] on foot from the station
 * [place] of the network. [label] tells apart places of the same name.
 */
data class Food(
    val id: String, val name: String, val kind: String, val lat: Double, val lon: Double,
    val place: String, val meters: Int, val hours: String?, val cuisine: String?, val label: String = name,
) {
    val key: String get() = KEY + id

    /** On foot from the station, about 70 metres a minute, at least a minute. */
    val walk: Int get() = maxOf(1, (meters / 70.0).roundToInt())

    val openingHours: OpeningHours? by lazy { hours?.let(OpeningHours::parse) }

    /** The cuisine in German words: "regional", "Pizza", "italienisch". */
    val cuisineText: String? get() = cuisine?.split(";")?.joinToString(", ") { CUISINE[it] ?: it }

    companion object {
        const val KEY = "F:"
        private val CUISINE = mapOf("pizza" to "Pizza", "italian" to "italienisch", "cake" to "Kuchen", "regional" to "regional", "burger" to "Burger")
    }
}

object FoodData {
    /** From the app's files; [context] is the Android Context (nothing on iOS). */
    fun load(context: Any?, placeName: (String) -> String): List<Food> = runCatching {
        parse(readAsset(context, "aletsch_food.json").decodeToString(), placeName)
    }.getOrDefault(emptyList())

    fun parse(json: String, placeName: (String) -> String): List<Food> {
        val a = JSONObject(json).getJSONArray("food")
        val list = (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            Food(
                id = o.getString("id"), name = o.getString("name"), kind = o.getString("kind"),
                lat = o.getDouble("lat"), lon = o.getDouble("lon"), place = o.getString("place"), meters = o.getInt("meters"),
                hours = o.optString("hours").ifEmpty { null }, cuisine = o.optString("cuisine").ifEmpty { null },
            )
        }
        // Two "Alpina" and two "Edelweiss": the station tells them apart.
        val twice = list.groupingBy { it.name }.eachCount().filterValues { it > 1 }.keys
        return list.map { f -> if (f.name in twice) f.copy(label = "${f.name} (${placeName(f.place)})") else f }
    }
}
