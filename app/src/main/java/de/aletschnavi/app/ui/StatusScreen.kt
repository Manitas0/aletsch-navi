@file:OptIn(ExperimentalMaterial3Api::class)

package de.aletschnavi.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import de.aletschnavi.app.data.Lift
import de.aletschnavi.app.data.Slope
import de.aletschnavi.app.data.Food
import de.aletschnavi.app.data.StatusParser
import de.aletschnavi.app.data.hhmm
import de.aletschnavi.app.nav.Network
import de.aletschnavi.app.nav.Planner
import java.time.LocalDate

/** What is open: the sledging run first, then lifts, slopes, the ways on foot and by sledge, and places to eat, by village. */
@Composable
fun StatusScreen(ui: Ui, startSection: Int = 0, onGoTo: (String) -> Unit = {}) {
    var section by rememberSaveable { mutableIntStateOf(startSection) }
    var onlyOpen by rememberSaveable { mutableStateOf(true) }
    val s = ui.snapshot?.status
    LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp)) {
        noticeOf(ui)?.let { text -> item { Notice(text); Spacer(Modifier.height(12.dp)) } }
        if (s == null) {
            item { Text(if (ui.loading) "Lade den Statusbericht …" else "Noch kein Statusbericht. Tippe oben auf Aktualisieren.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            return@LazyColumn
        }
        item { RunHero(s.run, s.km) }
        item { Spacer(Modifier.height(20.dp)) }
        item { Counts(ui) }
        item { Spacer(Modifier.height(20.dp)) }
        item {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                listOf("Lifte", "Pisten", "Wege", "Essen").forEachIndexed { i, label ->
                    SegmentedButton(
                        selected = section == i, onClick = { section = i }, shape = SegmentedButtonDefaults.itemShape(i, 4),
                        colors = SegmentedButtonDefaults.colors(activeContainerColor = MaterialTheme.colorScheme.tertiary, activeContentColor = MaterialTheme.colorScheme.onTertiary),
                    ) { Text(label) }
                }
            }
        }
        if (section != 3) item {
            Row(
                Modifier.fillMaxWidth().padding(top = 6.dp).toggleable(value = onlyOpen, role = Role.Switch, onValueChange = { onlyOpen = it }),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Nur was jetzt offen ist", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Switch(checked = onlyOpen, onCheckedChange = null)
            }
        }
        when (section) {
            0 -> liftItems(s.lifts, ui.now, ui.day.dayOfWeek.value, onlyOpen)
            1 -> slopeItems(s.slopes, ui.now, onlyOpen)
            2 -> wayItems(s.sleds, s.walks.map { Slope("", it.name, null, null, it.open) }, onlyOpen)
            else -> foodItems(ui.foods, ui.day, ui.now, onGoTo)
        }
        item { About() }
    }
}

/** The sledging run Fiescheralp – Lax: the reason this app began. */
@Composable
private fun RunHero(run: String, km: Double) {
    val trail = LocalTrail.current
    val (word, color) = when (run) {
        "open" -> "Offen" to trail.open
        "soon" -> "Bald offen" to trail.soon
        else -> "Zu" to MaterialTheme.colorScheme.onSurface
    }
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(20.dp))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp)).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(52.dp).background(MaterialTheme.colorScheme.tertiary, CircleShape), contentAlignment = Alignment.Center) {
            Icon(AppIcons.Sled, null, Modifier.size(28.dp), tint = MaterialTheme.colorScheme.onTertiary)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text("Schlittelpiste Fiescheralp–Lax", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(word, style = MaterialTheme.typography.headlineMedium, color = color)
        }
        Text(km(km), style = MaterialTheme.typography.titleMedium.merge(Tabular), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** How much is open now, in words and as a share. */
@Composable
private fun Counts(ui: Ui) {
    val s = ui.snapshot?.status ?: return
    val lifts = s.lifts.count { it.openAt(ui.now, ui.day.dayOfWeek.value) }
    val slopes = s.slopes.count { it.open }
    val ski = skiNow(ui.now)
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Share(Modifier.weight(1f), "$lifts von ${s.lifts.size}", "Liften offen", lifts, s.lifts.size)
        if (ski) Share(Modifier.weight(1f), "$slopes von ${s.slopes.size}", "Pisten offen, ${km(s.slopes.filter { it.open }.sumOf { it.km ?: 0.0 })}", slopes, s.slopes.size)
        else Share(Modifier.weight(1f), "Pisten", "offen von 9 bis 17 Uhr", 0, 1)
    }
}

@Composable
private fun Share(modifier: Modifier, value: String, label: String, part: Int, whole: Int) {
    Column(modifier) {
        Text(value, style = MaterialTheme.typography.titleLarge.merge(Tabular))
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(6.dp))
        LinearProgressIndicator(
            progress = { if (whole > 0) part.toFloat() / whole else 0f },
            modifier = Modifier.fillMaxWidth().height(6.dp),
            color = LocalTrail.current.open, trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            gapSize = 0.dp, drawStopIndicator = {},
        )
    }
}

private fun LazyListScope.areaHeader(label: String, key: String) {
    item(key = key) {
        Text(label, Modifier.padding(top = 20.dp, bottom = 4.dp), style = MaterialTheme.typography.titleMedium)
    }
}

private fun LazyListScope.empty(text: String) {
    item { Text(text, Modifier.padding(top = 16.dp), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
}

/** The state of a lift now: until when it runs, from when, or closed; a cable car from the valley by its timetable. */
private fun liftState(l: Lift, now: Int, day: Int): Pair<String, Boolean> {
    if (!l.open) return "zu" to false
    val sp = l.span ?: return valleyState(l.id, now, day) ?: (if (l.openAt(now, day)) "nach Fahrplan" to true else "Fahrplan prüfen" to false)
    return when {
        now < sp.first -> "ab ${hhmm(sp.first)}" to false
        now >= sp.last -> "zu seit ${hhmm(sp.last)}" to false
        else -> "bis ${hhmm(sp.last)}" to true
    }
}

private fun LazyListScope.liftItems(lifts: List<Lift>, now: Int, day: Int, onlyOpen: Boolean) {
    val shown = if (onlyOpen) lifts.filter { it.openAt(now, day) } else lifts
    if (shown.isEmpty()) return empty(if (lifts.isEmpty()) "Der Bericht nennt keine Lifte." else "Gerade ist kein Lift offen.")
    shown.groupBy(::areaOfLift).toSortedMap(compareBy { it.ordinal }).forEach { (area, list) ->
        areaHeader(area.label, "lifts-${area.name}")
        items(list, key = { "lift-" + it.id + it.name }) { l ->
            val (state, on) = liftState(l, now, day)
            StatusRow(
                badge = { Code(l.id, MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.onSurface) },
                name = liftName(l.name), meta = null, state = state, on = on,
            )
        }
    }
}

private fun LazyListScope.slopeItems(slopes: List<Slope>, now: Int, onlyOpen: Boolean) {
    val shown = if (onlyOpen) slopes.filter { it.open } else slopes
    // The report sets the slopes open each day at 9:00: before that none open says nothing about today.
    if (shown.isEmpty()) return empty(when {
        slopes.isEmpty() -> "Der Bericht nennt keine Pisten."
        now < Network.RUN_HOURS.first -> "Gerade ist keine Piste offen. Der Bericht gibt die Pisten um 9 Uhr frei."
        else -> "Heute ist keine Piste offen."
    })
    if (!skiNow(now)) empty("Pisten sind von 9 bis 17 Uhr offen und gesichert. Die Liste zeigt den Stand von heute.")
    shown.groupBy(::areaOfSlope).toSortedMap(compareBy { it.ordinal }).forEach { (area, list) ->
        areaHeader(area.label, "slopes-${area.name}")
        items(list, key = { "slope-" + it.id + it.name + it.km }) { p ->
            StatusRow(
                badge = { LevelCode(p) },
                name = p.name, meta = listOfNotNull(p.level, p.km?.let(::km)).joinToString(", ").ifEmpty { null },
                state = if (p.open) "offen" else "zu", on = p.open,
            )
        }
    }
}

private fun LazyListScope.wayItems(sleds: List<Slope>, walks: List<Slope>, onlyOpen: Boolean) {
    for ((title, list, icon) in listOf(Triple("Schlittelwege", sleds, AppIcons.Sled), Triple("Winterwanderwege", walks, AppIcons.Walk))) {
        val shown = if (onlyOpen) list.filter { it.open } else list
        areaHeader(title, "ways-$title")
        if (shown.isEmpty()) { empty(if (list.isEmpty()) "Der Bericht nennt keine." else "Gerade ist keiner offen."); continue }
        items(shown, key = { "way-" + title + it.id + it.name }) { w ->
            StatusRow(
                badge = { WayBadge(icon, if (icon == AppIcons.Walk) LocalTrail.current.walk else MaterialTheme.colorScheme.onSurfaceVariant) },
                name = (if (w.id.isNotEmpty()) "${w.id} " else "") + w.name, meta = w.km?.let(::km),
                state = if (w.open) "offen" else "zu", on = w.open,
            )
        }
    }
}

/** Places to eat by village; a tap plans the way there. */
private fun LazyListScope.foodItems(foods: List<Food>, day: LocalDate, now: Int, onGoTo: (String) -> Unit) {
    if (foods.isEmpty()) return empty("Keine Restaurants geladen.")
    empty("Tippe auf ein Restaurant, und die Navi plant den Weg dorthin. Öffnungszeiten laut OpenStreetMap, ohne Gewähr.")
    foods.sortedBy { Planner.fold(it.label) }.groupBy { areaOfPlace(it.place) }.toSortedMap(compareBy { it.ordinal }).forEach { (area, list) ->
        areaHeader(area.label, "food-${area.name}")
        items(list, key = { "food-" + it.id }) { f ->
            val now2 = foodNow(f, day, now)
            StatusRow(
                badge = { WayBadge(AppIcons.Restaurant, MaterialTheme.colorScheme.onSurfaceVariant) },
                name = f.label, meta = foodMeta(f), state = now2?.first, on = now2?.second == true,
                onClick = { onGoTo(f.key) }, action = "Weg dorthin planen",
            )
        }
    }
}

@Composable
private fun StatusRow(
    badge: @Composable () -> Unit, name: String, meta: String?, state: String?, on: Boolean,
    onClick: (() -> Unit)? = null, action: String? = null,
) {
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClickLabel = action, onClick = onClick) else Modifier)
            .heightIn(min = 52.dp).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.widthIn(min = 46.dp)) { badge() }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyLarge)
            meta?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        state?.let {
            Spacer(Modifier.width(8.dp))
            Text(
                it, style = MaterialTheme.typography.labelLarge.merge(Tabular),
                color = if (on) LocalTrail.current.open else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
private fun Code(text: String, bg: Color, fg: Color) {
    Box(Modifier.widthIn(min = 40.dp).background(bg, RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 4.dp), contentAlignment = Alignment.Center) {
        Text(text.ifEmpty { "–" }, style = MaterialTheme.typography.labelLarge, color = fg)
    }
}

/** A slope number on its level colour, as on the piste map; black slopes white on black. */
@Composable
private fun LevelCode(p: Slope) {
    val c = LevelColors.color(p.level)
    val ink = if (p.level == "schwarz") MaterialTheme.colorScheme.background else Color.White
    Code(p.id, c, if (p.level == null) MaterialTheme.colorScheme.background else ink)
}

@Composable
private fun WayBadge(icon: ImageVector, tint: Color) {
    Box(Modifier.size(40.dp, 30.dp).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(22.dp), tint = tint)
    }
}

@Composable
private fun About() {
    val uri = LocalUriHandler.current
    Column(Modifier.padding(top = 32.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Über die App", style = MaterialTheme.typography.titleMedium)
        Text(
            "Daten aus dem Statusbericht der Aletsch Arena, beim Öffnen und alle 15 Minuten. Pisten und Lifte auf der Karte, Restaurants und ihre Öffnungszeiten: " +
                "© OpenStreetMap-Mitwirkende (ODbL), Pistennummern abgeglichen mit dem Pistenplan der Aletsch Arena. " +
                "Stationen und Seilbahnen: BAV, swisstopo (swissTLM3D). Gelände (swissALTI3D): © swisstopo. " +
                "Winterwanderwege: ASTRA (SchweizMobil). Zug und Talbahnen: Fahrplan 2026/27 der Matterhorn Gotthard Bahn und der Aletsch Bahnen (opentransportdata.swiss). " +
                "Schutzgebiete: © BAFU, © Pro Natura. Keine offizielle App der Aletsch Arena. " +
                "Die Zeiten der Navi sind Schätzungen aus der Länge der Pisten und Wege; Zug und Talbahnen nach Fahrplan.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            "Schrift Barlow (SIL Open Font License), Icons aus Material Icons (Apache-Lizenz 2.0).",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedButton(onClick = { uri.openUri(StatusParser.URL) }) { Text("Statusbericht im Browser öffnen") }
        val context = LocalContext.current
        val version = remember { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() }
        version?.let { Text("Version $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}
