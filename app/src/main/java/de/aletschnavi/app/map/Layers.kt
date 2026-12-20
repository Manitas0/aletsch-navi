package de.aletschnavi.app.map

import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlin.math.roundToInt

/** The pictures drawn from the terrain, one pixel a cell: the relief, and the slopes over 30°. */
object Layers {
    /**
     * Shadows on the slopes turned away from the north-west, light on those facing it; flat ground stays clear. The
     * shadows are blue-grey, as on the Swiss maps since Imhof: snow in shade is blue, not black.
     */
    fun relief(t: Terrain): ImageBitmap {
        val px = IntArray(t.w * t.h)
        val flat = 0.7071f
        for (i in px.indices) {
            val l = t.light(i)
            px[i] = if (l < flat) {
                val a = ((flat - l) * 1.1f).coerceIn(0f, 0.55f)
                ((a * 255).roundToInt() shl 24) or SHADE
            } else {
                val a = ((l - flat) * 0.8f).coerceIn(0f, 0.25f)
                ((a * 255).roundToInt() shl 24) or 0xFFFFFF
            }
        }
        return Bitmap.createBitmap(px, t.w, t.h, Bitmap.Config.ARGB_8888).asImageBitmap()
    }

    /** The blue-grey of the shadows. */
    private const val SHADE = 0x24344C

    /** The classes of slope that matter for avalanches: 30°, 35°, 40° and 45° and over. */
    val CLASSES = listOf(30 to 0xF2D600, 35 to 0xF28C00, 40 to 0xE0301E, 45 to 0x8E3BA8)

    fun slopes(t: Terrain): ImageBitmap {
        val px = IntArray(t.w * t.h)
        for (i in px.indices) {
            val s = t.slopeAt(i)
            val c = CLASSES.lastOrNull { s >= it.first }?.second ?: continue
            px[i] = (0x78 shl 24) or c
        }
        return Bitmap.createBitmap(px, t.w, t.h, Bitmap.Config.ARGB_8888).asImageBitmap()
    }
}
