package de.aletschnavi.app

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.NotificationManager
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import de.aletschnavi.app.data.StatusParser
import de.aletschnavi.app.nav.Kind
import de.aletschnavi.app.nav.Options
import de.aletschnavi.app.nav.Plan
import de.aletschnavi.app.nav.Planner
import de.aletschnavi.app.nav.Ski
import de.aletschnavi.app.work.AlertReceiver
import de.aletschnavi.app.work.Alerts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId

/** The warnings before a lift closes: alarms at the right moments, kept, cancelled, and shown. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AlertsTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val status = StatusParser.read(javaClass.getResource("/winter.html")!!.readText())
    private val route = Planner(Ski(status.lifts, status.slopes, status.walks), Options()).plan(listOf(listOf("RA"), listOf("BH")), 600) as Plan.Route
    private val alarms get() = shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms

    @Test fun oneAlarmPerLiftThatCloses() {
        val closing = route.steps.filter { it.edge.kind == Kind.LIFT }.mapNotNull { it.close }.map { it - 15 }.distinct()
        assertTrue(closing.isNotEmpty())
        val plan = Alerts.schedule(app, route, "BH", 600)!!
        assertEquals(closing, plan.times)
        assertEquals(closing.size, alarms.size)
        val zurich = ZoneId.of("Europe/Zurich")
        val day = LocalDate.now(zurich).atStartOfDay(zurich).toInstant().toEpochMilli()
        assertEquals(closing.map { day + it * 60_000L }.sorted(), alarms.map { it.triggerAtTime }.sorted())
        assertEquals(plan, Alerts.planned(app, now = 600))
    }

    /** After a restart of the phone the alarms are gone: the next look sets them again, and only those ahead. */
    @Test fun lostAlarmsComeBack() {
        val plan = Alerts.schedule(app, route, "BH", 600)!!
        val am = app.getSystemService(AlarmManager::class.java)
        alarms.forEach { a -> a.operation?.let { am.cancel(it); it.cancel() } }   // as after a restart: alarm and its intent gone
        assertEquals(0, alarms.size)
        assertEquals(plan, Alerts.planned(app, now = 600))
        assertEquals(plan.times.size, alarms.size)
        alarms.forEach { a -> a.operation?.let { am.cancel(it); it.cancel() } }   // as after a restart: alarm and its intent gone
        Alerts.restore(app, now = plan.times.max() - 1)   // only the last one lies ahead
        assertEquals(1, alarms.size)
    }

    @Test fun cancelledAlarmsAreGone() {
        Alerts.schedule(app, route, "BH", 600)
        Alerts.cancel(app)
        assertEquals(0, alarms.size)
        assertNull(Alerts.planned(app))
    }

    @Test fun noAlarmForWhatIsPast() {
        assertNull(Alerts.schedule(app, route, "BH", 1430))
        assertEquals(0, alarms.size)
    }

    @Test fun theAlarmShowsTheWarning() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val nm = app.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(android.app.NotificationChannel(Alerts.CHANNEL, "Warnungen", NotificationManager.IMPORTANCE_HIGH))
        AlertReceiver().onReceive(app, Intent(app, AlertReceiver::class.java).putExtra("id", 100).putExtra("title", "Lift M schliesst um 16:00").putExtra("text", "Noch 15 Minuten."))
        val shown = shadowOf(nm).allNotifications
        assertEquals(1, shown.size)
        assertEquals("Lift M schliesst um 16:00", shadowOf(shown[0]).contentTitle)
    }
}
