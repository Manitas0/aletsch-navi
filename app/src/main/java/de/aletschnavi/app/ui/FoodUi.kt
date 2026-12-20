package de.aletschnavi.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.aletschnavi.app.data.Food
import de.aletschnavi.app.data.OpeningHours
import de.aletschnavi.app.data.hhmm
import de.aletschnavi.app.nav.Network
import de.aletschnavi.app.nav.Planner
import de.aletschnavi.app.data.Day

/** A closing time: midnight is "24:00", later ones are the next day's. */
fun closing(m: Int): String = if (m == 1440) "24:00" else hhmm(m)

/** What OpenStreetMap says about [food] now, in a few words, and whether it is open; null where it says nothing. */
fun foodNow(food: Food, day: Day, now: Int): Pair<String, Boolean>? = when (val s = openAt(food, day, now)) {
    is OpeningHours.State.Open -> "bis ${closing(s.until)}" to true
    is OpeningHours.State.Closed -> (s.opens?.let { "ab ${hhmm(it)}" } ?: "zu") to false
    else -> null
}

/** The kind, the cuisine and the walk from the station: "Restaurant, regional, 2 Min ab Bettmeralp". */
fun foodMeta(food: Food): String =
    listOfNotNull(food.kind, food.cuisineText, "${food.walk} Min ab ${Network.name(food.place)}").joinToString(", ")

/** Finds places to eat by their name, kind, cuisine or station. */
fun foodMatches(food: Food, search: String): Boolean {
    val f = Planner.norm(search)
    if (f.isEmpty()) return true
    val words = listOfNotNull(food.label, food.kind, food.cuisineText) + (Network.BY_KEY[food.place]?.names ?: emptyList())
    return words.any { Planner.norm(it).contains(f) }
}

@Composable
fun FoodRow(food: Food, state: Pair<String, Boolean>?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 56.dp).padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
            Icon(AppIcons.Restaurant, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(food.label, style = MaterialTheme.typography.bodyLarge)
            Text(foodMeta(food), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        state?.let { (text, open) ->
            Spacer(Modifier.width(8.dp))
            Text(
                text, style = MaterialTheme.typography.labelLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold).merge(Tabular),
                color = if (open) LocalTrail.current.open else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    Hair(Modifier.padding(start = 20.dp, end = 20.dp))
}
