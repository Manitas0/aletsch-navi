@file:OptIn(ExperimentalForeignApi::class)

package de.aletschnavi.app.platform

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import de.aletschnavi.app.data.Day
import de.aletschnavi.app.data.ZTime
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo
import platform.Foundation.*
import platform.posix.memcpy
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToLong

/*
 * What the shared code asks of the phone, on iOS: the same functions as PlatformAndroid.kt.
 */

private val ZURICH: NSTimeZone = NSTimeZone.timeZoneWithName("Europe/Zurich") ?: NSTimeZone.systemTimeZone
private val calendar: NSCalendar = NSCalendar.calendarWithIdentifier(NSCalendarIdentifierGregorian)!!

/** Milliseconds since 1970. */
fun nowMillis(): Long = (NSDate().timeIntervalSince1970 * 1000.0).toLong()

/** The moment [ms] in Swiss time. */
fun zurich(ms: Long): ZTime {
    val c = calendar.componentsInTimeZone(ZURICH, fromDate = NSDate.dateWithTimeIntervalSince1970(ms / 1000.0))
    return ZTime(Day(c.year.toInt(), c.month.toInt(), c.day.toInt()), c.hour.toInt(), c.minute.toInt())
}

/** Minute [minute] of [day] in Switzerland, as a moment. */
fun zurichMillis(day: Day, minute: Int): Long {
    val c = NSDateComponents()
    c.year = day.year.toLong()
    c.month = day.month.toLong()
    c.day = day.day.toLong()
    c.hour = 0
    c.minute = 0
    c.second = 0
    c.timeZone = ZURICH
    val midnight = calendar.dateFromComponents(c) ?: return 0L
    return (midnight.timeIntervalSince1970 * 1000.0).roundToLong() + minute * 60_000L
}

/** [v] with [digits] decimals and a decimal comma, as 12,5; rounded half up, as on Android. */
fun decimal(v: Double, digits: Int): String {
    var f = 1L
    repeat(digits) { f *= 10 }
    val n = floor(abs(v) * f + 0.5).toLong()
    val whole = (n / f).toString()
    val text = if (digits == 0) whole else whole + "," + (n % f).toString().padStart(digits, '0')
    return if (v < 0 && n != 0L) "-$text" else text
}

/** A picture of [w] × [h] pixels in ARGB, row by row. */
fun imageOf(pixels: IntArray, w: Int, h: Int): ImageBitmap {
    // ARGB in an Int lies in memory low byte first: blue, green, red, alpha.
    val bytes = ByteArray(pixels.size * 4)
    var j = 0
    for (p in pixels) {
        bytes[j] = p.toByte()
        bytes[j + 1] = (p shr 8).toByte()
        bytes[j + 2] = (p shr 16).toByte()
        bytes[j + 3] = (p ushr 24).toByte()
        j += 4
    }
    val bitmap = Bitmap()
    bitmap.allocPixels(ImageInfo(w, h, ColorType.BGRA_8888, ColorAlphaType.UNPREMUL))
    bitmap.installPixels(bytes)
    bitmap.setImmutable()
    return bitmap.asComposeImageBitmap()
}

/** Where the app's files lie when they are not in the app (the tests set it). */
var assetDir: String? = null

/** A file shipped with the app, from its bundle; [context] is not needed on iOS. */
fun readAsset(context: Any?, name: String): ByteArray {
    val dot = name.lastIndexOf('.')
    val path = NSBundle.mainBundle.pathForResource(name.substring(0, dot), ofType = name.substring(dot + 1))
        ?: assetDir?.let { "$it/$name" }
        ?: error("$name fehlt in der App")
    return readFile(path)
}

/** The bytes of the file at [path]. */
fun readFile(path: String): ByteArray = (NSData.dataWithContentsOfFile(path) ?: error("$path lässt sich nicht lesen")).bytesCopy()

/** The bytes of [this], copied. */
fun NSData.bytesCopy(): ByteArray {
    val n = length.toInt()
    val out = ByteArray(n)
    if (n > 0) out.usePinned { memcpy(it.addressOf(0), bytes, length) }
    return out
}
