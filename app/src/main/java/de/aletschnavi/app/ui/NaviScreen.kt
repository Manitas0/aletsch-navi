@file:OptIn(ExperimentalLayoutApi::class)

package de.aletschnavi.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.selected
import androidx.compose.material3.RadioButton
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.aletschnavi.app.data.Food
import de.aletschnavi.app.data.OpeningHours
import de.aletschnavi.app.data.Slope
import de.aletschnavi.app.data.hhmm
import de.aletschnavi.app.nav.Kind
import de.aletschnavi.app.nav.LatLon
import de.aletschnavi.app.nav.Levels
import de.aletschnavi.app.nav.Network
import de.aletschnavi.app.nav.Means
import de.aletschnavi.app.nav.Plan
import de.aletschnavi.app.nav.Step
import de.aletschnavi.app.nav.Where

/** The route: from where, to where, with which options, and the way there drawn like a line on a transit map. */
@Composable
fun NaviScreen(
    ui: Ui, act: UiActions, askGps: () -> Unit, askAlerts: () -> Unit, showStatus: () -> Unit,
    heightAt: (LatLon) -> Int? = { null },
) {
    var pick by rememberSaveable { mutableStateOf<String?>(null) }   // "start", "goal" or "via"; "-food" opens the places to eat
    var time by rememberSaveable { mutableStateOf<String?>(null) }   // "depart" or "arrive"
    LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp)) {
        noticeOf(ui)?.let { text -> item { Notice(text); Spacer(Modifier.height(16.dp)) } }
        item { RunLine(ui, showStatus) }
        item { Spacer(Modifier.height(16.dp)) }
        item { Journey(ui, act, onPick = { pick = it }, askGps = askGps, heightAt = heightAt) }
        item { Spacer(Modifier.height(12.dp)) }
        item { Options(ui, act, onTime = { time = it }) }
        item { Spacer(Modifier.height(28.dp)) }
        result(ui, act, askAlerts, onPick = { pick = it })
    }
    pick?.let { pickWhat ->
        val which = pickWhat.substringBefore("-")
        PlacePicker(
            title = when (pickWhat) { "start", "start-food" -> "Von wo?"; "via" -> "Über welchen Ort?"; "via-food" -> "Wo einkehren?"; else -> "Wohin?" },
            allowGps = which == "start",
            foods = ui.foods, day = ui.day, now = ui.now, initialFood = pickWhat.endsWith("-food"),
            onPick = { key ->
                act.update { q ->
                    when (which) {
                        "start" -> q.copy(start = key)
                        // A place to eat on the way: an hour, to start with.
                        "via" -> q.copy(via = key, viaStay = if (key?.startsWith(Food.KEY) == true && q.viaStay == 0) 60 else q.viaStay)
                        else -> q.copy(goal = key)
                    }
                }
                pick = null
            },
            onDismiss = { pick = null },
        )
    }
    time?.let { which ->
        TimeDialog(
            title = if (which == "depart") "Abfahrt" else "Ankunft spätestens",
            initial = if (which == "depart") ui.departAt else ui.query.arriveBy,
            now = ui.now,
            noneLabel = if (which == "depart") "Jetzt" else "Keine",
            onPick = { m -> act.update { q -> if (which == "depart") q.copy(departAt = m) else q.copy(arriveBy = m) }; time = null },
            onDismiss = { time = null },
        )
    }
}

@Composable
internal fun Notice(text: String) = Note(text, mark = Mark.WARN)

/** The sledging run in one line, like a row of a timetable; a tap shows everything that is open. */
@Composable
private fun RunLine(ui: Ui, showStatus: () -> Unit) {
    val s = ui.snapshot?.status ?: return
    val trail = LocalTrail.current
    val (word, color) = when (s.run) {
        "open" -> "offen" to trail.open
        "soon" -> "bald offen" to trail.soon
        else -> "zu" to MaterialTheme.colorScheme.onSurface
    }
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = "Was offen ist", onClick = showStatus).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(AppIcons.Sled, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(8.dp))
        Text("Schlittelpiste Fiescheralp–Lax", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(word, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = color)
    }
}

// ---------- from, to, options ----------

/**
 * From and to as a Swiss signpost: the white plate with the name of where you stand and its height, and under it the
 * yellow arrows to the stop on the way and to the goal, each with the time it takes to get there.
 */
@Composable
private fun Journey(ui: Ui, act: UiActions, onPick: (String) -> Unit, askGps: () -> Unit, heightAt: (LatLon) -> Int?) {
    val q = ui.query
    val gpsStart = q.start == null
    val pickStart = { onPick(if (ui.startSpot?.food != null) "start-food" else "start") }
    // The height where you start: of the station, the place to eat, or where the GPS has you.
    val height = when {
        !gpsStart -> ui.startSpot?.let { sp -> sp.food?.let { heightAt(LatLon(it.lat, it.lon)) } ?: Network.BY_KEY[sp.place]?.points?.firstOrNull()?.let(heightAt) }
        ui.startKey != null -> ui.location?.let(heightAt)
        else -> null
    }
    val leave = ui.departAt ?: ui.now
    val route = (ui.plan as? Plan.Route)?.takeIf { ui.startKey != null && (it.steps.isNotEmpty() || it.pauses.isNotEmpty()) }
    Column(Modifier.fillMaxWidth()) {
        PlacePlate(
            name = when {
                !gpsStart -> ui.startSpot?.name ?: "Start wählen"
                else -> ui.startNote ?: if (ui.gpsAllowed) "Suche GPS …" else "Mein Standort oder ein Ort"
            },
            detail = height?.let { "$it m" },
            onClick = pickStart,
            note = when {
                !gpsStart -> ui.startSpot?.food?.let { "${it.kind} bei ${Network.name(it.place)}" }
                ui.accuracy != null && ui.accuracy > 50 && ui.accuracy <= ROUGH_METERS -> "GPS ungenau, ± ${ui.accuracy.toInt()} m"
                else -> null
            },
            leading = if (ui.startFromGps || (gpsStart && ui.gpsAllowed)) AppIcons.MyLocation else null,
            muted = gpsStart && ui.startKey == null,
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Start ändern" },
        )
        if (gpsStart && (!ui.gpsAllowed || ui.roughOnly)) {
            MainButton(
                if (!ui.gpsAllowed) "GPS verwenden" else "Genaue Ortung erlauben", onClick = askGps,
                modifier = Modifier.padding(top = 8.dp), icon = AppIcons.MyLocation,
            )
        }
        Spacer(Modifier.height(6.dp))
        // The stop on the way first, as a signpost names the nearer goal above the farther one.
        ui.viaSpot?.let { via ->
            SignPlate(
                title = via.name, time = ui.pause?.let { span((it.arrive - leave).coerceAtLeast(0)) },
                onClick = { onPick(if (via.food != null) "via-food" else "via") },
                icon = if (via.food != null) AppIcons.Restaurant else null, height = 52.dp, big = false, wide = true,
                modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                trailing = {
                    IconButton(onClick = { act.update { it.copy(via = null, viaStay = 0) } }, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Zwischenziel entfernen", Modifier.size(20.dp))
                    }
                },
            )
        }
        SignPlate(
            title = ui.goalSpot?.name ?: "Wohin?",
            time = route?.let { span(((ui.arrival ?: it.end) - leave).coerceAtLeast(0)) },
            onClick = { onPick(if (ui.goalSpot?.food != null) "goal-food" else "goal") },
            note = ui.goalSpot?.food?.let { "${it.kind} bei ${Network.name(it.place)}" },
            icon = if (ui.goalSpot?.food != null) AppIcons.Restaurant else null, wide = true,
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Ziel: " + (ui.goalSpot?.name ?: "wählen") },
        )
        if (q.goal != null && ui.viaSpot == null) AddVia(ui.foods.isNotEmpty(), onPick)
    }
}

/** The options as small boxes that wrap: times, the pause on the way, what the route may use, the pace. */
@Composable
private fun Options(ui: Ui, act: UiActions, onTime: (String) -> Unit) {
    val q = ui.query
    var paceMenu by remember { mutableStateOf(false) }
    var meansMenu by remember { mutableStateOf(false) }
    var stayMenu by remember { mutableStateOf(false) }
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OptionChip(ui.departAt?.let { "Ab ${hhmm(it)}" } ?: "Jetzt", onClick = { onTime("depart") }, leading = AppIcons.Clock, selected = ui.departAt != null)
        OptionChip(q.arriveBy?.let { "Ankunft bis ${hhmm(it)}" } ?: "Ankunft bis …", onClick = { onTime("arrive") }, selected = q.arriveBy != null)
        // The pause on the way: none, or from a quarter of an hour to three hours.
        if (ui.viaSpot != null) Box {
            OptionChip(if (q.viaStay > 0) "${span(q.viaStay)} Pause" else "Ohne Pause", onClick = { stayMenu = true }, leading = AppIcons.Clock, trailing = AppIcons.ExpandMore)
            DropdownMenu(expanded = stayMenu, onDismissRequest = { stayMenu = false }) {
                listOf(0, 15, 30, 45, 60, 90, 120, 180).forEach { m ->
                    DropdownMenuItem(text = { Text(if (m == 0) "Ohne Pause" else "${span(m)} Pause") }, onClick = { act.update { it.copy(viaStay = m) }; stayMenu = false })
                }
            }
        }
        // What the route may use: lifts always; runs (and which), the train and the winter walks as chosen.
        Box {
            OptionChip(meansLabel(q.means, q.levels), onClick = { meansMenu = true }, leading = AppIcons.Gondola, trailing = AppIcons.ExpandMore)
            DropdownMenu(expanded = meansMenu, onDismissRequest = { meansMenu = false }) {
                MeansItems(
                    q.means, q.levels,
                    onToggle = { m -> act.update { it.copy(means = if (m in it.means) it.means - m else it.means + m) } },
                    onLevels = { l -> act.update { it.copy(levels = l) } },
                )
            }
        }
        Box {
            OptionChip("Tempo ${q.pace.label.lowercase()}", onClick = { paceMenu = true }, trailing = AppIcons.ExpandMore)
            DropdownMenu(expanded = paceMenu, onDismissRequest = { paceMenu = false }) {
                Pace.entries.forEach { p -> DropdownMenuItem(text = { Text(p.label) }, onClick = { act.update { it.copy(pace = p) }; paceMenu = false }) }
            }
        }
    }
}

/** "Lifte & Pisten", "Lifte, blaue Pisten & Zug", "Nur Lifte". */
fun meansLabel(means: Set<Means>, levels: Levels = Levels.ALL): String {
    val parts = listOf("Lifte") + Means.entries.filter { it in means }.map {
        if (it != Means.SKI) it.short else when (levels) { Levels.ALL -> "Pisten"; Levels.NO_BLACK -> "Pisten ohne Schwarz"; Levels.BLUE -> "blaue Pisten" }
    }
    return if (parts.size == 1) "Nur Lifte" else parts.dropLast(1).joinToString(", ") + " & " + parts.last()
}

/**
 * The means to tick, each with a word on what it is, and under the runs which of them; the menu stays open, so several
 * can change at once.
 */
@Composable
fun MeansItems(means: Set<Means>, levels: Levels, onToggle: (Means) -> Unit, onLevels: (Levels) -> Unit) {
    Text(
        "Lifte und Talbahnen nimmt die Navi immer. Dazu:", Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Means.entries.forEach { m ->
        val on = m in means
        DropdownMenuItem(
            text = {
                Column {
                    Text(m.label, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        when (m) {
                            Means.SKI -> "Ski fahren"
                            Means.TRAIN -> "Mörel, Betten, Lax, Fiesch"
                            Means.WALK -> "Zu Fuss, 20 bis 60 Min"
                        },
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            leadingIcon = { Checkbox(checked = on, onCheckedChange = null) },
            onClick = { onToggle(m) },
            modifier = Modifier.semantics { toggleableState = ToggleableState(on); role = Role.Checkbox },
        )
        // Which runs: all, none black, only blue.
        if (m == Means.SKI && on) Levels.entries.forEach { l ->
            DropdownMenuItem(
                text = { Text(l.label, style = MaterialTheme.typography.bodyLarge) },
                leadingIcon = { RadioButton(selected = levels == l, onClick = null) },
                onClick = { onLevels(l) },
                modifier = Modifier.padding(start = 28.dp).semantics { selected = levels == l; role = Role.RadioButton },
                contentPadding = PaddingValues(horizontal = 12.dp),
            )
        }
    }
}

/** No stop on the way yet: one for a place, or one to eat. */
@Composable
private fun AddVia(hasFood: Boolean, onPick: (String) -> Unit) {
    FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OptionChip("Zwischenziel", onClick = { onPick("via") }, leading = Icons.Default.Add)
        if (hasFood) OptionChip("Einkehren", onClick = { onPick("via-food") }, leading = AppIcons.Restaurant)
    }
}

// ---------- the result ----------

internal enum class Tone { GOOD, WARN, BAD }

/** The answer at a glance: when you arrive ([time]), and whether that works ([pill]). */
internal data class Verdict(val time: Int?, val pill: String, val tone: Tone, val meta: String?, val addMeans: Set<Means>? = null)

/** "mit dem Zug", "zu Fuss", "über Pisten", joined: "mit dem Zug und zu Fuss". */
private fun meansWay(add: Set<Means>): String = add.sortedBy { it.ordinal }.joinToString(" und ") {
    when (it) { Means.SKI -> "über Pisten"; Means.TRAIN -> "mit dem Zug"; Means.WALK -> "zu Fuss" }
}

internal fun verdictOf(ui: Ui): Verdict? {
    val q = ui.query
    return when (val p = ui.plan ?: return null) {
        // Out of reach only with what you chose to use: say what else would get you there, and when.
        is Plan.Shut if ui.needs != null -> Verdict(
            null, "Nur ${meansWay(ui.needs)} erreichbar", Tone.WARN,
            ui.altArrival?.let { "Mit ${ui.needs.sortedBy { m -> m.ordinal }.joinToString(" und ") { m -> m.label }} bist du um ${hhmm(it)} da." },
            addMeans = ui.needs,
        )
        is Plan.Shut -> Verdict(
            // With a pause on the way that is what fails: without it, the goal would be reached.
            null, when {
                ui.pause != null -> "Pause zu lang"
                ui.departAt == null -> "Jetzt nicht erreichbar"
                else -> "Um ${hhmm(ui.departAt)} nicht erreichbar"
            }, Tone.BAD,
            p.why.replace(" → ", " – ").replace(Regex("^Zu: "), "Geschlossen: "),
        )
        is Plan.Route -> {
            val by = q.arriveBy
            val spare = p.spare
            val end = ui.arrival ?: p.end
            val tight = if (spare < 30) "Ein Lift schliesst bald nach dir." else null
            // How long it takes stands on the goal's plate; here only what that does not say.
            val trip: String? = null
            when {
                p.steps.isEmpty() && p.pauses.isEmpty() && end <= ui.now + 1 -> Verdict(null, "Du bist da", Tone.GOOD, null)
                p.steps.isEmpty() && p.pauses.isEmpty() -> Verdict(end, "Gleich da", Tone.GOOD, trip)
                by != null && end > by -> Verdict(
                    end, "${end - by} Min zu spät", Tone.BAD,
                    // With a shorter pause it can still work.
                    ui.pause?.takeIf { it.minutes > 0 && it.latest != null && it.latest - it.arrive < it.minutes }
                        ?.let { "Mit höchstens ${it.latest!! - it.arrive} Min Pause schaffst du ${hhmm(by)}." }
                        ?: "Ankunft bis ${hhmm(by)} geht nicht.",
                )
                // The way works, but the restaurant at the goal is closed then.
                ui.goalOpen is OpeningHours.State.Closed -> Verdict(
                    end, "Bei Ankunft zu", Tone.WARN,
                    ui.goalOpen.opens?.let { "Öffnet laut OpenStreetMap um ${hhmm(it)}." } ?: "Laut OpenStreetMap heute nicht mehr offen.",
                )
                by != null && by - end < 10 -> Verdict(end, "Knapp", Tone.WARN, "Nur ${by - end} Min vor ${hhmm(by)}." + (tight?.let { " $it" } ?: ""))
                by != null -> Verdict(end, "Schaffst du", if (spare < 30) Tone.WARN else Tone.GOOD, "${by - end} Min vor ${hhmm(by)}." + (tight?.let { " $it" } ?: ""))
                // The first lift or train leaves only much later (at night, early in the morning).
                p.steps.firstOrNull()?.let { it.wait >= 60 } == true ->
                    Verdict(end, "Erst ab ${hhmm(p.steps.first().dep)}", Tone.WARN, trip)
                spare >= 30 -> Verdict(end, "Schaffst du", Tone.GOOD, trip)
                else -> Verdict(end, "Knapp", Tone.WARN, "Nur $spare Min, bevor ein Lift schliesst.")
            }
        }
    }
}

private fun LazyListScope.result(ui: Ui, act: UiActions, askAlerts: () -> Unit, onPick: (String) -> Unit) {
    val q = ui.query
    val plan = ui.plan
    when {
        ui.snapshot == null -> item { Hint(if (ui.loading) "Lade den Statusbericht …" else "Noch kein Statusbericht. Tippe oben auf Aktualisieren.") }
        q.goal == null -> item { GoalIdeas(act, hasFood = ui.foods.isNotEmpty()) { onPick("goal-food") } }
        ui.startKey == null -> item {
            Hint(
                when {
                    !ui.gpsAllowed -> "Wähle einen Start oder erlaube GPS."
                    !ui.locationOn -> "Der Standort ist am Handy ausgeschaltet. Schalte ihn ein oder wähle einen Start."
                    ui.where is Where.Far -> "Du bist nicht im Skigebiet. Wähle einen Start."
                    ui.accuracy != null && ui.accuracy > ROUGH_METERS ->
                        if (ui.roughOnly) "Mit dem ungefähren Standort weiss die App nicht, wo du genau bist. Erlaube die genaue Ortung oder wähle einen Start."
                        else "Das GPS ist noch ungenau. Warte kurz oder wähle einen Start."
                    else -> "Warte auf GPS oder wähle einen Start."
                },
            )
        }
        else -> {
            verdictOf(ui)?.let { v -> item { VerdictBlock(v, act) } }
            if (plan is Plan.Route) {
                item { Spacer(Modifier.height(20.dp)); Hair(); Spacer(Modifier.height(16.dp)) }
                routeItems(ui, plan)
                item {
                    Text(
                        "Zeiten sind Schätzungen, Warten auf Öffnungszeiten eingerechnet; Bahnen nach Fahrplan.",
                        Modifier.padding(top = 16.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
    // Warnings planned earlier stay in view, and can be switched off, whatever the route shows now.
    val route = (plan as? Plan.Route)?.takeIf { ui.startKey != null && q.goal != null && it.steps.isNotEmpty() }
    if ((route != null && canWarn(ui, route)) || ui.alerts != null) item { Spacer(Modifier.height(16.dp)); AlertsRow(ui, route, act, askAlerts) }
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Without a goal: what the navi does, and a few goals to start from, as small signposts. */
@Composable
private fun GoalIdeas(act: UiActions, hasFood: Boolean, onFood: () -> Unit) {
    Column {
        Text("Ziele", style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(10.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("BH", "EH", "MF", "FA", "BA", "RA").forEach { key ->
                SignPlate(Network.name(key), null, onClick = { act.update { it.copy(goal = key) } }, height = 40.dp, big = false)
            }
        }
        if (hasFood) OptionChip("Restaurant suchen", onClick = onFood, leading = AppIcons.Restaurant, modifier = Modifier.padding(top = 12.dp))
        Spacer(Modifier.height(20.dp))
        Hint("Die Navi plant nur über Lifte und Pisten, die gerade offen sind. Zug und Winterwanderwege kannst du oben dazunehmen.")
    }
}

/** The answer at a glance: when you arrive, and whether that works; or, with no way, what fails and what would help. */
@Composable
private fun VerdictBlock(v: Verdict, act: UiActions) {
    val mark = when (v.tone) { Tone.GOOD -> Mark.GOOD; Tone.WARN -> Mark.WARN; Tone.BAD -> Mark.BAD }
    if (v.time == null) {
        // Nothing to arrive at: the verdict itself is the headline.
        Note(
            v.meta, title = v.pill, mark = mark,
            action = v.addMeans?.let { add ->
                { MainButton(add.sortedBy { it.ordinal }.joinToString(" und ") { it.label } + " dazunehmen", onClick = { act.update { it.copy(means = it.means + add) } }) }
            },
        )
        return
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        Column(Modifier.weight(1f)) {
            Text("Ankunft", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(hhmm(v.time), style = MaterialTheme.typography.displaySmall.merge(Tabular))
        }
        Row(Modifier.padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                when (v.tone) { Tone.GOOD -> Icons.Default.Check; Tone.WARN -> Icons.Default.Warning; Tone.BAD -> Icons.Default.Close },
                null, Modifier.size(20.dp), tint = markColor(mark),
            )
            Spacer(Modifier.width(6.dp))
            Text(v.pill, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = markColor(mark))
        }
    }
    v.meta?.let { Text(it, Modifier.padding(top = 2.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
}

// ---------- the route as a line ----------

private enum class Line { RUN, LIFT, TRAIN, WALK, FOOT }

private enum class NoteTone { MUTED, GOOD, WARN, BAD }

/** A line under a stop: the pause, the walk to a place to eat, its hours. */
private data class Note(val text: String, val tone: NoteTone = NoteTone.MUTED)

/** What the hours of a place to eat say about the minutes [from] to [to] there. */
private fun hoursNote(state: OpeningHours.State?, from: Int, to: Int): Note? = when (state) {
    null, OpeningHours.State.Unknown -> null
    is OpeningHours.State.Closed -> Note(
        "Laut OpenStreetMap um ${hhmm(from)} geschlossen" + (state.opens?.let { ", öffnet ${hhmm(it)}" } ?: ""), NoteTone.BAD,
    )
    is OpeningHours.State.Open -> if (state.until < to) Note("Schliesst laut OpenStreetMap schon um ${closing(state.until)}", NoteTone.WARN)
        else Note("Offen bis ${closing(state.until)}")
}

/** The stop on the way with its pause, the walk there and the latest time to go on. */
private fun pauseStop(ui: Ui, at: Int): Part.Stop {
    val p = ui.pause
    val via = ui.viaSpot
    val notes = ArrayList<Note>()
    if (p != null) {
        notes += Note(if (p.minutes > 0) "${span(p.minutes)} Pause, bis ${hhmm(p.leave)}" else "Zwischenhalt", NoteTone.MUTED)
        via?.food?.let { notes += Note("${via.walk} Min zu Fuss ab ${Network.name(via.place)}") }
        hoursNote(p.open, p.arrive, p.leave)?.let { notes += it }
        p.latest?.let {
            notes += if (it >= p.leave) Note("Spätestens um ${hhmm(it)} weiter", NoteTone.GOOD)
            else Note("Spätestens um ${hhmm(it)} weiter, sonst zu spät", NoteTone.WARN)
        }
    }
    return Part.Stop(p?.arrive ?: at, via?.name ?: "", notes = notes)
}

private data class LineStyle(val line: Line, val color: Color)

/** A stop of the route, or the way between two stops. */
private sealed interface Part {
    data class Stop(val time: Int?, val name: String, val goal: Boolean = false, val here: Boolean = false, val notes: List<Note> = emptyList()) : Part
    /** A piece of the way: a lift by its [code], runs by their numbers and levels ([runs]), else by [icon] and [title]. */
    data class Way(
        val style: LineStyle, val icon: ImageVector, val title: String, val detail: String?,
        val code: String? = null, val runs: List<Pair<String, String?>> = emptyList(),
    ) : Part
}

@Composable
private fun styleOf(kind: Kind, slopes: List<List<Slope>>): LineStyle {
    val t = LocalTrail.current
    return when (kind) {
        Kind.LIFT -> LineStyle(Line.LIFT, t.lift)
        Kind.TRAIN -> LineStyle(Line.TRAIN, t.train)
        Kind.WALK -> LineStyle(Line.WALK, t.walk)
        Kind.RUN -> {
            // The line takes the hardest level among the slopes to take.
            val levels = slopes.mapNotNull { g -> g.firstOrNull()?.level }
            val level = listOf("schwarz", "Skiroute", "rot", "blau").firstOrNull { it in levels }
            LineStyle(Line.RUN, LevelColors.color(level ?: "blau"))
        }
    }
}

private fun waitText(s: Step) = if (s.wait >= 10) "${span(s.wait)} warten" else null

private fun runTitle(slopes: List<List<Slope>>) =
    "Piste " + slopes.joinToString(", dann ") { g -> g.map { it.id }.distinct().take(2).joinToString(" oder ") }

@Composable
private fun partsOf(ui: Ui, plan: Plan.Route): List<Part> {
    val parts = ArrayList<Part>()
    val status = ui.snapshot?.status
    // From a place to eat: the walk to its station first.
    ui.startSpot?.food?.let { f ->
        parts += Part.Stop(ui.departAt ?: ui.now, ui.startSpot.name)
        parts += Part.Way(LineStyle(Line.FOOT, MaterialTheme.colorScheme.onSurfaceVariant), AppIcons.Walk, "Zu Fuss zur Station ${Network.name(f.place)}", "ca. ${ui.startSpot.walk} Min")
    }
    // From the phone: the walk to the first boarding point, or the rest of the piste or the ride you are on.
    ui.approach?.let { a ->
        parts += Part.Stop(ui.departAt ?: ui.now, "Dein Standort", here = true)
        val where = listOfNotNull(a.meters?.let { de.aletschnavi.app.nav.Geo.meters(it) }, a.compass?.let { "Richtung $it" }).joinToString(" ")
        parts += Part.Way(LineStyle(Line.FOOT, MaterialTheme.colorScheme.onSurfaceVariant), AppIcons.Walk, a.text, where.ifEmpty { null })
    }
    when (val w = ui.where.takeIf { ui.query.start == null }) {
        is Where.OnPiste -> {
            val slopes = status?.slopes.orEmpty().filter { it.id == w.ref }.take(1)
            parts += Part.Stop(ui.departAt ?: ui.now, "Dein Standort", here = true)
            parts += Part.Way(
                styleOf(Kind.RUN, listOf(slopes)), AppIcons.Ski, "Weiter auf Piste ${w.ref}", "Du fährst weiter, noch ca. ${span(ui.startAt - (ui.departAt ?: ui.now))}",
                runs = listOf(w.ref to slopes.firstOrNull()?.level),
            )
        }
        is Where.OnLift -> {
            parts += Part.Stop(ui.departAt ?: ui.now, "Dein Standort", here = true)
            parts += Part.Way(styleOf(Kind.LIFT, emptyList()), AppIcons.Gondola, "Weiter im Lift ${w.code}", "Du fährst weiter, noch ca. ${span(w.minutesLeft)}", code = w.code)
        }
        else -> Unit
    }
    val pauses = plan.pauses.associateBy { it.before }
    plan.steps.forEachIndexed { i, s ->
        parts += pauses[i]?.let { pauseStop(ui, it.at) } ?: Part.Stop(s.dep, Network.name(s.edge.a))
        parts += when (s.edge.kind) {
            Kind.LIFT -> Part.Way(
                styleOf(Kind.LIFT, emptyList()), AppIcons.Gondola, "Lift ${s.lift?.id ?: ""}".trim(),
                // A cable car from the valley runs by its timetable: its ride, and when the last one leaves.
                if (s.lift?.timetable == true && s.close != null)
                    listOfNotNull(waitText(s), "${s.arr - s.dep} Min Fahrt laut Fahrplan", "letzte Fahrt ${hhmm(s.close)}").joinToString(", ")
                else listOfNotNull(waitText(s), s.close?.let { "fährt bis ${hhmm(it)}" } ?: "Fahrplan prüfen").joinToString(", "),
                code = s.lift?.id,
            )
            Kind.RUN -> Part.Way(
                styleOf(Kind.RUN, s.slopes), AppIcons.Ski, runTitle(s.slopes),
                listOfNotNull(waitText(s), "ca. ${span(s.arr - s.dep)}").joinToString(", "),
                // Each run of the way in its box, in order; two that serve alike share one.
                runs = s.slopes.mapNotNull { g -> g.firstOrNull()?.let { first -> g.map { it.id }.distinct().take(2).joinToString("/") to first.level } },
            )
            Kind.WALK -> Part.Way(styleOf(Kind.WALK, emptyList()), AppIcons.Walk, "Winterwanderweg", listOfNotNull(waitText(s), "ca. ${span(s.arr - s.dep)}").joinToString(", "))
            Kind.TRAIN -> Part.Way(styleOf(Kind.TRAIN, emptyList()), AppIcons.Train, "Zug ab ${hhmm(s.dep)}", listOfNotNull(waitText(s), "${s.arr - s.dep} Min Fahrt, laut Fahrplan").joinToString(", "))
        }
        if (i == plan.steps.lastIndex) {
            // The stop on the way can be at the goal's own station: the pause comes last.
            val endPause = pauses[plan.steps.size]
            val via = ui.viaSpot
            when {
                endPause == null -> parts += goalStop(ui, s.arr, s.edge.b)
                via?.food != null -> {
                    parts += pauseStop(ui, endPause.at)
                    parts += Part.Way(LineStyle(Line.FOOT, MaterialTheme.colorScheme.onSurfaceVariant), AppIcons.Walk, "Zu Fuss zur Station ${Network.name(s.edge.b)}", "ca. ${via.walk} Min")
                    parts += goalStop(ui, plan.end, s.edge.b)
                }
                else -> parts += goalStop(ui, plan.end, s.edge.b).let { g -> g.copy(notes = pauseStop(ui, endPause.at).notes + g.notes) }
            }
        }
    }
    if (plan.steps.isEmpty()) {
        pauses[0]?.let { parts += pauseStop(ui, it.at) }
        ui.startKey?.let { parts += goalStop(ui, plan.end, it) }
    }
    return parts
}

/** The goal: a station, or a place to eat with the walk there and its hours. */
private fun goalStop(ui: Ui, atStation: Int, station: String): Part.Stop {
    val g = ui.goalSpot
    val food = g?.food ?: return Part.Stop(atStation, Network.name(station), goal = true)
    val arrive = ui.arrival ?: (atStation + g.walk)
    val notes = listOfNotNull(Note("${g.walk} Min zu Fuss ab ${Network.name(food.place)}"), hoursNote(ui.goalOpen, arrive, arrive))
    return Part.Stop(arrive, g.name, goal = true, notes = notes)
}

private fun LazyListScope.routeItems(ui: Ui, plan: Plan.Route) {
    item {
        val parts = partsOf(ui, plan)
        Column {
            parts.forEachIndexed { i, part ->
                when (part) {
                    is Part.Stop -> StopRow(part, (parts.getOrNull(i - 1) as? Part.Way)?.style, (parts.getOrNull(i + 1) as? Part.Way)?.style)
                    is Part.Way -> WayRow(part)
                }
            }
        }
    }
}

private const val LINE_WIDTH = 30
private const val NOTE_TOP = 8

/** The time column grows with the text size, so that "10:30" never breaks. */
@Composable
private fun timeWidth() = (56 * LocalDensity.current.fontScale.coerceIn(1f, 2f)).dp

/** Draws a piece of a line down the middle: solid for runs, dashed for lifts, double for the train, dotted on foot. */
private fun DrawScope.line(style: LineStyle, y0: Float, y1: Float) {
    if (y1 <= y0) return
    val x = size.width / 2
    when (style.line) {
        Line.RUN -> drawLine(style.color, Offset(x, y0), Offset(x, y1), strokeWidth = 5.dp.toPx())
        Line.LIFT -> drawLine(style.color, Offset(x, y0), Offset(x, y1), strokeWidth = 4.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())))
        Line.TRAIN -> {
            val d = 3.dp.toPx()
            drawLine(style.color, Offset(x - d, y0), Offset(x - d, y1), strokeWidth = 2.dp.toPx())
            drawLine(style.color, Offset(x + d, y0), Offset(x + d, y1), strokeWidth = 2.dp.toPx())
        }
        Line.WALK, Line.FOOT -> drawLine(style.color, Offset(x, y0), Offset(x, y1), strokeWidth = 4.5.dp.toPx(), cap = StrokeCap.Round,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(0.1f, 8.dp.toPx())))
    }
}

@Composable
private fun StopRow(stop: Part.Stop, above: LineStyle?, below: LineStyle?) {
    val ink = MaterialTheme.colorScheme.onSurface
    val paper = MaterialTheme.colorScheme.background
    val nameStyle = if (stop.goal) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium
    // A stop with notes below its name keeps time, ring and name on one line at the top.
    val notes = stop.notes.isNotEmpty()
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min).heightIn(min = 40.dp),
        verticalAlignment = if (notes) Alignment.Top else Alignment.CenterVertically,
    ) {
        Text(
            stop.time?.let(::hhmm) ?: "", (if (notes) Modifier.alignByBaseline() else Modifier).width(timeWidth()).padding(end = 4.dp),
            maxLines = 1, softWrap = false,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold).merge(Tabular), textAlign = TextAlign.End,
        )
        Box(Modifier.width(LINE_WIDTH.dp).fillMaxHeight().drawBehind {
            val c = if (notes) NOTE_TOP.dp.toPx() + nameStyle.lineHeight.toPx() / 2 else size.height / 2
            above?.let { line(it, 0f, c) }
            below?.let { line(it, c, size.height) }
            // The goal in the yellow of the signposts; the stops white rings.
            val r = (if (stop.goal) 9 else 6.5f).toFloat().dp.toPx()
            drawCircle(if (stop.goal) SignYellow else paper, r, Offset(size.width / 2, c))
            drawCircle(ink, r, Offset(size.width / 2, c), style = Stroke(2.5.dp.toPx()))
            if (stop.here) drawCircle(ink, 2.5.dp.toPx(), Offset(size.width / 2, c))
        })
        Column(
            (if (notes) Modifier.alignByBaseline() else Modifier).weight(1f)
                .padding(start = 8.dp, top = if (notes) NOTE_TOP.dp else 0.dp, bottom = if (notes) 10.dp else 0.dp),
        ) {
            Text(stop.name, style = nameStyle)
            stop.notes.forEach { n ->
                Text(
                    n.text, style = MaterialTheme.typography.bodyMedium,
                    color = when (n.tone) {
                        NoteTone.MUTED -> MaterialTheme.colorScheme.onSurfaceVariant
                        NoteTone.GOOD -> markColor(Mark.GOOD)
                        NoteTone.WARN -> markColor(Mark.WARN)
                        NoteTone.BAD -> markColor(Mark.BAD)
                    },
                )
            }
        }
    }
}

@Composable
private fun WayRow(way: Part.Way) {
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Spacer(Modifier.width(timeWidth()))
        Box(Modifier.width(LINE_WIDTH.dp).fillMaxHeight().drawBehind { line(way.style, 0f, size.height) })
        Column(Modifier.weight(1f).padding(start = 8.dp, top = 10.dp, bottom = 12.dp)) {
            // What carries you, as a timetable names its lines: the lift's code, the runs' numbers in their colours.
            when {
                way.code != null -> Box(Modifier.semantics { contentDescription = way.title }) { CodeBadge(way.code, open = true) }
                way.runs.isNotEmpty() -> FlowRow(
                    Modifier.semantics(mergeDescendants = true) { contentDescription = way.title },
                    horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
                ) { way.runs.forEach { (n, level) -> RunBadge(n, level, open = true) } }
                else -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(way.icon, null, Modifier.size(18.dp), tint = way.style.color.takeIf { way.style.line == Line.WALK } ?: MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(8.dp))
                    Text(way.title, style = MaterialTheme.typography.bodyLarge)
                }
            }
            way.detail?.let { Text(it, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

// ---------- warnings ----------

/** A lift of the route closes, more than 15 minutes from now: a warning can come. */
private fun canWarn(ui: Ui, plan: Plan.Route) = plan.steps.any { it.edge.kind == Kind.LIFT && it.close != null && it.close - 15 > ui.now }

/** The warnings before a lift closes: planned (for which goal, how many still ahead), or the button to plan them. */
@Composable
private fun AlertsRow(ui: Ui, plan: Plan.Route?, act: UiActions, askAlerts: () -> Unit) {
    val a = ui.alerts
    val canWarn = plan != null && canWarn(ui, plan)
    Column(Modifier.fillMaxWidth()) {
        if (a != null) {
            val left = a.times.count { it > ui.now }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Icon(AppIcons.Bell, null, Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text(
                    "$left ${if (left == 1) "Warnung" else "Warnungen"} vor Liftschluss für den Weg nach ${a.name}",
                    Modifier.weight(1f).padding(vertical = 12.dp), style = MaterialTheme.typography.bodyMedium,
                )
                TextButton(onClick = act::cancelAlerts) { Text("Aus", style = MaterialTheme.typography.labelLarge) }
            }
            Hair()
        }
        if (canWarn && a?.goal != ui.query.goal) {
            SideButton(
                if (a == null) "15 Min vor Liftschluss warnen" else "Für diesen Weg warnen", onClick = askAlerts,
                modifier = Modifier.padding(top = if (a != null) 12.dp else 0.dp), icon = AppIcons.Bell,
            )
        }
    }
}
