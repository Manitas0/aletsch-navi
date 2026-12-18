package de.aletschnavi.app.work

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.glance.appwidget.updateAll
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import de.aletschnavi.app.MainActivity
import de.aletschnavi.app.R
import de.aletschnavi.app.data.StatusRepository
import de.aletschnavi.app.data.hhmm
import de.aletschnavi.app.nav.Kind
import de.aletschnavi.app.nav.Network
import de.aletschnavi.app.nav.Plan
import de.aletschnavi.app.widget.StatusWidget
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Loads the status report in the background every 30 minutes (with a network), for the widget and the next start of the app. */
class RefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        StatusRepository(applicationContext).fetch()
        StatusWidget().updateAll(applicationContext)
        Result.success()
    } catch (e: IOException) {
        Result.retry()
    } catch (e: Exception) {
        Result.success()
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

/** Shows one warning of a route. */
class AlertWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val title = inputData.getString("title") ?: return Result.success()
        Alerts.notify(applicationContext, inputData.getInt("id", 0), title, inputData.getString("text").orEmpty())
        return Result.success()
    }
}

object Alerts {
    const val CHANNEL = "route"
    private const val TAG = "route-alerts"

    /** A warning 15 minutes before each lift of the route closes. Returns how many were planned. */
    fun schedule(context: Context, route: Plan.Route, goal: String, now: Int): Int {
        val wm = WorkManager.getInstance(context)
        wm.cancelAllWorkByTag(TAG)
        var n = 0
        for (s in route.steps) {
            val close = s.close ?: continue
            if (s.edge.kind != Kind.LIFT) continue
            val wait = close - 15 - now
            if (wait <= 0) continue
            val title = "Lift ${s.lift?.id ?: ""} schliesst um ${hhmm(close)}".replace("  ", " ")
            val text = "${Network.name(s.edge.a)} → ${Network.name(s.edge.b)} auf deinem Weg nach $goal: noch 15 Minuten."
            val request = OneTimeWorkRequestBuilder<AlertWorker>()
                .setInitialDelay(wait.toLong(), TimeUnit.MINUTES)
                .setInputData(workDataOf("title" to title, "text" to text, "id" to 100 + n))
                .addTag(TAG)
                .build()
            wm.enqueue(request)
            n++
        }
        return n
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelAllWorkByTag(TAG)
    }

    fun notify(context: Context, id: Int, title: String, text: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val open = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_navi)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (e: SecurityException) {
            // The permission was taken back meanwhile: no warning.
        }
    }
}
