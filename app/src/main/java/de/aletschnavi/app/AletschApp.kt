package de.aletschnavi.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import androidx.work.Configuration
import androidx.work.WorkManager
import de.aletschnavi.app.work.Alerts
import de.aletschnavi.app.work.RefreshWorker

/**
 * WorkManager starts on demand with this configuration (its start-up initializer is removed in the manifest),
 * so the refresh, the warnings and the widget find it ready in any process and in tests.
 */
class AletschApp : Application(), Configuration.Provider {
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setMinimumLoggingLevel(android.util.Log.WARN).build()

    override fun onCreate() {
        super.onCreate()
        val channel = NotificationChannel(Alerts.CHANNEL, "Warnungen zur Route", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Erinnert dich, bevor ein Lift auf deiner Route schliesst"
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        RefreshWorker.schedule(this)
        // Version 1.0 planned its warnings as background jobs; alarms do it now.
        WorkManager.getInstance(this).cancelAllWorkByTag("route-alerts")
    }
}
