package de.aletschnavi.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import de.aletschnavi.app.data.hhmm
import de.aletschnavi.app.nav.Network
import de.aletschnavi.app.nav.Planner

/** Choosing a place: full screen, searchable, grouped by village; for the start also "my position". */
@Composable
fun PlacePicker(title: String, allowGps: Boolean, onPick: (String?) -> Unit, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            PlacePickerContent(title, allowGps, onPick, onDismiss, Modifier.systemBarsPadding().imePadding())
        }
    }
}

@Composable
fun PlacePickerContent(title: String, allowGps: Boolean, onPick: (String?) -> Unit, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    var search by remember { mutableStateOf("") }
    val f = Planner.norm(search)
    val places = Network.PLACES.filter { p -> f.isEmpty() || p.names.any { Planner.norm(it).contains(f) } }
        .groupBy { areaOfPlace(it.key) }.toSortedMap(compareBy { it.ordinal })
    Column(modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, contentDescription = "Schliessen") }
            Text(title, style = MaterialTheme.typography.headlineSmall)
        }
        OutlinedTextField(
            value = search, onValueChange = { search = it }, singleLine = true,
            leadingIcon = { Icon(Icons.Default.Search, null) }, placeholder = { Text("Ort suchen") },
            shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        )
        LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
            if (allowGps && f.isEmpty()) item {
                PlaceRow(name = "Mein Standort", others = "per GPS", leading = { Icon(AppIcons.MyLocation, null, Modifier.size(22.dp)) }) { onPick(null) }
            }
            places.forEach { (area, list) ->
                item(key = area.name) {
                    Text(
                        area.label, Modifier.padding(start = 20.dp, top = 18.dp, bottom = 4.dp),
                        style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                items(list.sortedBy { it.name }, key = { it.key }) { p ->
                    PlaceRow(name = p.name, others = p.names.drop(1).joinToString(", ").ifEmpty { null }, leading = null) { onPick(p.key) }
                }
            }
            if (places.isEmpty()) item {
                Text("Kein Ort mit «$search». Versuche einen Teil des Namens.", Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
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

/** A time of the day in steps of 15 minutes, from 5:00 to 23:45. */
@Composable
internal fun TimeDialog(title: String, initial: Int?, now: Int, noneLabel: String, onPick: (Int?) -> Unit, onDismiss: () -> Unit) {
    val start = (initial ?: ((now + 14) / 15 * 15)).coerceIn(300, 1425)
    var value by remember { mutableFloatStateOf(start.toFloat()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    hhmm(value.toInt()), style = MaterialTheme.typography.displaySmall.merge(Tabular),
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
                )
                Slider(value = value, onValueChange = { value = (it / 15).toInt() * 15f }, valueRange = 300f..1425f)
            }
        },
        confirmButton = { TextButton(onClick = { onPick(value.toInt()) }) { Text("Übernehmen") } },
        dismissButton = { TextButton(onClick = { onPick(null) }) { Text(noneLabel) } },
    )
}
