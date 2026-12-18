package de.aletschnavi.app.data

import androidx.core.content.edit
import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** The status report and when it was fetched (milliseconds). */
data class Snapshot(val status: Status, val fetchedAt: Long)

/**
 * Loads the status report from aletscharena.ch and keeps the last good page on the phone,
 * so the app, the widget and the warnings have it offline too. A load is about 40 KB (the server compresses it).
 */
class StatusRepository(context: Context) {
    private val app = context.applicationContext
    private val file get() = File(app.filesDir, "status.html")
    private val prefs get() = app.getSharedPreferences("status", Context.MODE_PRIVATE)

    suspend fun fetch(): Snapshot = withContext(Dispatchers.IO) {
        val html = try { download(StatusParser.URL) } catch (e: IOException) { download(StatusParser.URL_FALLBACK) }
        val status = StatusParser.read(html)   // throws if the page has changed beyond reading: the last good page stays
        val now = System.currentTimeMillis()
        // Written aside and then put in place, so that the app, the widget and the background job never read half a page.
        val part = File.createTempFile("status", ".part", app.filesDir)
        part.writeText(html)
        if (!part.renameTo(file)) { file.writeText(html); part.delete() }
        prefs.edit { putLong("fetchedAt", now) }
        Snapshot(status, now)
    }

    suspend fun cached(): Snapshot? = withContext(Dispatchers.IO) {
        if (!file.exists()) return@withContext null
        runCatching { Snapshot(StatusParser.read(file.readText()), prefs.getLong("fetchedAt", file.lastModified())) }.getOrNull()
    }

    private fun download(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15_000
            c.readTimeout = 25_000
            c.instanceFollowRedirects = true
            c.setRequestProperty("User-Agent", "AletschNavi/1.0 (Android)")
            val code = c.responseCode
            if (code !in 200..299) throw IOException("HTTP $code")
            return c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            c.disconnect()
        }
    }
}
