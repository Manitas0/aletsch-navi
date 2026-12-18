package de.aletschnavi.app

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import de.aletschnavi.app.data.OsmData
import de.aletschnavi.app.data.Snapshot
import de.aletschnavi.app.data.StatusParser
import de.aletschnavi.app.nav.LatLon
import de.aletschnavi.app.nav.Levels
import de.aletschnavi.app.ui.AletschTheme
import de.aletschnavi.app.ui.App
import de.aletschnavi.app.ui.TimeDialog
import de.aletschnavi.app.ui.AppViewModel
import de.aletschnavi.app.ui.Query
import de.aletschnavi.app.ui.Ui
import de.aletschnavi.app.ui.UiActions
import de.aletschnavi.app.ui.buildUi
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.ZonedDateTime

/**
 * Renders the screens with the saved report of 18 December 2026 into app/build/shots, to look at them.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h914dp-xhdpi")
class ScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private val html = javaClass.getResource("/winter.html")!!.readText()
    private val fetched = ZonedDateTime.of(2026, 12, 18, 9, 58, 0, 0, AppViewModel.ZURICH).toInstant().toEpochMilli()
    private val snap = Snapshot(StatusParser.read(html), fetched)
    private val osm by lazy { OsmData.load(ApplicationProvider.getApplicationContext()) }

    private object NoActions : UiActions {
        override fun refresh() {}
        override fun update(change: (Query) -> Query) {}
        override fun scheduleAlerts() {}
        override fun cancelAlerts() {}
        override fun onGpsPermission(granted: Boolean) {}
    }

    private fun ui(q: Query, now: Int, gps: Boolean = false, here: LatLon? = null, alerts: Int = 0) =
        buildUi(snap, false, null, gps, true, here, here?.let { 6f }, q, now, alerts, osm)

    private fun shot(name: String, ui: Ui, tab: Int = 0, dark: Boolean = false, tall: Boolean = false) {
        if (tall) RuntimeEnvironment.setQualifiers("w411dp-h1500dp")
        if (dark) RuntimeEnvironment.setQualifiers("+night")
        rule.setContent { AletschTheme { App(ui, NoActions, tab) } }
        rule.onRoot().captureRoboImage("build/shots/$name.png")
    }

    private val onPiste56 = LatLon(46.40454, 8.07635)

    @Test fun naviFirstStart() = shot("01_navi_first_start", ui(Query(), now = 630))

    @Test fun naviGpsOnPiste() = shot("02_navi_gps_on_piste", ui(Query(goal = "FA"), now = 630, gps = true, here = onPiste56), tall = true)

    @Test fun naviViaArriveByDark() = shot(
        "03_navi_via_arrive_by_dark",
        ui(Query(goal = "FA", via = "BH", start = "RA", departAt = 600, arriveBy = 690, levels = Levels.NO_BLACK), now = 590, alerts = 2),
        dark = true, tall = true,
    )

    @Test fun naviShut() = shot("04_navi_shut", ui(Query(goal = "EH", start = "FA"), now = 630))

    @Test fun naviTight() = shot("05_navi_tight", ui(Query(goal = "FA", start = "RA"), now = 935), tall = true)

    @Test fun naviNight() = shot("06_navi_night", ui(Query(goal = "FA", start = "RA"), now = 1300), dark = true)

    @Test fun lifts() = shot("07_lifts", ui(Query(), now = 630), tab = 1)

    @Test fun slopes() = shot("08_slopes", ui(Query(), now = 630), tab = 2)

    @Test fun more() = shot("09_more", ui(Query(), now = 630), tab = 3, tall = true)

    @Test fun naviGpsWalk() = shot("10_navi_gps_walk", ui(Query(goal = "BH"), now = 630, gps = true, here = LatLon(46.37990, 8.03329)), tall = true)

    // A dialog on its own, with the clock standing still. (The place picker has a text field: under Robolectric a dialog's
    // text field never lets the test rest, so it has no picture here.)
    @Test fun timePicker() = dialog("10d_time_picker") { TimeDialog("Ankunft spätestens", null, 630, "Keine", {}, {}) }

    private fun dialog(name: String, content: @Composable () -> Unit) {
        rule.mainClock.autoAdvance = false
        rule.setContent { AletschTheme { content() } }
        rule.mainClock.advanceTimeBy(500)
        rule.onNode(isDialog()).captureRoboImage("build/shots/$name.png")
    }
}
