package de.aletschnavi.app

import android.Manifest
import android.app.Application
import android.location.Location
import android.location.LocationManager
import android.os.Looper
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.ExperimentalGlanceApi
import androidx.glance.appwidget.compose
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.work.WorkManager
import com.github.takahirom.roborazzi.captureRoboImage
import de.aletschnavi.app.widget.StatusWidget
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The real app on the JVM: Application, WorkManager, activity, view model, the saved report as cache and the GPS listener,
 * with a position in the middle of piste 56. And the home screen widget as a launcher would draw it.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h914dp-xhdpi")
class AppStartTest {
    @get:Rule val rule = createEmptyComposeRule()

    private val html = javaClass.getResource("/winter.html")!!.readText()
    private val app get() = ApplicationProvider.getApplicationContext<Application>()

    @Test fun appStartsAndFollowsGps() {
        File(app.filesDir, "status.html").writeText(html)
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        val lm = app.getSystemService(LocationManager::class.java)
        shadowOf(lm).setLocationEnabled(true)
        shadowOf(lm).setProviderEnabled(LocationManager.GPS_PROVIDER, true)
        app.getSharedPreferences("query", 0).edit().putString("goal", "FA").commit()
        ActivityScenario.launch(MainActivity::class.java).use {
            shadowOf(Looper.getMainLooper()).idle()
            shadowOf(lm).simulateLocation(Location(LocationManager.GPS_PROVIDER).apply {
                latitude = 46.40454; longitude = 8.07635; accuracy = 6f; time = System.currentTimeMillis()
            })
            rule.waitUntil(10_000) { rule.onAllNodesWithText("auf Piste 56", substring = true).fetchSemanticsNodes().isNotEmpty() }
            rule.waitUntil(10_000) { rule.onAllNodesWithText("Fiescheralp", substring = true).fetchSemanticsNodes().isNotEmpty() }
            rule.onRoot().captureRoboImage("build/shots/11_app_start.png")
        }
        // The background refresh is planned once.
        val work = WorkManager.getInstance(app).getWorkInfosForUniqueWork("refresh").get()
        assertTrue("refresh not planned: $work", work.size == 1)
    }

    @Test fun widgetSmall() = widget(110, 80)
    @Test fun widgetMedium() = widget(250, 110)
    @Test fun widgetLarge() = widget(250, 180)

    /** The home screen widget at a size of [w] x [h] dp, as a launcher would draw it. */
    @OptIn(ExperimentalGlanceApi::class)
    private fun widget(w: Int, h: Int) {
        File(app.filesDir, "status.html").writeText(html)
        val views = runBlocking { StatusWidget().compose(app, size = DpSize(w.dp, h.dp)) }
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val frame = FrameLayout(activity)
        val d = activity.resources.displayMetrics.density
        activity.setContentView(frame, ViewGroup.LayoutParams((w * d).toInt(), (h * d).toInt()))
        frame.addView(views.apply(activity, frame))
        shadowOf(Looper.getMainLooper()).idle()
        frame.captureRoboImage("build/shots/12_widget_${w}x$h.png")
    }
}
