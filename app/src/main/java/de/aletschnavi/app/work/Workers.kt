package de.aletschnavi.app.work

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.updateAll
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import de.aletschnavi.app.data.StatusRepository
import de.aletschnavi.app.ui.AppViewModel
import de.aletschnavi.app.widget.StatusWidget
import kotlinx.coroutines.CancellationException
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Loads the status report in the background every 30 minutes (with a network) from 6:00 to 22:00, while a widget is
 * on the home screen. The widget is drawn anew either way, so that what is open now follows the clock.
 */
class RefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        // Without a widget on the home screen the app loads the report itself when it opens; at night nothing changes.
        val widgets = runCatching { GlanceAppWidgetManager(applicationContext).getGlanceIds(StatusWidget::class.java) }.getOrDefault(emptyList())
        if (widgets.isEmpty()) return Result.success()
        val minute = AppViewModel.minutesNow()
        if (minute < 360 || minute >= 1320) {
            runCatching { StatusWidget().updateAll(applicationContext) }
            return Result.success()
        }
        val result = try {
            StatusRepository(applicationContext).fetch()
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            Result.retry()
        } catch (e: Exception) {
            Result.success()   // the page could not be read: the last good one stays
        }
        runCatching { StatusWidget().updateAll(applicationContext) }
        return result
    }

    companion object {
        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<RefreshWorker>(30, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork("refresh", ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
