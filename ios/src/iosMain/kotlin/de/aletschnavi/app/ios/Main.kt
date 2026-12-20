package de.aletschnavi.app.ios

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.window.ComposeUIViewController
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.aletschnavi.app.ui.AletschTheme
import de.aletschnavi.app.ui.AppFrame
import de.aletschnavi.app.ui.AppModel
import de.aletschnavi.app.ui.MapState
import de.aletschnavi.app.map.Danger
import de.aletschnavi.app.map.FreerideTap
import de.aletschnavi.app.map.Proj
import de.aletschnavi.app.nav.Network
import kotlinx.coroutines.flow.drop
import platform.Foundation.NSProcessInfo
import platform.UIKit.UIViewController

/** The app's screen, for the Swift side (iosApp/App.swift). */
@Suppress("FunctionName", "unused")
fun MainViewController(): UIViewController = ComposeUIViewController { AletschTheme { IosApp() } }

/** The app on iOS: the shared [AppModel] with the iPhone's [IosHost], in the shared [AppFrame]. */
@Composable
fun IosApp() {
    val scope = rememberCoroutineScope()
    val host = remember { IosHost() }
    val model = remember { AppModel(scope, host) }
    val ui by model.ui.collectAsStateWithLifecycle()
    val map by model.mapAssets.collectAsStateWithLifecycle()
    // Back on the screen: the permission, the location switch and the warnings may have changed meanwhile.
    LifecycleResumeEffect(model) {
        model.onResume()
        onPauseOrDispose { }
    }
    // The answer to the location question comes later than the question.
    LaunchedEffect(model) { host.authorization.drop(1).collect { model.onGpsPermission(host.gpsAllowed()) } }
    // Started with a goal and a start ("gps" for the position), as the pictures of the build are: planned at once.
    LaunchedEffect(model) {
        val goal = Launch.value("goal") ?: return@LaunchedEffect
        val start = Launch.value("start")
        model.update { it.copy(goal = goal, start = if (start == null) it.start else start.takeUnless { s -> s == "gps" }) }
    }
    // Started with "-freeride BH>BA" (a picture of the build): freeride from the one station to the other, danger 2.
    val mapState = rememberSaveable(saver = MapState.Saver) { MapState() }
    LaunchedEffect(mapState) {
        val (from, to) = Launch.value("freeride")?.split(">")?.takeIf { it.size == 2 } ?: return@LaunchedEffect
        val at = Network.BY_KEY[from]?.points?.firstOrNull() ?: return@LaunchedEffect
        mapState.danger = Danger.MODERATE
        mapState.set(FreerideTap.Start(Proj.x(at), Proj.y(at), Network.name(from)))
        mapState.set(FreerideTap.Goal("S:$to", Network.name(to)))
        mapState.freeride = true
    }
    AppFrame(
        ui, model,
        askGps = host::askGps,
        askAlerts = { host.askAlerts(model::scheduleAlerts) },
        startTab = Launch.value("tab")?.toIntOrNull() ?: 0,
        statusSection = Launch.value("section")?.toIntOrNull() ?: 0,
        map = map,
        mapState = mapState,
    )
}

/** What the app was started with: "-tab 1", "-goal BA". */
private object Launch {
    private val args: List<String> = NSProcessInfo.processInfo.arguments.map { it.toString() }
    fun value(name: String): String? = args.indexOf("-$name").takeIf { it >= 0 }?.let { args.getOrNull(it + 1) }
}
