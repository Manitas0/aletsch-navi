package de.aletschnavi.app.ui

import android.app.Application
import android.content.Context
import android.location.Location
import androidx.core.content.edit
import androidx.glance.appwidget.updateAll
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import de.aletschnavi.app.data.FoodData
import de.aletschnavi.app.data.SkiData
import de.aletschnavi.app.data.StatusRepository
import de.aletschnavi.app.location.LocationTracker
import de.aletschnavi.app.map.BaseMap
import de.aletschnavi.app.map.Terrain
import de.aletschnavi.app.map.Zone
import de.aletschnavi.app.nav.Network
import de.aletschnavi.app.nav.Plan
import de.aletschnavi.app.widget.StatusWidget
import de.aletschnavi.app.work.Alerts
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import java.time.ZoneId

/** The app's state on Android: the shared [AppModel], kept while the screen turns. */
class AppViewModel(app: Application) : AndroidViewModel(app), UiActions {
    private val model = AppModel(viewModelScope, AndroidHost(app))

    val ui: StateFlow<Ui> get() = model.ui
    val mapAssets: StateFlow<MapAssets?> get() = model.mapAssets

    override fun refresh() = model.refresh()
    override fun update(change: (Query) -> Query) = model.update(change)
    override fun scheduleAlerts() = model.scheduleAlerts()
    override fun cancelAlerts() = model.cancelAlerts()
    override fun onGpsPermission(granted: Boolean) = model.onGpsPermission(granted)

    /** Back on the screen: the permission, the location switch and the warnings may have changed meanwhile. */
    fun onResume() = model.onResume()

    companion object {
        val ZURICH: ZoneId = ZoneId.of("Europe/Zurich")
        fun minutesNow(): Int = de.aletschnavi.app.data.minutesNow()
        const val FIX_MAX_AGE = AppModel.FIX_MAX_AGE
    }
}

/** What the app needs of an Android phone. */
private class AndroidHost(private val app: Application) : Host {
    private val repo = StatusRepository(app)

    override fun loadSki() = SkiData.load(app)
    override fun loadFoods() = FoodData.load(app, Network::name)
    override fun loadBase() = BaseMap.load(app)
    override fun loadTerrain() = Terrain.load(app)
    override fun loadZones() = Zone.load(app)

    override suspend fun cachedStatus() = repo.cached()
    override suspend fun fetchStatus() = repo.fetch()
    override suspend fun statusUpdated() = StatusWidget().updateAll(app)

    override fun gpsAllowed() = LocationTracker.hasPermission(app)
    override fun gpsPrecise() = LocationTracker.hasPrecise(app)
    override fun locationOn() = LocationTracker.isOn(app)
    override fun fixes(): Flow<Fix> = LocationTracker.updates(app).map { it.toFix() }

    override val prefs: Prefs = object : Prefs {
        private val p = app.getSharedPreferences("query", Context.MODE_PRIVATE)
        override fun getString(key: String): String? = p.getString(key, null)
        override fun getInt(key: String, default: Int) = p.getInt(key, default)
        override fun put(strings: Map<String, String?>, ints: Map<String, Int>) = p.edit {
            strings.forEach { (k, v) -> putString(k, v) }
            ints.forEach { (k, v) -> putInt(k, v) }
        }
    }

    override fun alertsPlanned() = Alerts.planned(app)
    override fun scheduleAlerts(route: Plan.Route, goal: String, now: Int, name: String) = Alerts.schedule(app, route, goal, now, name)
    override fun cancelAlerts() = Alerts.cancel(app)
}

private fun Location.toFix() = Fix(
    latitude, longitude, accuracy, time,
    speed = if (hasSpeed()) speed.toDouble() else null,
    bearing = if (hasBearing()) bearing.toDouble() else null,
)
