@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package de.aletschnavi.app.ios

import de.aletschnavi.app.data.FoodData
import de.aletschnavi.app.data.SkiData
import de.aletschnavi.app.data.Snapshot
import de.aletschnavi.app.data.StatusParser
import de.aletschnavi.app.data.today
import de.aletschnavi.app.map.BaseMap
import de.aletschnavi.app.map.Terrain
import de.aletschnavi.app.map.Zone
import de.aletschnavi.app.nav.Network
import de.aletschnavi.app.nav.Plan
import de.aletschnavi.app.platform.bytesCopy
import de.aletschnavi.app.platform.nowMillis
import de.aletschnavi.app.platform.zurichMillis
import de.aletschnavi.app.ui.Fix
import de.aletschnavi.app.ui.Host
import de.aletschnavi.app.ui.Prefs
import de.aletschnavi.app.work.AlertPlan
import de.aletschnavi.app.work.Warnings
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import platform.CoreLocation.*
import platform.Foundation.*
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationOpenSettingsURLString
import platform.UserNotifications.*
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** What the app needs of an iPhone: its files, the internet, the location, its settings and notifications. */
class IosHost : Host {
    private val defaults = NSUserDefaults.standardUserDefaults
    private val location = Location()

    init {
        // Warnings show as banners even while the app is open.
        UNUserNotificationCenter.currentNotificationCenter().delegate = notifications
    }

    override fun loadSki() = SkiData.load()
    override fun loadFoods() = FoodData.load(null, Network::name)
    override fun loadBase() = BaseMap.load()
    override fun loadTerrain() = Terrain.load()
    override fun loadZones() = Zone.load()

    // The status report: from aletscharena.ch, the last good page kept for next time.

    private val cacheFile: String by lazy {
        val dir = (NSSearchPathForDirectoriesInDomains(NSApplicationSupportDirectory, NSUserDomainMask, true).firstOrNull() as? String)
            ?: NSTemporaryDirectory()
        NSFileManager.defaultManager.createDirectoryAtPath(dir, withIntermediateDirectories = true, attributes = null, error = null)
        "$dir/status.html"
    }

    override suspend fun cachedStatus(): Snapshot? = withContext(Dispatchers.Default) {
        val html = NSString.stringWithContentsOfFile(cacheFile, encoding = NSUTF8StringEncoding, error = null) ?: return@withContext null
        runCatching { Snapshot(StatusParser.read(html), defaults.doubleForKey(FETCHED).toLong()) }.getOrNull()
    }

    override suspend fun fetchStatus(): Snapshot {
        val html = try {
            download(StatusParser.URL)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            download(StatusParser.URL_FALLBACK)
        }
        val status = withContext(Dispatchers.Default) { StatusParser.read(html) }   // throws if the page changed beyond reading
        val now = nowMillis()
        NSString.create(string = html).writeToFile(cacheFile, atomically = true, encoding = NSUTF8StringEncoding, error = null)
        defaults.setDouble(now.toDouble(), forKey = FETCHED)
        return Snapshot(status, now)
    }

    private suspend fun download(url: String): String = suspendCancellableCoroutine { cont ->
        val request = NSMutableURLRequest.requestWithURL(NSURL.URLWithString(url)!!)
        request.setTimeoutInterval(25.0)
        request.setValue("AletschNavi/1.0 (iOS)", forHTTPHeaderField = "User-Agent")
        val task = NSURLSession.sharedSession.dataTaskWithRequest(request) { data, response, error ->
            val code = (response as? NSHTTPURLResponse)?.statusCode?.toInt() ?: 0
            when {
                error != null -> cont.resumeWithException(Exception(error.localizedDescription))
                code !in 200..299 -> cont.resumeWithException(Exception("HTTP $code"))
                else -> cont.resume(data?.bytesCopy()?.decodeToString() ?: "")
            }
        }
        cont.invokeOnCancellation { task.cancel() }
        task.resume()
    }

    // The location.

    /** Counts up each time the answer to the location question changes. */
    val authorization: StateFlow<Int> get() = location.changes

    override fun gpsAllowed() = location.allowed()
    override fun gpsPrecise() = location.precise()
    override fun locationOn() = CLLocationManager.locationServicesEnabled()
    override fun fixes(): Flow<Fix> = location.fixes()

    /** Asks for the location; once refused (or only the approximate one), the app's settings open. */
    fun askGps() = location.ask()

    // The choices of the person.

    override val prefs: Prefs = object : Prefs {
        override fun getString(key: String): String? = defaults.stringForKey("query.$key")
        override fun getInt(key: String, default: Int): Int =
            if (defaults.objectForKey("query.$key") != null) defaults.integerForKey("query.$key").toInt() else default
        override fun put(strings: Map<String, String?>, ints: Map<String, Int>) {
            strings.forEach { (k, v) -> if (v == null) defaults.removeObjectForKey("query.$k") else defaults.setObject(v, forKey = "query.$k") }
            ints.forEach { (k, v) -> defaults.setInteger(v.toLong(), forKey = "query.$k") }
        }
    }

    // Warnings 15 minutes before a lift of the route closes: notifications set for their minute.

    override fun alertsPlanned(): AlertPlan? {
        if (defaults.stringForKey("alerts.day") != today().toString()) return null
        val goal = defaults.stringForKey("alerts.goal") ?: return null
        val times = defaults.stringForKey("alerts.times")?.split(",")?.mapNotNull { it.toIntOrNull() }.orEmpty()
        if (times.isEmpty()) return null
        return AlertPlan(goal, times, defaults.stringForKey("alerts.name") ?: Network.name(goal))
    }

    override fun scheduleAlerts(route: Plan.Route, goal: String, now: Int, name: String): AlertPlan? {
        cancelAlerts()
        val entries = Warnings.entries(route, now, name)
        if (entries.isEmpty()) return null
        val center = UNUserNotificationCenter.currentNotificationCenter()
        val day = today()
        for (e in entries) {
            val seconds = (zurichMillis(day, e.at) - nowMillis()) / 1000.0
            if (seconds < 1.0) continue
            val content = UNMutableNotificationContent()
            content.setTitle(e.title)
            content.setBody(e.text)
            content.setSound(UNNotificationSound.defaultSound)
            val trigger = UNTimeIntervalNotificationTrigger.triggerWithTimeInterval(seconds, repeats = false)
            center.addNotificationRequest(UNNotificationRequest.requestWithIdentifier("alert-${e.id}", content, trigger), withCompletionHandler = null)
        }
        defaults.setObject(day.toString(), forKey = "alerts.day")
        defaults.setObject(goal, forKey = "alerts.goal")
        defaults.setObject(name, forKey = "alerts.name")
        defaults.setObject(entries.joinToString(",") { it.at.toString() }, forKey = "alerts.times")
        return AlertPlan(goal, entries.map { it.at }, name)
    }

    override fun cancelAlerts() {
        UNUserNotificationCenter.currentNotificationCenter()
            .removePendingNotificationRequestsWithIdentifiers((0 until Warnings.MAX).map { "alert-${Warnings.FIRST_CODE + it}" })
        listOf("alerts.day", "alerts.goal", "alerts.name", "alerts.times").forEach { defaults.removeObjectForKey(it) }
    }

    /** Asks for notifications, then [then] on the main thread; once refused, the app's settings open. */
    fun askAlerts(then: () -> Unit) {
        val center = UNUserNotificationCenter.currentNotificationCenter()
        center.getNotificationSettingsWithCompletionHandler { settings ->
            if (settings?.authorizationStatus == UNAuthorizationStatusDenied) {
                dispatch_async(dispatch_get_main_queue()) { openSettings() }
            } else {
                center.requestAuthorizationWithOptions(UNAuthorizationOptionAlert or UNAuthorizationOptionSound) { granted, _ ->
                    if (granted) dispatch_async(dispatch_get_main_queue()) { then() }
                }
            }
        }
    }

    private companion object {
        const val FETCHED = "status.fetchedAt"
    }
}

/** The app's page in the iPhone's settings: location and notifications. */
internal fun openSettings() {
    val url = NSURL.URLWithString(UIApplicationOpenSettingsURLString) ?: return
    UIApplication.sharedApplication.openURL(url, options = emptyMap<Any?, Any>(), completionHandler = null)
}

/** The position from Core Location, every few metres while the app is open. Made and used on the main thread. */
private class Location {
    private val manager = CLLocationManager()
    private val listeners = mutableListOf<(Fix) -> Unit>()
    val changes = MutableStateFlow(0)

    private val delegate = LocationDelegate(
        onFix = { loc -> fixOf(loc)?.let { f -> listeners.toList().forEach { it(f) } } },
        onAuthorization = { changes.value = changes.value + 1 },
    )

    init {
        manager.delegate = delegate
        manager.desiredAccuracy = kCLLocationAccuracyBest
        manager.distanceFilter = 2.0
    }

    private fun status() = manager.authorizationStatus

    fun allowed() = status() == kCLAuthorizationStatusAuthorizedWhenInUse || status() == kCLAuthorizationStatusAuthorizedAlways

    fun precise() = allowed() && manager.accuracyAuthorization == CLAccuracyAuthorization.CLAccuracyAuthorizationFullAccuracy

    fun ask() {
        if (status() == kCLAuthorizationStatusNotDetermined) manager.requestWhenInUseAuthorization() else openSettings()
    }

    fun fixes(): Flow<Fix> = callbackFlow {
        val listener: (Fix) -> Unit = { trySend(it) }
        listeners += listener
        manager.location?.let { fixOf(it) }?.takeIf { nowMillis() - it.time < 10 * 60_000L }?.let { trySend(it) }
        if (listeners.size == 1) manager.startUpdatingLocation()
        awaitClose {
            listeners -= listener
            if (listeners.isEmpty()) manager.stopUpdatingLocation()
        }
    }.flowOn(Dispatchers.Main)

    private fun fixOf(loc: CLLocation): Fix? {
        if (loc.horizontalAccuracy < 0) return null
        val (lat, lon) = loc.coordinate.useContents { latitude to longitude }
        return Fix(
            lat, lon, loc.horizontalAccuracy.toFloat(), (loc.timestamp.timeIntervalSince1970 * 1000.0).toLong(),
            speed = loc.speed.takeIf { it >= 0 }, bearing = loc.course.takeIf { it >= 0 },
        )
    }
}

private class LocationDelegate(
    private val onFix: (CLLocation) -> Unit,
    private val onAuthorization: () -> Unit,
) : NSObject(), CLLocationManagerDelegateProtocol {
    override fun locationManager(manager: CLLocationManager, didUpdateLocations: List<*>) {
        (didUpdateLocations.lastOrNull() as? CLLocation)?.let(onFix)
    }

    override fun locationManagerDidChangeAuthorization(manager: CLLocationManager) = onAuthorization()

    override fun locationManager(manager: CLLocationManager, didFailWithError: NSError) {}
}

/** Shows the warnings as banners while the app is open too. */
private class NotificationDelegate : NSObject(), UNUserNotificationCenterDelegateProtocol {
    override fun userNotificationCenter(
        center: UNUserNotificationCenter,
        willPresentNotification: UNNotification,
        withCompletionHandler: (UNNotificationPresentationOptions) -> Unit,
    ) {
        withCompletionHandler(UNNotificationPresentationOptionBanner or UNNotificationPresentationOptionList or UNNotificationPresentationOptionSound)
    }
}

private val notifications = NotificationDelegate()
