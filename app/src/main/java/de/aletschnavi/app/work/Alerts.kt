package de.aletschnavi.app.work

import androidx.core.content.edit
import android.Manifest
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import de.aletschnavi.app.MainActivity
import de.aletschnavi.app.R
import de.aletschnavi.app.data.hhmm
import de.aletschnavi.app.nav.Kind
import de.aletschnavi.app.nav.Network
import de.aletschnavi.app.nav.Plan
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/** Warnings planned today for the route to [goal] (its key; [name] to show), at these minutes of the day. */
data class AlertPlan(val goal: String, val times: List<Int>, val name: String = Network.name(goal))

/**
 * Warnings 15 minutes before a lift of the route closes. They are alarms, so they come on time even when the phone sleeps
 * in a pocket (a background job could come much later then).
 */
object Alerts {
    const val CHANNEL = "route"
    private const val PREFS = "alerts"
    private const val FIRST_CODE = 100
    private const val MAX = 20
    private val ZURICH: ZoneId = ZoneId.of("Europe/Zurich")

    /** One warning: at minute [at] of today, its notification [id], what it says. */
    private data class Entry(val at: Int, val id: Int, val title: String, val text: String)

    /**
     * The warnings planned today, if any. Alarms that are gone meanwhile (the phone restarted, the app was stopped)
     * are set again, so that what the screen says is what will come.
     */
    fun planned(context: Context, now: Int = minuteNow()): AlertPlan? {
        val (goal, entries) = load(context) ?: return null
        restore(context, entries, now)
        val name = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("name", null) ?: Network.name(goal)
        return AlertPlan(goal, entries.map { it.at }, name)
    }

    /** Sets again the alarms of today's warnings still ahead: after a restart of the phone or an update of the app. */
    fun restore(context: Context, now: Int = minuteNow()) {
        load(context)?.let { (_, entries) -> restore(context, entries, now) }
    }

    private fun restore(context: Context, entries: List<Entry>, now: Int) {
        for (e in entries) if (e.at > now && pending(context, e.id, create = false) == null) arm(context, e)
    }

    private fun load(context: Context): Pair<String, List<Entry>>? {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (p.getString("day", null) != today()) return null
        val goal = p.getString("goal", null) ?: return null
        val entries = runCatching {
            val a = JSONArray(p.getString("entries", "[]"))
            (0 until a.length()).map { i -> a.getJSONObject(i).let { Entry(it.getInt("at"), it.getInt("id"), it.getString("title"), it.getString("text")) } }
        }.getOrDefault(emptyList())
        return if (entries.isEmpty()) null else goal to entries
    }

    /** A warning 15 minutes before each lift of [route] closes, in place of earlier ones. Null when none lies ahead. */
    fun schedule(context: Context, route: Plan.Route, goal: String, now: Int, name: String = Network.name(goal)): AlertPlan? {
        cancel(context)
        val entries = ArrayList<Entry>()
        for (s in route.steps) {
            val close = s.close ?: continue
            val at = close - 15
            if (s.edge.kind != Kind.LIFT || at <= now || entries.any { it.at == at } || entries.size >= MAX) continue
            // A cable car from the valley closes with its last run.
            val title = (if (s.lift?.timetable == true) "Letzte Fahrt Lift ${s.lift.id} um ${hhmm(close)}" else "Lift ${s.lift?.id ?: ""} schliesst um ${hhmm(close)}").replace("  ", " ")
            val text = "${Network.name(s.edge.a)} → ${Network.name(s.edge.b)} auf deinem Weg nach $name: noch 15 Minuten."
            entries += Entry(at, FIRST_CODE + entries.size, title, text)
        }
        if (entries.isEmpty()) return null
        entries.forEach { arm(context, it) }
        val json = JSONArray(entries.map { JSONObject().put("at", it.at).put("id", it.id).put("title", it.title).put("text", it.text) })
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putString("day", today()); putString("goal", goal); putString("name", name); putString("entries", json.toString())
        }
        return AlertPlan(goal, entries.map { it.at }, name)
    }

    /** The alarm of one warning: exact where the phone allows it, else as near as it can while the phone sleeps. */
    private fun arm(context: Context, e: Entry) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val pending = pending(context, e.id, create = true, e) ?: return
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millisOf(e.at), pending)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millisOf(e.at), pending)
    }

    /** The pending broadcast of warning [id]; with [create] false only one that exists. */
    private fun pending(context: Context, id: Int, create: Boolean, e: Entry? = null): PendingIntent? {
        val intent = Intent(context, AlertReceiver::class.java)
        if (e != null) intent.putExtra("id", e.id).putExtra("title", e.title).putExtra("text", e.text)
        val flags = PendingIntent.FLAG_IMMUTABLE or if (create) PendingIntent.FLAG_UPDATE_CURRENT else PendingIntent.FLAG_NO_CREATE
        return PendingIntent.getBroadcast(context, id, intent, flags)
    }

    fun cancel(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java)
        for (i in 0 until MAX) {
            val pending = pending(context, FIRST_CODE + i, create = false) ?: continue
            am?.cancel(pending)
            pending.cancel()
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { clear() }
    }

    fun notify(context: Context, id: Int, title: String, text: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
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
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (e: SecurityException) {
            // The permission was taken back meanwhile: no warning.
        }
    }

    private fun today(): String = LocalDate.now(ZURICH).toString()

    private fun minuteNow(): Int = ZonedDateTime.now(ZURICH).let { it.hour * 60 + it.minute }

    /** Minute [minute] of today in Switzerland, as a moment. */
    private fun millisOf(minute: Int): Long = LocalDate.now(ZURICH).atStartOfDay(ZURICH).plusMinutes(minute.toLong()).toInstant().toEpochMilli()
}

/** After a restart of the phone or an update of the app: the alarms of today's warnings again. */
class AlertsRestorer : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) Alerts.restore(context)
    }
}

/** Shows a warning when its alarm goes off. */
class AlertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val title = intent.getStringExtra("title") ?: return
        Alerts.notify(context, intent.getIntExtra("id", 0), title, intent.getStringExtra("text").orEmpty())
    }
}
