package de.aletschnavi.app.platform

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import de.aletschnavi.app.data.Day
import de.aletschnavi.app.data.ZTime
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/*
 * What the shared code asks of the phone, on Android. The iOS build has a file with the same functions; each build
 * compiles only its own (files ending in Android.kt stay out of the iOS build).
 */

private val ZURICH: ZoneId = ZoneId.of("Europe/Zurich")

/** Milliseconds since 1970. */
fun nowMillis(): Long = System.currentTimeMillis()

/** The moment [ms] in Swiss time. */
fun zurich(ms: Long): ZTime = Instant.ofEpochMilli(ms).atZone(ZURICH).let { ZTime(Day(it.year, it.monthValue, it.dayOfMonth), it.hour, it.minute) }

/** Minute [minute] of [day] in Switzerland, as a moment. */
fun zurichMillis(day: Day, minute: Int): Long =
    LocalDate.of(day.year, day.month, day.day).atStartOfDay(ZURICH).plusMinutes(minute.toLong()).toInstant().toEpochMilli()

/** [v] with [digits] decimals and a decimal comma, as 12,5. */
fun decimal(v: Double, digits: Int): String = String.format(java.util.Locale.GERMANY, "%.${digits}f", v)

/** A picture of [w] × [h] pixels in ARGB, row by row. */
fun imageOf(pixels: IntArray, w: Int, h: Int): ImageBitmap = Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888).asImageBitmap()

/** A file shipped with the app, from assets/; [context] is an Android Context. */
fun readAsset(context: Any?, name: String): ByteArray = (context as Context).assets.open(name).use { it.readBytes() }
