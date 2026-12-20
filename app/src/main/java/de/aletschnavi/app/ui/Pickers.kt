package de.aletschnavi.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.time.LocalDate
import de.aletschnavi.app.data.Food
import de.aletschnavi.app.data.hhmm
import de.aletschnavi.app.nav.Network
import de.aletschnavi.app.nav.Planner

/** Choosing a place: full screen, searchable, grouped by village; for the start also "my position"; places to eat on their own tab. */
@Composable
fun PlacePicker(
    title: String, allowGps: Boolean, foods: List<Food>, day: LocalDate, now: Int,
    onPick: (String?) -> Unit, onDismiss: () -> Unit, initialFood: Boolean = false,
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            PlacePickerContent(title, allowGps, foods, day, now, onPick, onDismiss, Modifier.systemBarsPadding().imePadding(), initialFood)
        }
    }
}

@Composable
fun PlacePickerContent(
    title: String, allowGps: Boolean, foods: List<Food>, day: LocalDate, now: Int,
    onPick: (String?) -> Unit, onDismiss: () -> Unit, modifier: Modifier = Modifier, initialFood: Boolean = false,
) {
    var search by remember { mutableStateOf("") }
    var food by remember { mutableStateOf(initialFood && foods.isNotEmpty()) }
    val f = Planner.norm(search)
    val places = if (food) emptyMap() else Network.PLACES.filter { p -> !p.hub && (f.isEmpty() || p.names.any { Planner.norm(it).contains(f) }) }
        .groupBy { areaOfPlace(it.key) }.toSortedMap(compareBy { it.ordinal })
    // On the tab of the places, a name that is no place may still be a restaurant.
    val eats = when {
        food -> foods.filter { foodMatches(it, search) }
        f.isNotEmpty() && places.isEmpty() -> foods.filter { foodMatches(it, search) }
        else -> emptyList()
    }.sortedBy { Planner.fold(it.label) }.groupBy { areaOfPlace(it.place) }.toSortedMap(compareBy { it.ordinal })
    Column(modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, contentDescription = "Schliessen") }
            Text(title, style = MaterialTheme.typography.headlineSmall)
        }
        if (foods.isNotEmpty()) Tabs(listOf("Orte", "Essen & Trinken"), if (food) 1 else 0, onSelect = { food = it == 1 }, Modifier.padding(horizontal = 16.dp))
        OutlinedTextField(
            value = search, onValueChange = { search = it }, singleLine = true,
            leadingIcon = { Icon(Icons.Default.Search, null) },
            placeholder = { Text(if (food) "Name, Pizza, Bar oder Ort" else "Ort suchen") },
            shape = RoundedCornerShape(4.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.onSurface, unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                cursorColor = MaterialTheme.colorScheme.onSurface,
            ),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        )
        LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
            if (allowGps && f.isEmpty() && !food) item {
                PlaceRow(name = "Mein Standort", others = "per GPS", leading = { Icon(AppIcons.MyLocation, null, Modifier.size(22.dp)) }) { onPick(null) }
            }
            places.forEach { (area, list) ->
                item(key = area.name) { AreaTitle(area.label) }
                items(list.sortedBy { it.name }, key = { it.key }) { p ->
                    PlaceRow(name = p.name, others = p.names.drop(1).joinToString(", ").ifEmpty { null }, leading = null) { onPick(p.key) }
                }
            }
            if (food && f.isEmpty()) item {
                Text(
                    "Öffnungszeiten laut OpenStreetMap, ohne Gewähr. Bei manchen fehlen sie.",
                    Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            eats.forEach { (area, list) ->
                item(key = "food-" + area.name) { AreaTitle(if (food) area.label else "Essen & Trinken, ${area.label}") }
                items(list, key = { it.key }) { e -> FoodRow(e, foodNow(e, day, now)) { onPick(e.key) } }
            }
            if (places.isEmpty() && eats.isEmpty()) item {
                Text(
                    if (food) "Nichts mit «$search». Suche nach einem Namen, «Pizza», «Bar» oder einem Ort." else "Kein Ort mit «$search». Versuche einen Teil des Namens.",
                    Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun AreaTitle(label: String) {
    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp)) {
        Text(label, Modifier.padding(bottom = 6.dp), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
        Box(Modifier.fillMaxWidth().height(2.dp).background(MaterialTheme.colorScheme.onSurface))
    }
}

@Composable
private fun PlaceRow(name: String, others: String?, leading: (@Composable () -> Unit)?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 56.dp).padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) { leading() }
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyLarge)
            others?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
    HorizontalDivider(Modifier.padding(start = 20.dp), color = MaterialTheme.colorScheme.outlineVariant)
}

/** A time of the day in steps of 15 minutes, from 5:00 to 23:45: a slider for the hour, a step back or on for the quarter. */
@Composable
internal fun TimeDialog(title: String, initial: Int?, now: Int, noneLabel: String, onPick: (Int?) -> Unit, onDismiss: () -> Unit) {
    val start = (initial ?: ((now + 14) / 15 * 15)).coerceIn(300, 1425)
    var value by remember { mutableFloatStateOf(start.toFloat()) }
    val ink = MaterialTheme.colorScheme.onSurface
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 12.dp)) {
                Text(title, style = MaterialTheme.typography.titleLarge)
                Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    StepButton(AppIcons.Minus, "15 Minuten früher", enabled = value > 300f) { value = (value - 15f).coerceAtLeast(300f) }
                    Text(
                        hhmm(value.toInt()), Modifier.weight(1f), style = MaterialTheme.typography.displayMedium.merge(Tabular),
                        textAlign = TextAlign.Center,
                    )
                    StepButton(Icons.Default.Add, "15 Minuten später", enabled = value < 1425f) { value = (value + 15f).coerceAtMost(1425f) }
                }
                Slider(
                    value = value, onValueChange = { value = (it / 15).toInt() * 15f }, valueRange = 300f..1425f,
                    colors = SliderDefaults.colors(thumbColor = ink, activeTrackColor = ink, inactiveTrackColor = MaterialTheme.colorScheme.outlineVariant),
                )
                Row(Modifier.fillMaxWidth()) {
                    Text("5:00", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium.merge(Tabular), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("23:45", style = MaterialTheme.typography.labelMedium.merge(Tabular), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Row(Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { onPick(null) }, colors = ButtonDefaults.textButtonColors(contentColor = ink)) { Text(noneLabel, style = MaterialTheme.typography.labelLarge) }
                    Spacer(Modifier.weight(1f))
                    MainButton("Übernehmen", onClick = { onPick(value.toInt()) })
                }
            }
        }
    }
}

/** A square step of a quarter of an hour. */
@Composable
private fun StepButton(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick, enabled = enabled, shape = RoundedCornerShape(4.dp), color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.size(48.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = label, tint = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline)
        }
    }
}
