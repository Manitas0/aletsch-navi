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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import de.aletschnavi.app.data.Slope
import de.aletschnavi.app.data.hhmm
import de.aletschnavi.app.nav.Kind
import de.aletschnavi.app.nav.Levels
import de.aletschnavi.app.nav.Network
import de.aletschnavi.app.nav.Plan
import de.aletschnavi.app.nav.Step
import de.aletschnavi.app.nav.Where

/** The route: from where, to where, with which options, and the way there drawn like a line on a transit map. */
@Composable
fun NaviScreen(ui: Ui, act: UiActions, askGps: () -> Unit, askAlerts: () -> Unit, showStatus: () -> Unit) {
    var pick by rememberSaveable { mutableStateOf<String?>(null) }   // "start", "goal" or "via"
    var time by rememberSaveable { mutableStateOf<String?>(null) }   // "depart" or "arrive"
    LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp)) {
        noticeOf(ui)?.let { text -> item { Notice(text); Spacer(Modifier.height(12.dp)) } }
        item { RunLine(ui, showStatus) }
        item { Spacer(Modifier.height(12.dp)) }
        item { Journey(ui, act, onPick = { pick = it }, onTime = { time = it }, askGps = askGps) }
        item { Spacer(Modifier.height(24.dp)) }
        result(ui, act, askAlerts)
    }
    pick?.let { which ->
        PlacePicker(
            title = when (which) { "start" -> "Von wo?"; "via" -> "Über welchen Ort?"; else -> "Wohin?" },
            allowGps = which == "start",
            onPick = { key ->
                act.update { q -> when (which) { "start" -> q.copy(start = key); "via" -> q.copy(via = key); else -> q.copy(goal = key) } }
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
internal fun Notice(text: String) {
    Text(
        text,
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.tertiaryContainer, RoundedCornerShape(12.dp)).padding(horizontal = 14.dp, vertical = 10.dp),
        color = MaterialTheme.colorScheme.onTertiaryContainer, style = MaterialTheme.typography.bodyMedium,
    )
}

/** The sledging run in one line; a tap shows everything that is open. */
@Composable
private fun RunLine(ui: Ui, showStatus: () -> Unit) {
    val s = ui.snapshot?.status ?: return
    val trail = LocalTrail.current
    val (word, color) = when (s.run) {
        "open" -> "offen" to trail.open
        "soon" -> "bald offen" to trail.soon
        else -> "zu" to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        Modifier.fillMaxWidth().clickable(onClick = showStatus).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(AppIcons.Sled, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(8.dp))
        Text(
            buildAnnotatedString {
                append("Schlittelpiste Fiescheralp–Lax ist ")
                withStyle(SpanStyle(color = color, fontWeight = FontWeight.SemiBold)) { append(word) }
            },
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// ---------- from, to, options ----------

@Composable
private fun Journey(ui: Ui, act: UiActions, onPick: (String) -> Unit, onTime: (String) -> Unit, askGps: () -> Unit) {
    val q = ui.query
    val ink = MaterialTheme.colorScheme.onSurface
    Column(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(20.dp))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp)).padding(14.dp),
    ) {
        // From: a ring, or the GPS sign when the start comes from the position.
        Row(Modifier.fillMaxWidth().clickable { onPick("start") }, verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
                if (ui.startFromGps || (q.start == null && ui.gpsAllowed)) Icon(AppIcons.MyLocation, null, Modifier.size(20.dp), tint = ink)
                else Box(Modifier.size(14.dp).border(3.dp, ink, CircleShape))
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
                Text("Von", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    ui.startNote ?: if (ui.gpsAllowed) "Suche GPS …" else "Mein Standort oder ein Ort",
                    style = MaterialTheme.typography.bodyLarge,
                )
                if (q.start == null && ui.accuracy != null && ui.accuracy > 50 && ui.accuracy <= ROUGH_METERS) {
                    Text("GPS ungenau, ± ${ui.accuracy.toInt()} m", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            TextButton(onClick = { onPick("start") }) { Text("Ändern") }
        }
        if (q.start == null && (!ui.gpsAllowed || ui.roughOnly)) {
            Button(onClick = askGps, modifier = Modifier.padding(start = 38.dp, top = 2.dp, bottom = 4.dp)) {
                Icon(AppIcons.MyLocation, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (!ui.gpsAllowed) "GPS verwenden" else "Genaue Ortung erlauben")
            }
        }
        Spacer(Modifier.height(8.dp))
        // To: the yellow of the signposts, the one thing to choose.
        Surface(
            onClick = { onPick("goal") },
            color = MaterialTheme.colorScheme.tertiary, contentColor = MaterialTheme.colorScheme.onTertiary,
            shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
        ) {
            Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(AppIcons.Flag, null, Modifier.size(24.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Nach", style = MaterialTheme.typography.labelMedium)
                    Text(q.goal?.let(Network::name) ?: "Wohin willst du?", style = MaterialTheme.typography.titleLarge)
                }
                Icon(AppIcons.ExpandMore, null)
            }
        }
        q.via?.let { via ->
            Row(Modifier.padding(start = 38.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("über ${Network.name(via)}", Modifier.weight(1f).clickable { onPick("via") }, style = MaterialTheme.typography.bodyLarge)
                IconButton(onClick = { act.update { it.copy(via = null) } }) { Icon(Icons.Default.Close, contentDescription = "Zwischenziel entfernen") }
            }
        }
        Spacer(Modifier.height(10.dp))
        Options(ui, act, onPick, onTime)
    }
}

/** The options as small chips that wrap: times, pace, slopes, a stop on the way. */
@Composable
private fun Options(ui: Ui, act: UiActions, onPick: (String) -> Unit, onTime: (String) -> Unit) {
    val q = ui.query
    var paceMenu by remember { mutableStateOf(false) }
    var levelMenu by remember { mutableStateOf(false) }
    val chip = AssistChipDefaults.assistChipColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AssistChip(
            onClick = { onTime("depart") }, colors = chip,
            leadingIcon = { Icon(AppIcons.Clock, null, Modifier.size(18.dp)) },
            label = { Text(ui.departAt?.let { "Ab ${hhmm(it)}" } ?: "Jetzt", style = MaterialTheme.typography.labelLarge.merge(Tabular)) },
        )
        AssistChip(
            onClick = { onTime("arrive") }, colors = chip,
            label = { Text(q.arriveBy?.let { "Ankunft bis ${hhmm(it)}" } ?: "Ankunft bis …", style = MaterialTheme.typography.labelLarge.merge(Tabular)) },
        )
        Box {
            AssistChip(
                onClick = { paceMenu = true }, colors = chip,
                label = { Text("Tempo ${q.pace.label.lowercase()}") },
                trailingIcon = { Icon(AppIcons.ExpandMore, null, Modifier.size(18.dp)) },
            )
            DropdownMenu(expanded = paceMenu, onDismissRequest = { paceMenu = false }) {
                Pace.entries.forEach { p -> DropdownMenuItem(text = { Text(p.label) }, onClick = { act.update { it.copy(pace = p) }; paceMenu = false }) }
            }
        }
        Box {
            AssistChip(
                onClick = { levelMenu = true }, colors = chip,
                label = { Text(q.levels.label) },
                trailingIcon = { Icon(AppIcons.ExpandMore, null, Modifier.size(18.dp)) },
            )
            DropdownMenu(expanded = levelMenu, onDismissRequest = { levelMenu = false }) {
                Levels.entries.forEach { l -> DropdownMenuItem(text = { Text(l.label) }, onClick = { act.update { it.copy(levels = l) }; levelMenu = false }) }
            }
        }
        if (q.via == null) {
            AssistChip(
                onClick = { onPick("via") }, colors = chip,
                leadingIcon = { Icon(Icons.Default.Add, null, Modifier.size(18.dp)) },
                label = { Text("Zwischenziel") },
            )
        }
    }
}

// ---------- the result ----------

private enum class Tone { GOOD, WARN, BAD }

/** The answer at a glance: when you arrive ([time]), and whether that works ([pill]). */
private data class Verdict(val time: Int?, val pill: String, val tone: Tone, val meta: String?)

private fun verdictOf(ui: Ui): Verdict? {
    val q = ui.query
    return when (val p = ui.plan ?: return null) {
        is Plan.Shut -> Verdict(
            null, if (ui.departAt == null) "Jetzt nicht erreichbar" else "Um ${hhmm(ui.departAt)} nicht erreichbar", Tone.BAD,
            p.why.replace(" → ", " – ").replace(Regex("^Zu: "), "Geschlossen: "),
        )
        is Plan.Route -> {
            val by = q.arriveBy
            val spare = p.spare
            val tight = if (spare < 30) "Ein Lift schliesst bald nach dir." else null
            val leave = ui.departAt ?: ui.now
            val duration = span((p.end - leave).coerceAtLeast(0))
            val trip = if (ui.departAt == null) "In $duration" else "$duration unterwegs"
            when {
                p.steps.isEmpty() && p.end <= ui.now + 1 -> Verdict(null, "Du bist da", Tone.GOOD, null)
                p.steps.isEmpty() -> Verdict(p.end, "Gleich da", Tone.GOOD, trip)
                by != null && p.end > by -> Verdict(p.end, "${p.end - by} Min zu spät", Tone.BAD, "Ankunft bis ${hhmm(by)} geht nicht.")
                by != null && by - p.end < 10 -> Verdict(p.end, "Knapp", Tone.WARN, "Nur ${by - p.end} Min vor ${hhmm(by)}." + (tight?.let { " $it" } ?: ""))
                by != null -> Verdict(p.end, "Schaffst du", if (spare < 30) Tone.WARN else Tone.GOOD, "${by - p.end} Min vor ${hhmm(by)}." + (tight?.let { " $it" } ?: ""))
                // The first lift or train leaves only much later (at night, early in the morning).
                p.steps.first().wait >= 60 -> Verdict(p.end, "Erst ab ${hhmm(p.steps.first().dep)}", Tone.WARN, trip)
                spare >= 30 -> Verdict(p.end, "Schaffst du", Tone.GOOD, trip)
                else -> Verdict(p.end, "Knapp", Tone.WARN, "Nur $spare Min, bevor ein Lift schliesst.")
            }
        }
    }
}

private fun LazyListScope.result(ui: Ui, act: UiActions, askAlerts: () -> Unit) {
    val q = ui.query
    val plan = ui.plan
    when {
        ui.snapshot == null -> item { Hint(if (ui.loading) "Lade den Statusbericht …" else "Noch kein Statusbericht. Tippe oben auf Aktualisieren.") }
        q.goal == null -> item { GoalIdeas(act) }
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
            verdictOf(ui)?.let { v -> item { VerdictBlock(v) } }
            if (plan is Plan.Route) {
                item { Spacer(Modifier.height(18.dp)) }
                routeItems(ui, plan)
                item {
                    Text(
                        "Zeiten sind Schätzungen, Warten auf Öffnungszeiten eingerechnet.",
                        Modifier.padding(top = 14.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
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
    Text(text, Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Without a goal: what the navi does, and a few goals to start from. */
@Composable
private fun GoalIdeas(act: UiActions) {
    Column {
        Hint("Wähle dein Ziel. Die Navi plant nur über Lifte und Pisten, die gerade offen sind.")
        Spacer(Modifier.height(12.dp))
        FlowRow(Modifier.padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("BH", "EH", "MF", "FA", "BA", "RA").forEach { key ->
                SuggestionChip(onClick = { act.update { it.copy(goal = key) } }, label = { Text(Network.name(key)) })
            }
        }
    }
}

@Composable
private fun VerdictBlock(v: Verdict) {
    val (bg, fg) = when (v.tone) {
        Tone.GOOD -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
        Tone.WARN -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
        Tone.BAD -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
    }
    if (v.time == null) {
        // Nothing to arrive at: the verdict itself is the headline.
        Column(Modifier.fillMaxWidth().background(bg, RoundedCornerShape(16.dp)).padding(16.dp)) {
            Text(v.pill, style = MaterialTheme.typography.headlineSmall, color = fg)
            v.meta?.let { Text(it, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyLarge, color = fg) }
        }
        return
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Ankunft", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(hhmm(v.time), style = MaterialTheme.typography.displaySmall.merge(Tabular))
            v.meta?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        Text(
            v.pill,
            Modifier.background(bg, RoundedCornerShape(50)).padding(horizontal = 14.dp, vertical = 8.dp),
            style = MaterialTheme.typography.titleMedium, color = fg,
        )
    }
}

// ---------- the route as a line ----------

private enum class Line { RUN, LIFT, TRAIN, WALK, FOOT }

private data class LineStyle(val line: Line, val color: Color)

/** A stop of the route, or the way between two stops. */
private sealed interface Part {
    data class Stop(val time: Int?, val name: String, val goal: Boolean = false, val here: Boolean = false) : Part
    data class Way(val style: LineStyle, val icon: ImageVector, val title: String, val detail: String?, val levels: List<Slope> = emptyList()) : Part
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
            parts += Part.Way(styleOf(Kind.RUN, listOf(slopes)), AppIcons.Ski, "Weiter auf Piste ${w.ref}", "noch ca. ${span(ui.startAt - (ui.departAt ?: ui.now))}", slopes)
        }
        is Where.OnLift -> {
            parts += Part.Stop(ui.departAt ?: ui.now, "Dein Standort", here = true)
            parts += Part.Way(styleOf(Kind.LIFT, emptyList()), AppIcons.Gondola, "Weiter im Lift ${w.code}", "noch ca. ${span(w.minutesLeft)}")
        }
        else -> Unit
    }
    plan.steps.forEachIndexed { i, s ->
        parts += Part.Stop(s.dep, Network.name(s.edge.a))
        parts += when (s.edge.kind) {
            Kind.LIFT -> Part.Way(
                styleOf(Kind.LIFT, emptyList()), AppIcons.Gondola, "Lift ${s.lift?.id ?: ""}".trim(),
                listOfNotNull(waitText(s), s.close?.let { "fährt bis ${hhmm(it)}" } ?: "Fahrplan prüfen").joinToString(", "),
            )
            Kind.RUN -> Part.Way(
                styleOf(Kind.RUN, s.slopes), AppIcons.Ski, runTitle(s.slopes),
                listOfNotNull(waitText(s), "ca. ${span(s.arr - s.dep)}").joinToString(", "), s.slopes.mapNotNull { it.firstOrNull() },
            )
            Kind.WALK -> Part.Way(styleOf(Kind.WALK, emptyList()), AppIcons.Walk, "Winterwanderweg", listOfNotNull(waitText(s), "ca. ${span(s.arr - s.dep)}").joinToString(", "))
            Kind.TRAIN -> Part.Way(styleOf(Kind.TRAIN, emptyList()), AppIcons.Train, "Zug", listOfNotNull(waitText(s), "ca. ${s.edge.min} Min mit Warten, Fahrplan prüfen").joinToString(", "))
        }
        if (i == plan.steps.lastIndex) parts += Part.Stop(s.arr, Network.name(s.edge.b), goal = true)
    }
    if (plan.steps.isEmpty()) ui.startKey?.let { parts += Part.Stop(plan.end, Network.name(it), goal = true) }
    return parts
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

/** The time column grows with the text size, so that "10:30" never breaks. */
@Composable
private fun timeWidth() = (56 * LocalDensity.current.fontScale.coerceIn(1f, 2f)).dp

/** Draws a piece of a line down the middle: solid for slopes, dashed for lifts, double for the train, dotted on foot. */
private fun DrawScope.line(style: LineStyle, y0: Float, y1: Float) {
    if (y1 <= y0) return
    val x = size.width / 2
    when (style.line) {
        Line.RUN -> drawLine(style.color, Offset(x, y0), Offset(x, y1), strokeWidth = 6.dp.toPx())
        Line.LIFT -> drawLine(style.color, Offset(x, y0), Offset(x, y1), strokeWidth = 6.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(7.dp.toPx(), 5.dp.toPx())))
        Line.TRAIN -> {
            val d = 3.dp.toPx()
            drawLine(style.color, Offset(x - d, y0), Offset(x - d, y1), strokeWidth = 2.dp.toPx())
            drawLine(style.color, Offset(x + d, y0), Offset(x + d, y1), strokeWidth = 2.dp.toPx())
        }
        Line.WALK, Line.FOOT -> drawLine(style.color, Offset(x, y0), Offset(x, y1), strokeWidth = 5.dp.toPx(), cap = StrokeCap.Round,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(0.1f, 9.dp.toPx())))
    }
}

@Composable
private fun StopRow(stop: Part.Stop, above: LineStyle?, below: LineStyle?) {
    val ink = MaterialTheme.colorScheme.onSurface
    val paper = MaterialTheme.colorScheme.background
    val yellow = MaterialTheme.colorScheme.tertiary
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            stop.time?.let(::hhmm) ?: "", Modifier.width(timeWidth()).padding(end = 4.dp), maxLines = 1, softWrap = false,
            style = MaterialTheme.typography.titleMedium.merge(Tabular), textAlign = TextAlign.End,
            color = if (stop.goal) ink else MaterialTheme.colorScheme.onSurface,
        )
        Box(Modifier.width(LINE_WIDTH.dp).fillMaxHeight().drawBehind {
            val c = size.height / 2
            above?.let { line(it, 0f, c) }
            below?.let { line(it, c, size.height) }
            val r = (if (stop.goal) 10 else 7).dp.toPx()
            drawCircle(if (stop.goal) yellow else paper, r, Offset(size.width / 2, c))
            drawCircle(ink, r, Offset(size.width / 2, c), style = Stroke(3.dp.toPx()))
            if (stop.here) drawCircle(ink, 3.dp.toPx(), Offset(size.width / 2, c))
        })
        Text(
            stop.name, Modifier.weight(1f).padding(start = 8.dp),
            style = if (stop.goal) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
        )
    }
}

@Composable
private fun WayRow(way: Part.Way) {
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Spacer(Modifier.width(timeWidth()))
        Box(Modifier.width(LINE_WIDTH.dp).fillMaxHeight().drawBehind { line(way.style, 0f, size.height) })
        Column(Modifier.weight(1f).padding(start = 8.dp, top = 10.dp, bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(way.icon, null, Modifier.size(18.dp), tint = way.style.color.takeIf { way.style.line == Line.RUN || way.style.line == Line.WALK } ?: MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(6.dp))
                Text(way.title, style = MaterialTheme.typography.bodyLarge)
            }
            way.detail?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            if (way.levels.isNotEmpty()) {
                Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    way.levels.distinctBy { it.level }.forEach { p -> LevelTag(p.level) }
                }
            }
        }
    }
}

@Composable
internal fun LevelTag(level: String?) {
    val c = LevelColors.color(level)
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.semantics { contentDescription = "Piste ${level ?: ""}" }) {
        Box(Modifier.size(10.dp).background(c, if (level == "schwarz") RoundedCornerShape(2.dp) else CircleShape).clearAndSetSemantics {})
        Spacer(Modifier.width(4.dp))
        Text(level ?: "Piste", style = MaterialTheme.typography.labelMedium, color = c)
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
            Row(
                Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(14.dp)).padding(start = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(AppIcons.Bell, null, Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text(
                    "$left ${if (left == 1) "Warnung" else "Warnungen"} vor Liftschluss für den Weg nach ${Network.name(a.goal)}",
                    Modifier.weight(1f).padding(vertical = 12.dp), style = MaterialTheme.typography.bodyMedium,
                )
                TextButton(onClick = act::cancelAlerts) { Text("Aus") }
            }
        }
        if (canWarn && a?.goal != ui.query.goal) {
            OutlinedButton(onClick = askAlerts, modifier = Modifier.padding(top = if (a != null) 8.dp else 0.dp)) {
                Icon(AppIcons.Bell, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (a == null) "15 Min vor Liftschluss warnen" else "Für diesen Weg warnen")
            }
        }
    }
}
