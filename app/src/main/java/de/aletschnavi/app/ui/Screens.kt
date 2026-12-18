@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package de.aletschnavi.app.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import de.aletschnavi.app.data.Lift
import de.aletschnavi.app.data.Slope
import de.aletschnavi.app.data.StatusParser
import de.aletschnavi.app.data.hhmm
import de.aletschnavi.app.data.standOf
import de.aletschnavi.app.nav.Kind
import de.aletschnavi.app.nav.Levels
import de.aletschnavi.app.nav.Network
import de.aletschnavi.app.nav.Plan
import de.aletschnavi.app.nav.Planner
import de.aletschnavi.app.nav.Step
import de.aletschnavi.app.nav.Geo
import de.aletschnavi.app.nav.Where

// ---------- the frame: title bar with refresh, four tabs ----------

@Composable
fun App(ui: Ui, act: UiActions, startTab: Int = 0) {
    val context = LocalContext.current
    var tab by rememberSaveable { mutableIntStateOf(startTab) }
    // Denied for good (asked twice, or "don't ask again"): Android shows no dialog any more, so the app's settings open.
    // Choosing the approximate location at first is no such denial; asking for the precise one after it is.
    var upgrade by remember { mutableStateOf(false) }
    val askGps = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        act.onGpsPermission(r.values.any { it })
        val activity = context as? Activity
        fun forGood(p: String) = activity != null && !ActivityCompat.shouldShowRequestPermissionRationale(activity, p)
        val fine = r[Manifest.permission.ACCESS_FINE_LOCATION] == true
        val coarse = r[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (!fine && forGood(Manifest.permission.ACCESS_FINE_LOCATION) && (upgrade || (!coarse && forGood(Manifest.permission.ACCESS_COARSE_LOCATION)))) {
            Toast.makeText(context, "Erlaube den genauen Standort in den Einstellungen der App", Toast.LENGTH_LONG).show()
            openAppSettings(context)
        }
    }
    val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) act.scheduleAlerts()
        else Toast.makeText(context, "Ohne Benachrichtigungen kann die App nicht warnen", Toast.LENGTH_LONG).show()
    }
    val alerts = {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            askNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
        else act.scheduleAlerts()
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Aletsch Navi", fontWeight = FontWeight.SemiBold)
                        Text(stampText(ui), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                actions = {
                    IconButton(onClick = act::refresh) {
                        if (ui.loading) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                        else Icon(Icons.Default.Refresh, contentDescription = "Aktualisieren")
                    }
                },
            )
        },
        bottomBar = {
            NavigationBar {
                listOf("Navi" to "🧭", "Lifte" to "🚡", "Pisten" to "⛷️", "Mehr" to "🛷").forEachIndexed { i, (label, icon) ->
                    NavigationBarItem(selected = tab == i, onClick = { tab = i }, icon = { Text(icon, Modifier.clearAndSetSemantics {}, fontSize = 20.sp) }, label = { Text(label) })
                }
            }
        },
    ) { pad ->
        // On a tablet or a phone on its side the content keeps a readable width.
        Box(Modifier.padding(pad).fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Box(Modifier.widthIn(max = 640.dp)) {
            when (tab) {
                0 -> NaviTab(ui, act, askGps = {
                    upgrade = ui.gpsAllowed
                    askGps.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                }, askAlerts = alerts)
                1 -> LiftsTab(ui)
                2 -> SlopesTab(ui)
                else -> MoreTab(ui)
            }
            }
        }
    }
}

private fun openAppSettings(context: android.content.Context) {
    runCatching {
        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
    }
}

private fun stampText(ui: Ui): String {
    val snap = ui.snapshot ?: return if (ui.loading) "Lade Statusbericht …" else "Noch kein Stand"
    return standOf(snap.fetchedAt)
}

/** The day of the report when it is not from today, like "17.12.". */
private fun oldReport(ui: Ui): String? {
    val at = java.time.Instant.ofEpochMilli(ui.snapshot?.fetchedAt ?: return null).atZone(AppViewModel.ZURICH).toLocalDate()
    return if (at == java.time.LocalDate.now(AppViewModel.ZURICH)) null else "${at.dayOfMonth}.${at.monthValue}."
}

private fun skiNow(now: Int) = now >= Network.RUN_HOURS.first && now < Network.RUN_HOURS.last

private fun span(d: Int) = if (d >= 60) "${d / 60} h" + (if (d % 60 > 0) " ${d % 60} Min" else "") else "$d Min"

// ---------- Navi ----------

@Composable
private fun NaviTab(ui: Ui, act: UiActions, askGps: () -> Unit, askAlerts: () -> Unit) {
    var pick by remember { mutableStateOf<String?>(null) }   // "start", "goal" or "via"
    var time by remember { mutableStateOf<String?>(null) }   // "depart" or "arrive"
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val old = oldReport(ui)?.let { day -> "Der Stand ist vom $day – heute kann anderes offen sein." }
        listOfNotNull(ui.error, old).takeIf { it.isNotEmpty() }?.let { lines -> item { Notice(lines.joinToString("\n")) } }
        item { RunCard(ui) }
        item { PlanCard(ui, act, onPick = { pick = it }, onTime = { time = it }, askGps = askGps) }
        resultItems(ui, act, askAlerts)
    }
    val windowHeight = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    pick?.let { which ->
        PlacePicker(
            listHeight = (windowHeight * 0.45f).coerceIn(200.dp, 380.dp),
            title = when (which) { "start" -> "Start"; "via" -> "Über (Zwischenziel)"; else -> "Ziel" },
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
private fun Notice(text: String) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
        Text(text, Modifier.padding(12.dp), color = MaterialTheme.colorScheme.onTertiaryContainer, style = MaterialTheme.typography.bodyMedium)
    }
}

/** The sledging run Fiescheralp – Lax and what is open now. */
@Composable
private fun RunCard(ui: Ui) {
    val s = ui.snapshot?.status
    val open = s?.run == "open"
    Card(colors = CardDefaults.cardColors(containerColor = if (open) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("🛷", Modifier.clearAndSetSemantics {}, fontSize = 34.sp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "Schlittelpiste Fiescheralp – Lax" + (s?.let { " · ${String.format(java.util.Locale.GERMANY, "%.0f", it.km)} km" } ?: ""),
                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    when (s?.run) { null -> "Noch kein Stand"; "open" -> "Offen"; "soon" -> "Bald offen"; else -> "Zu" },
                    style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
                    color = if (open) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface,
                )
                if (s != null) {
                    val lifts = s.lifts.count { it.openAt(ui.now) }
                    Text(
                        "Jetzt offen: $lifts ${if (lifts == 1) "Lift" else "Lifte"} · " +
                            if (skiNow(ui.now)) "${s.slopes.count { it.open }} Pisten" else "Pisten 9–17 Uhr",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
}

@Composable
private fun PlanCard(ui: Ui, act: UiActions, onPick: (String) -> Unit, onTime: (String) -> Unit, askGps: () -> Unit) {
    val q = ui.query
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(vertical = 8.dp)) {
            Row(Modifier.fillMaxWidth().clickable { onPick("start") }.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("📍", Modifier.clearAndSetSemantics {}, fontSize = 20.sp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Start", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        ui.startNote ?: if (ui.gpsAllowed) "Suche GPS …" else "Mein Standort (GPS) oder Ort wählen",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    if (q.start == null && ui.accuracy != null && ui.accuracy > 50 && ui.accuracy <= ROUGH_METERS) {
                        Text("GPS ungenau (± ${ui.accuracy.toInt()} m)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Text("Ändern", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
            }
            if (q.start == null && (!ui.gpsAllowed || ui.roughOnly)) {
                Button(onClick = askGps, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    Text(if (!ui.gpsAllowed) "GPS verwenden" else "Genaue Ortung erlauben")
                }
            }
            HorizontalDivider(Modifier.padding(horizontal = 16.dp))
            PlaceRow("🏁", "Ziel", q.goal?.let(Network::name) ?: "Ziel wählen", bold = q.goal != null, onClick = { onPick("goal") }, onClear = null)
            PlaceRow("↪️", "Über (optional)", q.via?.let(Network::name) ?: "Zwischenziel wählen", bold = false, onClick = { onPick("via") },
                onClear = q.via?.let { { act.update { it.copy(via = null) } } })
            HorizontalDivider(Modifier.padding(horizontal = 16.dp))
            // Rows that wrap, so that large text never pushes a chip off the screen.
            FlowRow(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistChip(onClick = { onTime("depart") }, label = { Text("Abfahrt " + (ui.departAt?.let(::hhmm) ?: "jetzt")) })
                AssistChip(onClick = { onTime("arrive") }, label = { Text("Ankunft bis " + (q.arriveBy?.let(::hhmm) ?: "–")) })
            }
            FlowRow(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pace.entries.forEach { p -> FilterChip(selected = q.pace == p, onClick = { act.update { it.copy(pace = p) } }, label = { Text(p.label) }) }
            }
            FlowRow(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Levels.entries.forEach { l -> FilterChip(selected = q.levels == l, onClick = { act.update { it.copy(levels = l) } }, label = { Text(l.label) }) }
            }
        }
    }
}

@Composable
private fun PlaceRow(icon: String, label: String, value: String, bold: Boolean, onClick: () -> Unit, onClear: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(icon, Modifier.clearAndSetSemantics {}, fontSize = 20.sp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.bodyLarge, fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal)
        }
        if (onClear != null) IconButton(onClick = onClear) { Icon(Icons.Default.Close, contentDescription = "Zwischenziel löschen") }
    }
}

private enum class Tone { GOOD, WARN, BAD }

private data class Verdict(val title: String, val meta: String?, val tone: Tone)

private fun verdictOf(ui: Ui): Verdict? {
    val q = ui.query
    return when (val p = ui.plan ?: return null) {
        is Plan.Shut -> Verdict(ui.departAt?.let { "Um ${hhmm(it)} nicht erreichbar" } ?: "Jetzt nicht erreichbar", p.why, Tone.BAD)
        is Plan.Route -> {
            val by = q.arriveBy
            val spare = p.spare
            when {
                // On a piste, a lift or a short walk away from the goal.
                p.steps.isEmpty() -> if (p.end > ui.now + 1) Verdict("Gleich da · an ca. ${hhmm(p.end)}", null, Tone.GOOD) else Verdict("Du bist schon da", null, Tone.GOOD)
                by != null && p.end > by -> Verdict("Bis ${hhmm(by)} nicht zu schaffen", "an ca. ${hhmm(p.end)} · ${p.end - by} Min zu spät", Tone.BAD)
                by != null && by - p.end < 10 -> Verdict("Knapp bis ${hhmm(by)}", "an ca. ${hhmm(p.end)} · nur ${by - p.end} Min Reserve" + if (spare < 30) " · ein Lift wird knapp" else "", Tone.WARN)
                by != null -> Verdict("Schaffst du bis ${hhmm(by)}", "an ca. ${hhmm(p.end)} · ${by - p.end} Min Reserve" + if (spare < 30) " · ein Lift wird knapp" else "", if (spare < 30) Tone.WARN else Tone.GOOD)
                // The first lift or train leaves only much later (at night, early in the morning).
                p.steps.first().wait >= 60 -> Verdict("Erst ab ${hhmm(p.steps.first().dep)} möglich", "an ca. ${hhmm(p.end)}", Tone.WARN)
                spare >= 30 -> Verdict("Schaffst du · an ca. ${hhmm(p.end)}", null, Tone.GOOD)
                else -> Verdict("Knapp · nur $spare Min Puffer", "an ca. ${hhmm(p.end)}", Tone.WARN)
            }
        }
    }
}

private fun LazyListScope.resultItems(ui: Ui, act: UiActions, askAlerts: () -> Unit) {
    val q = ui.query
    when {
        ui.snapshot == null -> item { Hint(if (ui.loading) "Lade den Statusbericht …" else "Noch kein Statusbericht – tippe oben auf Aktualisieren.") }
        q.goal == null -> item { Hint("Wähle ein Ziel. Die Navi plant mit den Liften und Pisten, die gerade offen sind.") }
        ui.startKey == null -> item {
            Hint(
                when {
                    !ui.gpsAllowed -> "Wähle einen Start oder erlaube GPS."
                    !ui.locationOn -> "Der Standort ist am Handy ausgeschaltet. Schalte ihn ein oder wähle einen Start."
                    ui.where is Where.Far -> "Du bist nicht im Skigebiet. Wähle einen Start."
                    ui.accuracy != null && ui.accuracy > ROUGH_METERS ->
                        if (ui.roughOnly) "Mit dem ungefähren Standort weiss die App nicht, wo du genau bist. Erlaube die genaue Ortung oder wähle einen Start."
                        else "Das GPS ist noch ungenau. Warte kurz oder wähle einen Start."
                    else -> "Warte auf GPS … oder wähle einen Start."
                },
            )
        }
        else -> {
            val v = verdictOf(ui)
            if (v != null) item { VerdictCard(v) }
            val plan = ui.plan
            if (plan is Plan.Route && plan.steps.isNotEmpty()) {
                ui.approach?.let { a ->
                    item {
                        StepRow("🧭", a.text, (a.meters?.let { Geo.meters(it) } ?: "") + (a.compass?.let { " Richtung $it" } ?: ""), emptyList())
                    }
                }
                items(plan.steps) { s -> val (t, m) = stepLines(s); StepRow(emoji(s.edge.kind), t, m, s.slopes.map { g -> g.first() }) }
                item { Text("Zeiten sind Schätzungen, Warten auf Öffnungszeiten eingerechnet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                item { AlertsRow(ui, plan, act, askAlerts) }
            }
        }
    }
    // Warnings planned earlier stay in view, and can be switched off, whatever the route shows now.
    val plan = ui.plan
    if (ui.alerts != null && !(ui.snapshot != null && q.goal != null && ui.startKey != null && plan is Plan.Route && plan.steps.isNotEmpty())) {
        item { AlertsRow(ui, null, act, askAlerts) }
    }
}

/** The warnings before a lift closes: planned (for which goal, and how many still ahead), or the button to plan them. */
@Composable
private fun AlertsRow(ui: Ui, plan: Plan.Route?, act: UiActions, askAlerts: () -> Unit) {
    val a = ui.alerts
    val canWarn = plan != null && plan.steps.any { it.edge.kind == Kind.LIFT && it.close != null && it.close - 15 > ui.now }
    Column {
        if (a != null) {
            val left = a.times.count { it > ui.now }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "🔔 $left ${if (left == 1) "Warnung" else "Warnungen"} vor Liftschluss für den Weg nach ${Network.name(a.goal)}",
                    Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
                )
                TextButton(onClick = act::cancelAlerts) { Text("Aus") }
            }
        }
        if (canWarn && a?.goal != ui.query.goal) {
            OutlinedButton(onClick = askAlerts) { Text(if (a == null) "🔔 15 Min vor Liftschluss warnen" else "🔔 Für diesen Weg warnen") }
        }
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun VerdictCard(v: Verdict) {
    val (bg, fg) = when (v.tone) {
        Tone.GOOD -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
        Tone.WARN -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
        Tone.BAD -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
    }
    Card(colors = CardDefaults.cardColors(containerColor = bg)) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Text(v.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = fg)
            v.meta?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = fg) }
        }
    }
}

private fun emoji(k: Kind) = when (k) { Kind.LIFT -> "🚡"; Kind.RUN -> "⛷️"; Kind.WALK -> "🚶"; Kind.TRAIN -> "🚆" }

private fun stepLines(s: Step): Pair<String, String> {
    val a = Network.name(s.edge.a)
    val b = Network.name(s.edge.b)
    val wait = if (s.wait >= 10) " · ${span(s.wait)} warten" else ""
    return when (s.edge.kind) {
        Kind.TRAIN -> "Zug: $a → $b" to "ab ca. ${hhmm(s.dep)}$wait · ca. ${s.edge.min} Min mit Warten · Fahrplan prüfen"
        Kind.WALK -> "Zu Fuss nach $b" to "Winterwanderweg · ab ca. ${hhmm(s.dep)}$wait · ca. ${span(s.arr - s.dep)}"
        // Lifts without hours in the report are the cable cars from the valley: they run to a timetable.
        Kind.LIFT -> "Lift ${s.lift?.id ?: ""}: $a → $b" to "ab ca. ${hhmm(s.dep)}$wait" + (s.close?.let { " · fährt bis ${hhmm(it)}" } ?: " · Fahrplan prüfen")
        Kind.RUN -> "Piste nach $b" to "Nr. " + s.slopes.joinToString(" → ") { g -> g.map { it.id }.distinct().take(2).joinToString("/") } +
            " · ab ca. ${hhmm(s.dep)}$wait · ca. ${span(s.arr - s.dep)}"
    }
}

@Composable
private fun StepRow(icon: String, title: String, meta: String, levels: List<Slope>) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.size(40.dp).background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
            Text(icon, fontSize = 20.sp)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(meta, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (levels.isNotEmpty()) {
                Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    levels.forEach { p -> LevelBadge(p) }
                }
            }
        }
    }
}

@Composable
private fun LevelBadge(p: Slope) {
    val c = LevelColors.color(p.level)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).background(c, if (p.level == "schwarz") RoundedCornerShape(2.dp) else CircleShape))
        Spacer(Modifier.width(4.dp))
        Text(p.level ?: "Piste", style = MaterialTheme.typography.labelMedium, color = c)
    }
}

// ---------- pickers ----------

@Composable
private fun PlacePicker(listHeight: androidx.compose.ui.unit.Dp, title: String, allowGps: Boolean, onPick: (String?) -> Unit, onDismiss: () -> Unit) {
    var search by remember { mutableStateOf("") }
    val f = Planner.norm(search)
    val places = Network.PLACES.sortedBy { it.name }.filter { p -> f.isEmpty() || p.names.any { Planner.norm(it).contains(f) } }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
        title = { Text(title) },
        text = {
            Column {
                OutlinedTextField(value = search, onValueChange = { search = it }, singleLine = true, leadingIcon = { Icon(Icons.Default.Search, null) },
                    placeholder = { Text("Ort suchen") }, modifier = Modifier.fillMaxWidth())
                // A fixed height from the app's window: the dialog keeps its size while the list is filtered.
                LazyColumn(Modifier.fillMaxWidth().padding(top = 8.dp).height(listHeight)) {
                    if (allowGps && f.isEmpty()) item {
                        ListItem(headlineContent = { Text("📍 Mein Standort (GPS)") }, modifier = Modifier.clickable { onPick(null) })
                    }
                    items(places, key = { it.key }) { p ->
                        val others = p.names.drop(1)
                        ListItem(
                            headlineContent = { Text(p.name) },
                            supportingContent = if (others.isNotEmpty()) { { Text(others.joinToString(" · ")) } } else null,
                            modifier = Modifier.clickable { onPick(p.key) },
                        )
                    }
                }
            }
        },
    )
}

@Composable
internal fun TimeDialog(title: String, initial: Int?, now: Int, noneLabel: String, onPick: (Int?) -> Unit, onDismiss: () -> Unit) {
    val start = (initial ?: ((now + 14) / 15 * 15)).coerceIn(300, 1425)
    var value by remember { mutableFloatStateOf(start.toFloat()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(hhmm(value.toInt()) + " Uhr", style = MaterialTheme.typography.displaySmall, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                Slider(value = value, onValueChange = { value = (it / 15).toInt() * 15f }, valueRange = 300f..1425f, steps = 74)
            }
        },
        confirmButton = { TextButton(onClick = { onPick(value.toInt()) }) { Text("Übernehmen") } },
        dismissButton = { TextButton(onClick = { onPick(null) }) { Text(noneLabel) } },
    )
}

// ---------- lists ----------

@Composable
private fun FilterRow(onlyOpen: Boolean, onChange: (Boolean) -> Unit, counts: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = onlyOpen, onClick = { onChange(true) }, label = { Text("Offen") })
        FilterChip(selected = !onlyOpen, onClick = { onChange(false) }, label = { Text("Alle") })
        Spacer(Modifier.weight(1f))
        Text(counts, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun liftState(l: Lift, now: Int): Pair<String, Boolean> {
    if (!l.open) return "zu" to false
    val sp = l.span ?: return if (l.openAt(now)) "nach Fahrplan" to true else "Fahrplan prüfen" to false
    return when {
        now < sp.first -> "ab ${hhmm(sp.first)}" to false
        now >= sp.last -> "zu seit ${hhmm(sp.last)}" to false
        else -> "bis ${hhmm(sp.last)}" to true
    }
}

@Composable
private fun LiftsTab(ui: Ui) {
    var onlyOpen by rememberSaveable { mutableStateOf(true) }
    val lifts = ui.snapshot?.status?.lifts.orEmpty()
    val shown = if (onlyOpen) lifts.filter { it.openAt(ui.now) } else lifts
    Column {
        FilterRow(onlyOpen, { onlyOpen = it }, "${lifts.count { it.openAt(ui.now) }} von ${lifts.size} offen")
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
            if (shown.isEmpty()) item { Hint(if (lifts.isEmpty()) "Noch keine Liftdaten" else "Gerade ist kein Lift offen") }
            items(shown, key = { it.id + it.name }) { l ->
                val (state, on) = liftState(l, ui.now)
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Code(l.id, MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.width(12.dp))
                    Text(l.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    Text(state, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold,
                        color = if (on) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant)
                }
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun Code(text: String, bg: Color, fg: Color) {
    Box(Modifier.widthIn(min = 40.dp).background(bg, RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 4.dp), contentAlignment = Alignment.Center) {
        Text(text.ifEmpty { "–" }, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = fg)
    }
}

@Composable
private fun SlopesTab(ui: Ui) {
    var onlyOpen by rememberSaveable { mutableStateOf(true) }
    val slopes = ui.snapshot?.status?.slopes.orEmpty()
    val shown = if (onlyOpen) slopes.filter { it.open } else slopes
    val km = slopes.filter { it.open }.sumOf { it.km ?: 0.0 }
    Column {
        FilterRow(onlyOpen, { onlyOpen = it }, "${slopes.count { it.open }} von ${slopes.size} offen · ${String.format(java.util.Locale.GERMANY, "%.1f", km)} km")
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
            if (!skiNow(ui.now) && slopes.isNotEmpty()) item { Notice("Pisten sind nur von 9 bis 17 Uhr offen und gesichert. Die Liste zeigt den Stand von heute.") }
            if (shown.isEmpty()) item { Hint(if (slopes.isEmpty()) "Noch keine Pistendaten" else "Heute ist keine Piste offen") }
            items(shown, key = { it.id + it.name + it.km }) { p ->
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Code(p.id, LevelColors.color(p.level), if (p.level == "schwarz" || p.level == null) MaterialTheme.colorScheme.surface else Color.White)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.name, style = MaterialTheme.typography.bodyLarge)
                        Text(listOfNotNull(p.level, p.km?.let { String.format(java.util.Locale.GERMANY, "%.1f km", it) }).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(if (p.open) "offen" else "zu", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold,
                        color = if (p.open) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant)
                }
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun MoreTab(ui: Ui) {
    val s = ui.snapshot?.status
    val uri = LocalUriHandler.current
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        item { Section("Schlittelwege") }
        items(s?.sleds.orEmpty(), key = { "s" + it.id + it.name }) { p -> StateRow((if (p.id.isNotEmpty()) p.id + " " else "") + p.name, p.km?.let { String.format(java.util.Locale.GERMANY, "%.1f km", it) }, p.open) }
        item { Section("Winterwanderwege") }
        items(s?.walks.orEmpty(), key = { "w" + it.name }) { w -> StateRow(w.name, null, w.open) }
        item { Section("Über die App") }
        item {
            Text(
                "Daten: Statusbericht der Aletsch Arena (aletscharena.ch), alle 30 Minuten und beim Öffnen. " +
                    "Lifte und Pisten: © OpenStreetMap-Mitwirkende (ODbL), Stationen: swisstopo. " +
                    "Keine offizielle App der Aletsch Arena. Die Zeiten der Navi sind Schätzungen; Pisten zählen nur von 9 bis 17 Uhr, " +
                    "die Bahn im Tal mit Wartezeit – den Fahrplan bitte prüfen.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        item { OutlinedButton(onClick = { uri.openUri(StatusParser.URL) }) { Text("Statusbericht im Browser öffnen") } }
    }
}

@Composable
private fun Section(title: String) {
    Text(title, Modifier.padding(top = 12.dp, bottom = 4.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun StateRow(name: String, meta: String?, open: Boolean) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyLarge)
            meta?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        Text(if (open) "offen" else "zu", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold,
            color = if (open) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant)
    }
    HorizontalDivider()
}
