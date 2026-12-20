package de.aletschnavi.app.ui

import de.aletschnavi.app.data.Food
import de.aletschnavi.app.data.SkiData
import de.aletschnavi.app.data.Snapshot
import de.aletschnavi.app.data.StatusParser
import de.aletschnavi.app.data.minutesNow
import de.aletschnavi.app.map.BaseMap
import de.aletschnavi.app.map.Terrain
import de.aletschnavi.app.map.Zone
import de.aletschnavi.app.nav.LatLon
import de.aletschnavi.app.nav.Levels
import de.aletschnavi.app.nav.Means
import de.aletschnavi.app.nav.Motion
import de.aletschnavi.app.nav.Network
import de.aletschnavi.app.nav.Plan
import de.aletschnavi.app.platform.nowMillis
import de.aletschnavi.app.work.AlertPlan
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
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
import kotlin.concurrent.Volatile

/** A position of the phone: where, how exact (metres), when (milliseconds), and its speed and direction when known. */
data class Fix(val lat: Double, val lon: Double, val accuracy: Float, val time: Long, val speed: Double? = null, val bearing: Double? = null)

/** Settings kept on the phone. */
interface Prefs {
    fun getString(key: String): String?
    fun getInt(key: String, default: Int): Int
    /** Writes all at once; a null value removes its key. */
    fun put(strings: Map<String, String?>, ints: Map<String, Int>)
}

/** What the app needs of the phone; Android and iOS each have their own. */
interface Host {
    fun loadSki(): SkiData
    fun loadFoods(): List<Food>
    fun loadBase(): BaseMap
    fun loadTerrain(): Terrain?
    fun loadZones(): List<Zone>

    /** The last report kept on the phone, if any. */
    suspend fun cachedStatus(): Snapshot?
    /** The report from the internet, kept for next time; throws when it fails. */
    suspend fun fetchStatus(): Snapshot
    /** A new report has come: the widget may show it too. */
    suspend fun statusUpdated() {}

    fun gpsAllowed(): Boolean
    fun gpsPrecise(): Boolean
    /** Whether location is switched on for the whole phone. */
    fun locationOn(): Boolean
    /** Positions while collected; the better of the last known first. */
    fun fixes(): Flow<Fix>

    /** Where the choices of the person are kept. */
    val prefs: Prefs

    fun alertsPlanned(): AlertPlan?
    fun scheduleAlerts(route: Plan.Route, goal: String, now: Int, name: String): AlertPlan?
    fun cancelAlerts()
}

/**
 * The state of the app and what it does: loads the report, follows the clock and the position, plans the route.
 * The Android view model and the iOS screen each hold one.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AppModel(private val scope: CoroutineScope, private val host: Host) : UiActions {
    private val ski by lazy { host.loadSki() }
    private val foods by lazy { host.loadFoods() }

    /** The ground of the map and the lines of runs and lifts, read once in the background. */
    val mapAssets: StateFlow<MapAssets?> = flow {
        val base = host.loadBase()
        emit(MapAssets(base, ski))
        // The terrain takes a moment longer: the map shows first, the relief and freeride come after.
        emit(MapAssets.of(base, ski, host.loadTerrain(), host.loadZones()))
    }
        .flowOn(Dispatchers.Default)
        .stateIn(scope, SharingStarted.Lazily, null)
    private val prefs = host.prefs

    private val snapshot = MutableStateFlow<Snapshot?>(null)
    private val loading = MutableStateFlow(false)
    private val error = MutableStateFlow<String?>(null)
    private val gpsAllowed = MutableStateFlow(host.gpsAllowed())
    private val precise = MutableStateFlow(host.gpsPrecise())
    private val locationOn = MutableStateFlow(host.locationOn())
    private val query = MutableStateFlow(loadQuery())
    private val alerts = MutableStateFlow(host.alertsPlanned())
    @Volatile private var lastFix: Fix? = null
    @Volatile private var lastAttempt = 0L

    /** Positions only while the screen is shown: the GPS stops 5 seconds after the app leaves the screen. */
    private val fixes: Flow<Fix?> = gpsAllowed.flatMapLatest { ok ->
        if (!ok) flowOf(null)
        else host.fixes().onEach { lastFix = it }.map<Fix, Fix?> { it }.onStart { emit(lastFix) }
    }

    /**
     * The minute of the day at each full minute, while the screen is shown. Each minute it also looks whether location is
     * switched on, and loads the report anew when it is 15 minutes old (after a failure, at most every 5 minutes).
     */
    private val clock: Flow<Int> = flow {
        while (true) {
            emit(minutesNow())
            locationOn.value = host.locationOn()
            val t = nowMillis()
            if (t - (snapshot.value?.fetchedAt ?: 0L) > 15 * 60_000L && t - lastAttempt > 5 * 60_000L) refresh()
            delay(60_000L - nowMillis() % 60_000L)
        }
    }

    private data class Load(val snap: Snapshot?, val loading: Boolean, val error: String?)
    private data class Gps(val fix: Fix?, val allowed: Boolean, val precise: Boolean, val on: Boolean)

    val ui: StateFlow<Ui> = combine(
        combine(snapshot, loading, error) { s, l, e -> Load(s, l, e) },
        combine(fixes, gpsAllowed, precise, locationOn) { f, g, p, on -> Gps(f, g, p, on) },
        query, clock, alerts,
    ) { load, gps, q, now, al -> build(load, gps, q, now, al) }
        .flowOn(Dispatchers.Default)   // the planner and the search on the map stay off the main thread
        .stateIn(scope, SharingStarted.WhileSubscribed(5_000), Ui(now = minutesNow()))

    init {
        scope.launch {
            val cached = host.cachedStatus()
            if (snapshot.value == null) snapshot.value = cached
            refresh()
        }
    }

    private fun build(load: Load, gps: Gps, q: Query, now: Int, al: AlertPlan?): Ui {
        val age = gps.fix?.let { nowMillis() - it.time }
        val fix = gps.fix?.takeIf { age!! < FIX_MAX_AGE }
        return buildUi(
            snap = load.snap, now = now, q = q, lines = ski, loading = load.loading, error = load.error,
            gps = gps.allowed, precise = gps.precise, locationOn = gps.on,
            here = fix?.let { LatLon(it.lat, it.lon) }, accuracy = fix?.accuracy,
            motion = fix?.let { f -> if (f.speed != null && f.bearing != null) Motion(f.speed, f.bearing) else null },
            stale = age != null && age >= 10 * 60_000L, alerts = al, foods = foods,
        )
    }

    override fun refresh() {
        scope.launch(Dispatchers.Main.immediate) {
            if (loading.value) return@launch
            loading.value = true
            lastAttempt = nowMillis()
            try {
                snapshot.value = host.fetchStatus()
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
            if (error.value == null) runCatching { host.statusUpdated() }
        }
    }

    /** Back on the screen: the permission, the location switch and the warnings may have changed meanwhile. */
    fun onResume() {
        locationOn.value = host.locationOn()
        onGpsPermission(false)
        alerts.value = host.alertsPlanned()
    }

    override fun onGpsPermission(granted: Boolean) {
        gpsAllowed.value = host.gpsAllowed()
        precise.value = host.gpsPrecise()
    }

    override fun update(change: (Query) -> Query) {
        val q = change(query.value)
        query.value = q
        prefs.put(
            strings = mapOf(
                "goal" to q.goal, "via" to q.via, "start" to q.start, "pace" to q.pace.name, "levels" to q.levels.name,
                "means" to q.means.joinToString(",") { it.name },
            ),
            ints = mapOf("viaStay" to q.viaStay),
        )
    }

    /** Warnings 15 minutes before each lift of the route closes. */
    override fun scheduleAlerts() {
        val u = ui.value
        val route = u.plan as? Plan.Route ?: return
        val goal = u.query.goal ?: return
        alerts.value = host.scheduleAlerts(route, goal, u.now, u.goalSpot?.name ?: Network.name(goal))
    }

    override fun cancelAlerts() {
        host.cancelAlerts()
        alerts.value = null
    }

    private fun loadQuery(): Query {
        val spots = Spots(foods)
        return Query(
            goal = prefs.getString("goal")?.takeIf(spots::isKnown),
            via = prefs.getString("via")?.takeIf(spots::isKnown),
            start = prefs.getString("start")?.takeIf(spots::isKnown),
            viaStay = prefs.getInt("viaStay", 0).coerceIn(0, 600),
            pace = runCatching { Pace.valueOf(prefs.getString("pace") ?: "NORMAL") }.getOrDefault(Pace.NORMAL),
            levels = runCatching { Levels.valueOf(prefs.getString("levels") ?: "ALL") }.getOrDefault(Levels.ALL),
            means = prefs.getString("means")?.let { saved -> saved.split(",").mapNotNull { n -> Means.entries.firstOrNull { it.name == n } }.toSet() }
                ?: DEFAULT_MEANS,
        )
    }

    companion object {
        /** A position older than this no longer counts; after 10 minutes without one the screen says so (a cabin, a tunnel). */
        const val FIX_MAX_AGE = 3 * 60_000L
    }
}
