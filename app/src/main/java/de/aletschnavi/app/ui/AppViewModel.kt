package de.aletschnavi.app.ui

import androidx.core.content.edit
import android.app.Application
import android.content.Context
import android.location.Location
import androidx.glance.appwidget.updateAll
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import de.aletschnavi.app.data.OsmData
import de.aletschnavi.app.data.Snapshot
import de.aletschnavi.app.data.StatusParser
import de.aletschnavi.app.data.StatusRepository
import de.aletschnavi.app.location.LocationTracker
import de.aletschnavi.app.nav.Geo
import de.aletschnavi.app.nav.Kind
import de.aletschnavi.app.nav.LatLon
import de.aletschnavi.app.nav.Levels
import de.aletschnavi.app.nav.Motion
import de.aletschnavi.app.nav.Network
import de.aletschnavi.app.nav.Options
import de.aletschnavi.app.nav.Plan
import de.aletschnavi.app.nav.Planner
import de.aletschnavi.app.nav.Ski
import de.aletschnavi.app.nav.Where
import de.aletschnavi.app.widget.StatusWidget
import de.aletschnavi.app.work.AlertPlan
import de.aletschnavi.app.work.Alerts
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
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
    /** Only the approximate location is allowed. */
    val roughOnly: Boolean = false,
    val locationOn: Boolean = true,
    val location: LatLon? = null,
    val accuracy: Float? = null,
    val where: Where? = null,
    val query: Query = Query(),
    /** The start comes from the GPS (a place, a piste or a lift nearby). */
    val startFromGps: Boolean = false,
    /** The departure chosen, while it lies ahead; null for now. */
    val departAt: Int? = null,
    val startKey: String? = null,
    val startAt: Int = 0,
    val startNote: String? = null,
    val plan: Plan? = null,
    val approach: Approach? = null,
    /** Warnings planned for a route, while one of them lies ahead. */
    val alerts: AlertPlan? = null,
)

/** What the screens can ask for. The view model does it; previews and tests pass their own. */
interface UiActions {
    fun refresh()
    fun update(change: (Query) -> Query)
    fun scheduleAlerts()
    fun cancelAlerts()
    fun onGpsPermission(granted: Boolean)
}

@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModel(app: Application) : AndroidViewModel(app), UiActions {
    private val repo = StatusRepository(app)
    private val osm by lazy { OsmData.load(app) }
    private val prefs = app.getSharedPreferences("query", Context.MODE_PRIVATE)

    private val snapshot = MutableStateFlow<Snapshot?>(null)
    private val loading = MutableStateFlow(false)
    private val error = MutableStateFlow<String?>(null)
    private val gpsAllowed = MutableStateFlow(LocationTracker.hasPermission(app))
    private val precise = MutableStateFlow(LocationTracker.hasPrecise(app))
    private val locationOn = MutableStateFlow(LocationTracker.isOn(app))
    private val query = MutableStateFlow(loadQuery())
    private val alerts = MutableStateFlow(Alerts.planned(app))
    @Volatile private var lastFix: Location? = null
    @Volatile private var lastAttempt = 0L

    /** Positions only while the screen is shown: the GPS stops 5 seconds after the app leaves the screen. */
    private val fixes: Flow<Location?> = gpsAllowed.flatMapLatest { ok ->
        if (!ok) flowOf(null)
        else LocationTracker.updates(app).onEach { lastFix = it }.map<Location, Location?> { it }.onStart { emit(lastFix) }
    }

    /**
     * The minute of the day at each full minute, while the screen is shown. Each minute it also looks whether location is
     * switched on, and loads the report anew when it is 15 minutes old (after a failure, at most every 5 minutes).
     */
    private val clock: Flow<Int> = flow {
        while (true) {
            emit(minutesNow())
            locationOn.value = LocationTracker.isOn(getApplication<Application>())
            val t = System.currentTimeMillis()
            if (t - (snapshot.value?.fetchedAt ?: 0L) > 15 * 60_000L && t - lastAttempt > 5 * 60_000L) refresh()
            delay(60_000L - System.currentTimeMillis() % 60_000L)
        }
    }

    private data class Load(val snap: Snapshot?, val loading: Boolean, val error: String?)
    private data class Gps(val fix: Location?, val allowed: Boolean, val precise: Boolean, val on: Boolean)

    val ui: StateFlow<Ui> = combine(
        combine(snapshot, loading, error) { s, l, e -> Load(s, l, e) },
        combine(fixes, gpsAllowed, precise, locationOn) { f, g, p, on -> Gps(f, g, p, on) },
        query, clock, alerts,
    ) { load, gps, q, now, al -> build(load, gps, q, now, al) }
        .flowOn(Dispatchers.Default)   // the planner and the search on the map stay off the main thread
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Ui(now = minutesNow()))

    init {
        viewModelScope.launch {
            val cached = repo.cached()
            if (snapshot.value == null) snapshot.value = cached
            refresh()
        }
    }

    private fun build(load: Load, gps: Gps, q: Query, now: Int, al: AlertPlan?): Ui {
        val age = gps.fix?.let { System.currentTimeMillis() - it.time }
        val fix = gps.fix?.takeIf { age!! < FIX_MAX_AGE }
        return buildUi(
            snap = load.snap, now = now, q = q, osm = osm, loading = load.loading, error = load.error,
            gps = gps.allowed, precise = gps.precise, locationOn = gps.on,
            here = fix?.let { LatLon(it.latitude, it.longitude) }, accuracy = fix?.accuracy,
            motion = fix?.takeIf { it.hasSpeed() && it.hasBearing() }?.let { Motion(it.speed.toDouble(), it.bearing.toDouble()) },
            stale = age != null && age >= 10 * 60_000L, alerts = al,
        )
    }

    override fun refresh() {
        viewModelScope.launch(Dispatchers.Main.immediate) {
            if (loading.value) return@launch
            loading.value = true
            lastAttempt = System.currentTimeMillis()
            try {
                snapshot.value = repo.fetch()
                error.value = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: StatusParser.ParseException) {
                error.value = "Der Statusbericht hat sich geändert und lässt sich nicht lesen" + if (snapshot.value != null) " – letzter Stand wird gezeigt" else ""
            } catch (e: Exception) {
                error.value = if (snapshot.value != null) "Keine Verbindung – letzter Stand wird gezeigt" else "Keine Verbindung zur Aletsch Arena"
            } finally {
                loading.value = false
            }
            if (error.value == null) runCatching { StatusWidget().updateAll(getApplication<Application>()) }
        }
    }

    /** Back on the screen: the permission, the location switch and the warnings may have changed meanwhile. */
    fun onResume() {
        val app = getApplication<Application>()
        locationOn.value = LocationTracker.isOn(app)
        onGpsPermission(false)
        alerts.value = Alerts.planned(app)
    }

    override fun onGpsPermission(granted: Boolean) {
        val app = getApplication<Application>()
        gpsAllowed.value = LocationTracker.hasPermission(app)
        precise.value = LocationTracker.hasPrecise(app)
    }

    override fun update(change: (Query) -> Query) {
        val q = change(query.value)
        query.value = q
        prefs.edit {
            putString("goal", q.goal); putString("via", q.via); putString("start", q.start)
            putString("pace", q.pace.name); putString("levels", q.levels.name)
        }
    }

    /** Warnings 15 minutes before each lift of the route closes. */
    override fun scheduleAlerts() {
        val u = ui.value
        val route = u.plan as? Plan.Route ?: return
        val goal = u.query.goal ?: return
        alerts.value = Alerts.schedule(getApplication<Application>(), route, goal, u.now)
    }

    override fun cancelAlerts() {
        Alerts.cancel(getApplication<Application>())
        alerts.value = null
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

        /** A position older than this no longer counts; after 10 minutes without one the screen says so (a cabin, a tunnel). */
        const val FIX_MAX_AGE = 3 * 60_000L
    }
}

/** A position less exact than this is too rough to tell a station or a piste: the approximate location gives 1–3 km. */
const val ROUGH_METERS = 300f

/** Walking in the snow, about 70 metres a minute. */
private fun walk(meters: Double): Int = (meters / 70.0).roundToInt()

/**
 * The whole screen state from what is known: the report, the position, the choices and the time.
 * Pure, so tests can feed it any position and hour.
 */
fun buildUi(
    snap: Snapshot?, now: Int, q: Query, osm: OsmData,
    loading: Boolean = false, error: String? = null,
    gps: Boolean = false, precise: Boolean = true, locationOn: Boolean = true,
    here: LatLon? = null, accuracy: Float? = null, motion: Motion? = null, stale: Boolean = false,
    alerts: AlertPlan? = null,
): Ui {
    val departAt = q.departAt?.takeIf { it > now }
    val leave = departAt ?: now
    val rough = accuracy != null && accuracy > ROUGH_METERS
    val where = if (here != null && !rough) Geo.locate(here, osm.pistes, osm.lifts.values, motion) else null
    // The start: chosen, or from GPS (near a place: walk there; on a piste or a lift: go on from where it ends).
    var startKey: String? = null
    var startAt = leave
    var note: String? = null
    if (q.start != null) {
        startKey = q.start
        note = Network.name(q.start)
    } else when (where) {
        is Where.AtPlace -> {
            startKey = where.place.key
            startAt = leave + walk(where.meters.toDouble())
            note = if (where.meters <= 150) "Bei ${where.place.name}" else "${Geo.meters(where.meters.toDouble())} von ${where.place.name}"
        }
        is Where.OnPiste -> {
            val left = (where.minutesLeft * q.pace.factor).roundToInt().coerceAtLeast(1)
            startKey = where.edge.b
            startAt = leave + left
            note = "Auf Piste ${where.ref} Richtung ${Network.name(where.edge.b)}, noch ca. $left Min"
        }
        is Where.OnLift -> {
            startKey = where.edge.b
            startAt = leave + where.minutesLeft
            note = "Im Lift ${where.code} Richtung ${Network.name(where.edge.b)}, noch ca. ${where.minutesLeft} Min"
        }
        is Where.Far -> note = "Du bist ${String.format(java.util.Locale.GERMANY, "%.0f", where.km)} km vom Skigebiet entfernt – wähle den Start selbst"
        null -> note = when {
            !gps -> null
            !locationOn -> "Standort ist am Handy ausgeschaltet"
            here != null && rough -> "Standort nur ungefähr (± ${Geo.meters(accuracy!!.toDouble())})" +
                if (!precise) " – genaue Ortung erlauben oder Start wählen" else " – warte auf GPS oder wähle den Start"
            stale -> "Kein aktuelles GPS-Signal – kurz warten oder Start wählen"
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
        if (here == null || q.start != null || where !is Where.AtPlace || p !is Plan.Route || p.steps.isEmpty()) return null
        val first = p.steps.first()
        val target = (if (first.edge.kind == Kind.LIFT) first.lift?.id?.let { osm.lifts[it]?.from } else null)
            ?: Network.BY_KEY.getValue(first.edge.a).points.minBy { Geo.distance(here, it) }
        val m = Geo.distance(here, target)
        val what = if (first.edge.kind == Kind.LIFT) "Zur Talstation ${first.lift?.id ?: ""}".trim() else "Zum Start in ${Network.name(first.edge.a)}"
        return Approach(what, m, if (m > 30) Geo.compass(Geo.bearing(here, target)) else null)
    }
    var plan = planFrom(startAt)
    var approach = approachTo(plan)
    // Near a place, the walk counts to where the route really begins (a village can be long).
    if (where is Where.AtPlace && approach?.meters != null) {
        val walked = leave + walk(approach.meters)
        if (walked != startAt) {
            startAt = walked
            plan = planFrom(startAt)
            approach = approachTo(plan)
        }
    }
    return Ui(
        snapshot = snap, loading = loading, error = error, now = now, gpsAllowed = gps, roughOnly = gps && !precise,
        locationOn = locationOn, location = here, accuracy = accuracy, where = where, query = q, departAt = departAt,
        startFromGps = q.start == null && where != null && where !is Where.Far,
        startKey = startKey, startAt = startAt, startNote = note, plan = plan, approach = approach,
        alerts = alerts?.takeIf { a -> a.times.any { it > now } },
    )
}
