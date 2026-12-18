package de.aletschnavi.app.ui

import android.app.Application
import android.content.Context
import androidx.glance.appwidget.updateAll
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import de.aletschnavi.app.data.OsmData
import de.aletschnavi.app.data.Snapshot
import de.aletschnavi.app.data.StatusRepository
import de.aletschnavi.app.location.LocationTracker
import de.aletschnavi.app.nav.Geo
import de.aletschnavi.app.nav.Kind
import de.aletschnavi.app.nav.LatLon
import de.aletschnavi.app.nav.Levels
import de.aletschnavi.app.nav.Network
import de.aletschnavi.app.nav.Options
import de.aletschnavi.app.nav.Plan
import de.aletschnavi.app.nav.Planner
import de.aletschnavi.app.nav.Ski
import de.aletschnavi.app.nav.Where
import de.aletschnavi.app.widget.StatusWidget
import de.aletschnavi.app.work.Alerts
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.roundToInt

enum class Pace(val label: String, val factor: Double) { SLOW("Gemütlich", 1.5), NORMAL("Normal", 1.0), FAST("Zügig", 0.75) }

/** What the person chose: goal, a stop on the way, a start (null = GPS), times and how they ski. */
data class Query(
    val goal: String? = null,
    val via: String? = null,
    val start: String? = null,
    val departAt: Int? = null,
    val arriveBy: Int? = null,
    val pace: Pace = Pace.NORMAL,
    val levels: Levels = Levels.ALL,
)

/** The way from the phone to where the route begins. */
data class Approach(val text: String, val meters: Double?, val compass: String?)

data class Ui(
    val snapshot: Snapshot? = null,
    val loading: Boolean = false,
    val error: String? = null,
    val now: Int = 0,
    val gpsAllowed: Boolean = false,
    val locationOn: Boolean = true,
    val location: LatLon? = null,
    val accuracy: Float? = null,
    val where: Where? = null,
    val query: Query = Query(),
    val startKey: String? = null,
    val startAt: Int = 0,
    val startNote: String? = null,
    val plan: Plan? = null,
    val approach: Approach? = null,
    val alerts: Int = 0,
)

/** What the screens can ask for. The view model does it; previews and tests pass their own. */
interface UiActions {
    fun refresh()
    fun update(change: (Query) -> Query)
    fun scheduleAlerts()
    fun cancelAlerts()
    fun onGpsPermission(granted: Boolean)
}

class AppViewModel(app: Application) : AndroidViewModel(app), UiActions {
    private val repo = StatusRepository(app)
    private val osm by lazy { OsmData.load(app) }
    private val prefs = app.getSharedPreferences("query", Context.MODE_PRIVATE)

    private val snapshot = MutableStateFlow<Snapshot?>(null)
    private val loading = MutableStateFlow(false)
    private val error = MutableStateFlow<String?>(null)
    private val location = MutableStateFlow<android.location.Location?>(null)
    private val gpsAllowed = MutableStateFlow(LocationTracker.hasPermission(app))
    private val locationOn = MutableStateFlow(LocationTracker.isOn(app))
    private val query = MutableStateFlow(loadQuery())
    private val clock = MutableStateFlow(minutesNow())
    private val alerts = MutableStateFlow(0)
    private var gpsJob: Job? = null

    private data class Load(val snap: Snapshot?, val loading: Boolean, val error: String?)
    private data class Gps(val loc: android.location.Location?, val allowed: Boolean, val on: Boolean)

    val ui: StateFlow<Ui> = combine(
        combine(snapshot, loading, error) { s, l, e -> Load(s, l, e) },
        combine(location, gpsAllowed, locationOn) { loc, g, on -> Gps(loc, g, on) },
        query, clock, alerts,
    ) { load, gps, q, now, al ->
        buildUi(
            load.snap, load.loading, load.error, gps.allowed, gps.on,
            gps.loc?.let { LatLon(it.latitude, it.longitude) }, gps.loc?.accuracy, q, now, al, osm,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Ui())

    init {
        viewModelScope.launch {
            snapshot.value = repo.cached()
            refresh()
        }
        viewModelScope.launch {
            while (true) { delay(20_000); clock.value = minutesNow() }
        }
        if (gpsAllowed.value) startGps()
    }

    override fun refresh() {
        if (loading.value) return
        viewModelScope.launch {
            loading.value = true
            try {
                snapshot.value = repo.fetch()
                error.value = null
                StatusWidget().updateAll(getApplication<Application>())
            } catch (e: Exception) {
                error.value = if (snapshot.value != null) "Keine Verbindung – letzter Stand wird gezeigt" else "Keine Verbindung zur Aletsch Arena"
            } finally {
                loading.value = false
                clock.value = minutesNow()
            }
        }
    }

    /** Back in the app: the clock, the permission, the location switch and, after 10 minutes, the report anew. */
    fun onResume() {
        clock.value = minutesNow()
        locationOn.value = LocationTracker.isOn(getApplication<Application>())
        onGpsPermission(false)
        val at = snapshot.value?.fetchedAt ?: 0L
        if (System.currentTimeMillis() - at > 10 * 60_000L) refresh()
    }

    override fun onGpsPermission(granted: Boolean) {
        gpsAllowed.value = granted || LocationTracker.hasPermission(getApplication<Application>())
        if (gpsAllowed.value) startGps()
    }

    private fun startGps() {
        if (gpsJob?.isActive == true) return
        gpsJob = viewModelScope.launch { LocationTracker.updates(getApplication<Application>()).collect { location.value = it } }
    }

    override fun update(change: (Query) -> Query) {
        val q = change(query.value)
        query.value = q
        prefs.edit().putString("goal", q.goal).putString("via", q.via).putString("start", q.start)
            .putString("pace", q.pace.name).putString("levels", q.levels.name).apply()
    }

    /** Warnings 15 minutes before each lift of the route closes. */
    override fun scheduleAlerts() {
        val u = ui.value
        val r = u.plan as? Plan.Route ?: return
        alerts.value = Alerts.schedule(getApplication<Application>(), r, u.query.goal?.let(Network::name) ?: "Ziel", u.now)
    }

    override fun cancelAlerts() {
        Alerts.cancel(getApplication<Application>())
        alerts.value = 0
    }

    private fun loadQuery() = Query(
        goal = prefs.getString("goal", null)?.takeIf { it in Network.BY_KEY },
        via = prefs.getString("via", null)?.takeIf { it in Network.BY_KEY },
        start = prefs.getString("start", null)?.takeIf { it in Network.BY_KEY },
        pace = runCatching { Pace.valueOf(prefs.getString("pace", "NORMAL")!!) }.getOrDefault(Pace.NORMAL),
        levels = runCatching { Levels.valueOf(prefs.getString("levels", "ALL")!!) }.getOrDefault(Levels.ALL),
    )

    companion object {
        val ZURICH: ZoneId = ZoneId.of("Europe/Zurich")
        fun minutesNow(): Int = ZonedDateTime.now(ZURICH).let { it.hour * 60 + it.minute }
    }
}

/**
 * The whole screen state from what is known: the report, the position, the choices and the time.
 * Pure, so tests can feed it any position and hour.
 */
fun buildUi(
    snap: Snapshot?, loading: Boolean, error: String?, gps: Boolean, locationOn: Boolean,
    here: LatLon?, accuracy: Float?, q: Query, now: Int, al: Int, osm: OsmData,
): Ui {
    val where = here?.let { Geo.locate(it, osm.pistes) }
    val leave = q.departAt ?: now
    // The start: chosen, or from GPS (near a place: walk there; on a piste: go on from its end).
    var startKey: String? = null
    var startAt = leave
    var note: String? = null
    var approach: Approach? = null
    if (q.start != null) {
        startKey = q.start
        note = "Start: " + Network.name(q.start)
    } else when (where) {
        is Where.AtPlace -> {
            startKey = where.place.key
            startAt = leave + (where.meters / 70.0).roundToInt()
            note = if (where.meters <= 150) "GPS: bei ${where.place.name}" else "GPS: ${Geo.meters(where.meters.toDouble())} von ${where.place.name}"
        }
        is Where.OnPiste -> {
            startKey = where.edge.b
            startAt = leave + where.minutesLeft
            note = "GPS: auf Piste ${where.ref} → ${Network.name(where.edge.b)}, noch ca. ${where.minutesLeft} Min"
        }
        is Where.Far -> note = "Du bist ${String.format(java.util.Locale.GERMANY, "%.0f", where.km)} km vom Skigebiet entfernt – wähle den Start selbst"
        null -> note = when {
            !gps -> null
            !locationOn -> "Standort ist am Handy ausgeschaltet"
            else -> "Suche GPS …"
        }
    }
    val status = snap?.status
    val goal = q.goal
    fun planFrom(at: Int): Plan? = if (status != null && startKey != null && goal != null) {
        val stops = listOfNotNull(listOf(startKey), q.via?.let { listOf(it) }, listOf(goal))
        Planner(Ski(status.lifts, status.slopes, status.walks), Options(q.pace.factor, q.levels)).plan(stops, at)
    } else null
    // From the phone to the first boarding point: the valley station of a lift, or the place where a run, walk or train begins.
    fun approachTo(p: Plan?): Approach? {
        if (here == null || q.start != null || p !is Plan.Route || p.steps.isEmpty() || where is Where.OnPiste) return null
        val first = p.steps.first()
        val target = (if (first.edge.kind == Kind.LIFT) first.lift?.id?.let { osm.lifts[it]?.from } else null)
            ?: Network.BY_KEY.getValue(first.edge.a).points.minBy { Geo.distance(here, it) }
        val m = Geo.distance(here, target)
        val what = if (first.edge.kind == Kind.LIFT) "Zur Talstation ${first.lift?.id ?: ""}".trim() else "Zum Start in ${Network.name(first.edge.a)}"
        return Approach(what, m, if (m > 30) Geo.compass(Geo.bearing(here, target)) else null)
    }
    var plan = planFrom(startAt)
    approach = approachTo(plan)
    // Near a place, the walk counts to where the route really begins (a village can be long), at about 70 m a minute.
    if (where is Where.AtPlace && approach?.meters != null) {
        val walked = leave + (approach.meters / 70.0).roundToInt()
        if (walked != startAt) {
            startAt = walked
            plan = planFrom(startAt)
            approach = approachTo(plan)
        }
    }
    return Ui(
        snapshot = snap, loading = loading, error = error, now = now, gpsAllowed = gps, locationOn = locationOn,
        location = here, accuracy = accuracy, where = where, query = q,
        startKey = startKey, startAt = startAt, startNote = note, plan = plan, approach = approach, alerts = al,
    )
}
