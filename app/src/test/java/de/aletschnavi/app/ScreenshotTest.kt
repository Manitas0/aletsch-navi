package de.aletschnavi.app

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import de.aletschnavi.app.data.FoodData
import de.aletschnavi.app.data.SkiData
import de.aletschnavi.app.data.Snapshot
import de.aletschnavi.app.data.StatusParser
import de.aletschnavi.app.nav.LatLon
import de.aletschnavi.app.nav.Motion
import de.aletschnavi.app.nav.Network
import de.aletschnavi.app.work.AlertPlan
import de.aletschnavi.app.nav.Levels
import de.aletschnavi.app.ui.AletschTheme
import de.aletschnavi.app.ui.App
import de.aletschnavi.app.ui.PlacePickerContent
import de.aletschnavi.app.ui.TimeDialog
import de.aletschnavi.app.ui.AppViewModel
import de.aletschnavi.app.ui.Query
import de.aletschnavi.app.ui.Ui
import de.aletschnavi.app.ui.UiActions
import de.aletschnavi.app.ui.buildUi
import org.junit.Rule
import de.aletschnavi.app.nav.Means
import de.aletschnavi.app.ui.DEFAULT_MEANS
import de.aletschnavi.app.ui.MeansItems
import androidx.compose.material3.Surface
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.aletschnavi.app.map.BaseMap
import de.aletschnavi.app.map.Live
import de.aletschnavi.app.map.Pick
import de.aletschnavi.app.map.Proj
import de.aletschnavi.app.ui.MapAssets
import de.aletschnavi.app.ui.MapScreen
import de.aletschnavi.app.ui.MapState
import de.aletschnavi.app.map.Terrain
import de.aletschnavi.app.map.Zone
import de.aletschnavi.app.map.Danger
import de.aletschnavi.app.map.FreerideTap
import androidx.compose.ui.test.hasText
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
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
    // Loaded today at 9:58, so that no notice of an old report shows (but in the test of that notice).
    private val fetched = ZonedDateTime.now(AppViewModel.ZURICH).withHour(9).withMinute(58).toInstant().toEpochMilli()
    private val snap = Snapshot(StatusParser.read(html), fetched)
    private val osm by lazy { SkiData.load(ApplicationProvider.getApplicationContext()) }

    private object NoActions : UiActions {
        override fun refresh() {}
        override fun update(change: (Query) -> Query) {}
        override fun scheduleAlerts() {}
        override fun cancelAlerts() {}
        override fun onGpsPermission(granted: Boolean) {}
    }

    private val foods by lazy { FoodData.load(ApplicationProvider.getApplicationContext(), Network::name) }
    private val friday = LocalDate.of(2026, 12, 18)
    private fun food(name: String) = foods.single { it.name == name }.key

    /** The screen for [q]; unless [means] says otherwise with the train and the walks, as most of these routes cross the valley. */
    private fun ui(
        q: Query, now: Int, gps: Boolean = false, here: LatLon? = null, motion: Motion? = null, alerts: AlertPlan? = null, s: Snapshot = snap,
        means: Set<Means> = Means.entries.toSet(),
    ) = buildUi(s, now, q.copy(means = means), osm, gps = gps, here = here, accuracy = here?.let { 6f }, motion = motion, alerts = alerts, foods = foods, day = friday)

    private fun shot(name: String, ui: Ui, tab: Int = 0, section: Int = 0, dark: Boolean = false, tall: Boolean = false) {
        if (tall) RuntimeEnvironment.setQualifiers("w411dp-h1500dp")
        if (dark) RuntimeEnvironment.setQualifiers("+night")
        rule.setContent { AletschTheme { App(ui, NoActions, tab, section, map = mapAssets) } }
        rule.onRoot().captureRoboImage("build/shots/$name.png")
    }

    private val mapAssets by lazy {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        MapAssets.of(BaseMap.load(ctx), SkiData.load(ctx), Terrain.load(ctx), Zone.load(ctx))
    }

    /** The map alone, looking at [lat], [lon] with [dpPerM] dp a metre, maybe with a card of what was tapped. */
    private fun mapShot(
        name: String, ui: Ui, lat: Double, lon: Double, dpPerM: Float, pick: Pick? = null, dark: Boolean = false,
        state: (Float) -> MapState = { density -> MapState(Proj.x(lon), Proj.y(lat), dpPerM * density) }, waitFor: String? = null,
        height: Int? = null, then: (() -> Unit)? = null,
    ) {
        // The map of a phone: the screen less the status bar, the title and the tabs.
        height?.let { RuntimeEnvironment.setQualifiers("w411dp-h${it}dp-xhdpi") }
        if (dark) RuntimeEnvironment.setQualifiers("+night")
        val density = RuntimeEnvironment.getApplication().resources.displayMetrics.density
        rule.setContent {
            AletschTheme {
                Surface(color = MaterialTheme.colorScheme.background) {
                    MapScreen(ui, mapAssets, NoActions, askGps = {}, showNavi = {}, state = state(density), startPick = pick)
                }
            }
        }
        waitFor?.let { text -> rule.waitUntil(20_000) { rule.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty() } }
        then?.let { it(); rule.waitForIdle() }
        rule.onRoot().captureRoboImage("build/shots/$name.png")
    }

    /** Freeride from the top of the Bettmerhorn to Bettmeralp at danger level 2: the slopes, the line and its numbers. */
    @Test fun freerideLine() {
        val bh = Network.BY_KEY.getValue("BH").points.first()
        mapShot(
            "27_freeride", ui(Query(), now = 630), lat = 46.4005, lon = 8.0700, dpPerM = 0.13f,
            state = { d ->
                MapState(Proj.x(8.0700), Proj.y(46.4005), 0.13f * d, freeride = true, danger = Danger.MODERATE,
                    startX = Proj.x(bh), startY = Proj.y(bh), startName = "Bergstation Lift M", goal = "S:BA")
            },
            waitFor = "m abwärts",
        )
    }

    /** From the Moosfluh to Riederalp at level 2: two lines that go their own ways, each with its number and what sets it apart. */
    @Test fun freerideVariants() {
        val mf = Network.BY_KEY.getValue("MF").points.first()
        mapShot(
            "31_freeride_variants", ui(Query(), now = 630), lat = 46.3880, lon = 8.0390, dpPerM = 0.16f,
            state = { d ->
                MapState(Proj.x(8.0390), Proj.y(46.3880), 0.16f * d, freeride = true, danger = Danger.MODERATE,
                    startX = Proj.x(mf), startY = Proj.y(mf), startName = "Bergstation Lift E", goal = "S:RA")
            },
            waitFor = "m abwärts",
        )
    }

    /**
     * From Riederalp down to Mörel at level 2: above Ried-Mörel the ground within 20 m is steeper than 35°. No line, but
     * where and how steep it gets, in red, and at which level a line would go.
     */
    @Test fun freerideTooSteep() {
        val ra = Network.BY_KEY.getValue("RA").points.first()
        mapShot(
            "28_freeride_too_steep", ui(Query(), now = 630), lat = 46.3670, lon = 8.0380, dpPerM = 0.12f, dark = true,
            state = { d ->
                MapState(Proj.x(8.0380), Proj.y(46.3670), 0.12f * d, freeride = true, danger = Danger.MODERATE,
                    startX = Proj.x(ra), startY = Proj.y(ra), startName = "Riederalp", goal = "S:MO")
            },
            waitFor = "Zu steil",
        )
    }

    /**
     * From the Eggishorn to the Flesch, on a day when run 70 is open: the ground beside it is too steep, so the line
     * follows the run and says so.
     */
    @Test fun freerideOnRuns() {
        val eh = Network.BY_KEY.getValue("EH").points.first()
        val open70 = snap.copy(status = snap.status.copy(slopes = snap.status.slopes.map { if (it.id == "70") it.copy(open = true) else it }))
        mapShot(
            "32_freeride_on_runs", ui(Query(), now = 630, s = open70), lat = 46.4215, lon = 8.0915, dpPerM = 0.28f,
            state = { d ->
                MapState(Proj.x(8.0915), Proj.y(46.4215), 0.28f * d, freeride = true, danger = Danger.MODERATE,
                    startX = Proj.x(eh), startY = Proj.y(eh), startName = "Eggishorn", goal = "S:FL")
            },
            waitFor = "abseits kaum",
        )
    }

    /** The same panel opened, on a phone: the levels, what a tap may set, the variants and every note, scrolling within. */
    @Test fun freerideOpen() {
        val bh = Network.BY_KEY.getValue("BH").points.first()
        mapShot(
            "35_freeride_open", ui(Query(), now = 630), lat = 46.4005, lon = 8.0700, dpPerM = 0.13f, height = 640,
            state = { d ->
                MapState(Proj.x(8.0700), Proj.y(46.4005), 0.13f * d, freeride = true, danger = Danger.MODERATE,
                    startX = Proj.x(bh), startY = Proj.y(bh), startName = "Bergstation Lift M", goal = "S:BA", editGoal = true)
            },
            waitFor = "m abwärts",
            then = { rule.onNodeWithContentDescription("Mehr zeigen").performClick() },
        )
    }

    /** Freeride with the start set on the Bettmerhorn: the goal is marked, and the panel says what a tap may set. */
    @Test fun freerideChooseGoal() {
        val bh = Network.BY_KEY.getValue("BH").points.first()
        mapShot(
            "33_freeride_choose_goal", ui(Query(), now = 630), lat = 46.4005, lon = 8.0700, dpPerM = 0.13f, height = 640,
            state = { d ->
                MapState(Proj.x(8.0700), Proj.y(46.4005), 0.13f * d, freeride = true, danger = Danger.MODERATE,
                    startX = Proj.x(bh), startY = Proj.y(bh), startName = "Bergstation Lift M", editGoal = true)
            },
            waitFor = "für das Ziel",
        )
    }

    /** Freeride from the Moosfluh to a point on the slope above Bettmeralp: the goal as a yellow mark, the line to it. */
    @Test fun freeridePointGoal() {
        val mf = Network.BY_KEY.getValue("MF").points.first()
        val goal = FreerideTap.point(Proj.x(8.05804), Proj.y(46.38953))
        mapShot(
            "34_freeride_point_goal", ui(Query(), now = 630), lat = 46.3900, lon = 8.0480, dpPerM = 0.13f, height = 640,
            state = { d ->
                MapState(Proj.x(8.0480), Proj.y(46.3900), 0.13f * d, freeride = true, danger = Danger.MODERATE,
                    startX = Proj.x(mf), startY = Proj.y(mf), startName = "Bergstation Lift E", goal = goal, goalName = "Punkt auf 1977 m", editGoal = true)
            },
            waitFor = "m abwärts",
        )
    }

    /** The whole ski area, live: open runs and lifts, closed ones pale; you on piste 56 on the way to the Fiescheralp. */
    @Test fun mapOverview() = shot(
        "23_map", ui(Query(goal = "FA"), now = 630, gps = true, here = onPiste56, motion = Motion(9.0, 60.0)), tab = 1,
    )

    /** Close up at Bettmeralp: the route to the Bettmerhorn, the stations, restaurants and you. */
    @Test fun mapCloseUp() = mapShot(
        "24_map_close_up",
        ui(Query(goal = "BH"), now = 630, gps = true, here = LatLon(46.38935, 8.05985), means = DEFAULT_MEANS),
        lat = 46.3935, lon = 8.0655, dpPerM = 0.42f,
    )

    /** At 16:10 the gondola has stopped: on skis from the Bettmerhorn down to Bettmeralp, on the exact line of the open pistes. */
    @Test fun mapRouteOnRuns() = mapShot(
        "29_map_route_runs", ui(Query(start = "BH", goal = "BA"), now = 970, means = DEFAULT_MEANS),
        lat = 46.4010, lon = 8.0720, dpPerM = 0.16f,
    )

    /** The Blausee: the stations of the chairlift and the gondola, where the pistes meet, and the winter walks. */
    @Test fun mapBlausee() = mapShot(
        "30_map_blausee", ui(Query(start = "MF", goal = "BA"), now = 630, means = DEFAULT_MEANS),
        lat = 46.3900, lon = 8.0490, dpPerM = 0.5f,
    )

    /** A lift tapped, in the dark. */
    @Test fun mapLiftTapped() {
        val u = ui(Query(), now = 630)
        val m = Live.lifts(mapAssets.ski, u.snapshot!!.status, 630, 5).first { it.code == "M" }
        mapShot("25_map_lift_dark", u, lat = 46.4000, lon = 8.0700, dpPerM = 0.16f, pick = Pick.OfLift(m), dark = true)
    }

    /** A restaurant tapped: its hours now, and where to go. */
    @Test fun mapRestaurantTapped() {
        val u = ui(Query(), now = 630)
        val f = foods.single { it.name == "Bergrestaurant Bettmerhorn" }
        mapShot("26_map_restaurant", u, lat = 46.4130, lon = 8.0790, dpPerM = 0.6f, pick = Pick.OfFood(f))
    }

    private val onPiste56 = LatLon(46.40454, 8.07635)

    @Test fun naviFirstStart() = shot("01_navi_first_start", ui(Query(), now = 630, means = DEFAULT_MEANS))

    /** Only lifts and runs, as at first: the Fiescheralp is out of reach without the train, and one tap takes it in. */
    @Test fun naviNeedsTrain() = shot("21_navi_needs_train", ui(Query(goal = "FA", start = "RA"), now = 630, means = DEFAULT_MEANS))

    /** The means to choose, as the menu of the chip shows them. */
    @Test fun meansMenu() {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            AletschTheme {
                Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                    Column(Modifier.width(300.dp).padding(vertical = 8.dp)) {
                        MeansItems(DEFAULT_MEANS, Levels.ALL, onToggle = {}, onLevels = {})
                    }
                }
            }
        }
        rule.mainClock.advanceTimeBy(500)
        rule.onRoot().captureRoboImage("build/shots/22_means_menu.png")
    }

    @Test fun naviGpsOnPiste() = shot("02_navi_gps_on_piste", ui(Query(goal = "FA"), now = 630, gps = true, here = onPiste56), tall = true)

    @Test fun naviViaArriveByDark() = shot(
        "03_navi_via_arrive_by_dark",
        ui(Query(goal = "FA", via = "BH", start = "RA", departAt = 600, arriveBy = 690, levels = Levels.NO_BLACK), now = 590, alerts = AlertPlan("FA", listOf(945, 975))),
        dark = true, tall = true,
    )

    @Test fun naviShut() = shot("04_navi_shut", ui(Query(goal = "EH", start = "FA"), now = 630))

    @Test fun naviTight() = shot("05_navi_tight", ui(Query(goal = "FA", start = "RA"), now = 935), tall = true)

    @Test fun naviNight() = shot("06_navi_night", ui(Query(goal = "FA", start = "RA"), now = 1300), dark = true)

    /** Riding lift M up to the Bettmerhorn (halfway, heading north-east), the goal Fiescheralp. */
    @Test fun naviOnLift() = shot(
        "13_navi_on_lift",
        ui(Query(goal = "FA"), now = 630, gps = true, here = LatLon(46.40131, 8.07075), motion = Motion(4.5, 26.0)), tall = true,
    )

    /** Large text (150 %) on a small phone: the chips wrap and nothing runs off the screen. */
    @Config(qualifiers = "w360dp-h1600dp-xhdpi")
    @Test fun largeText() {
        RuntimeEnvironment.setFontScale(1.5f)
        shot("14_large_text", ui(Query(goal = "BH", start = "RA", arriveBy = 690), now = 630, means = DEFAULT_MEANS))
    }

    /** A report from yesterday, with no connection. */
    @Test fun oldReport() = shot(
        "15_old_report",
        ui(Query(goal = "BH", start = "RA"), now = 540, s = snap.copy(fetchedAt = System.currentTimeMillis() - 26 * 3_600_000L))
            .copy(error = "Keine Verbindung – letzter Stand wird gezeigt"),
    )

    /** Late at night the first cable car leaves at 6:00: the verdict says so instead of "Schaffst du". */
    @Test fun naviEarlyMorning() = shot("16_navi_early_morning", ui(Query(goal = "FA", start = "BA"), now = 45))

    /** Lunch at the Bettmerhorn on the way to the Fiescheralp: the pause, the walk, the hours and the latest time to go on. */
    @Test fun naviLunchOnTheWay() = shot(
        "17_navi_lunch_on_the_way",
        ui(Query(goal = "FA", start = "RA", via = food("Bergrestaurant Bettmerhorn"), viaStay = 60), now = 600), tall = true,
    )

    /** A restaurant as the goal, with the walk from the station and its hours. */
    @Test fun naviToRestaurant() = shot("18_navi_to_restaurant", ui(Query(goal = food("Bergfreund"), start = "RA"), now = 600), tall = true)

    /** A pause too long for the last lifts: the screen says how long it may be. */
    @Test fun naviPauseTooLong() = shot(
        "19_navi_pause_too_long",
        ui(Query(goal = "FA", start = "RA", via = food("Bergrestaurant Bettmerhorn"), viaStay = 120), now = 900),
    )

    /** The restaurant at the arrival time is closed by its hours. */
    @Test fun naviRestaurantClosed() = shot("19b_navi_restaurant_closed", ui(Query(goal = food("Gletschertisch"), start = "RA"), now = 700), dark = true)

    @Test fun food() = shot("20_food", ui(Query(), now = 630), tab = 2, section = 3, tall = true)

    @Test fun lifts() = shot("07_lifts", ui(Query(), now = 630), tab = 2, section = 0, tall = true)

    @Test fun slopes() = shot("08_slopes", ui(Query(), now = 630), tab = 2, section = 1)

    @Test fun more() = shot("09_more", ui(Query(), now = 630), tab = 2, section = 2, tall = true, dark = true)

    @Test fun naviGpsWalk() = shot("10_navi_gps_walk", ui(Query(goal = "BH"), now = 630, gps = true, here = LatLon(46.37990, 8.03329)), tall = true)

    // A dialog on its own, with the clock standing still. (The place picker has a text field: under Robolectric a dialog's
    // text field never lets the test rest, so it has no picture here.)
    /** The place picker as it fills the screen (drawn here without its dialog window). */
    @Test fun placePicker() {
        rule.setContent { AletschTheme { PlacePickerContent("Wohin?", allowGps = false, foods = foods, day = friday, now = 630, onPick = {}, onDismiss = {}) } }
        rule.onRoot().captureRoboImage("build/shots/10b_place_picker.png")
    }

    /** The places to eat in the picker, with their hours now. */
    @Test fun placePickerFood() {
        rule.setContent { AletschTheme { PlacePickerContent("Über welchen Ort?", allowGps = false, foods = foods, day = friday, now = 630, onPick = {}, onDismiss = {}, initialFood = true) } }
        rule.onRoot().captureRoboImage("build/shots/10c_place_picker_food.png")
    }

    @Test fun timePicker() = dialog("10d_time_picker") { TimeDialog("Ankunft spätestens", null, 630, "Keine", {}, {}) }

    private fun dialog(name: String, content: @Composable () -> Unit) {
        rule.mainClock.autoAdvance = false
        rule.setContent { AletschTheme { content() } }
        rule.mainClock.advanceTimeBy(500)
        rule.onNode(isDialog()).captureRoboImage("build/shots/$name.png")
    }
}
