package de.aletschnavi.app.map

import de.aletschnavi.app.nav.degrees
import de.aletschnavi.app.platform.readAsset
import kotlin.math.atan
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * The ground of the Aletsch Arena in cells of 10 m in the map's metres ([Proj]): elevation, slope, and where not to
 * ride. Elevation from swissALTI3D (© swisstopo), protected areas from BAFU and Pro Natura, forest, water and houses
 * from OpenStreetMap; built by tools/terrain.py into assets/aletsch_terrain.bin.
 */
class Terrain(
    val w: Int, val h: Int, val cell: Float, val x0: Float, val y0: Float,
    /** Elevation in decimetres above [base] metres. */
    private val elev: ShortArray, private val base: Int,
    private val flags: ByteArray,
) {
    /** Slope in whole degrees by Horn's method on the 10 m cells, as maps of slopes over 30° are made. */
    val slope: ByteArray = ByteArray(w * h)

    /** The steepest slope within 20 m of each cell: a line keeps that far from steeper ground, above and below. */
    val near: ByteArray

    init {
        for (r in 0 until h) for (c in 0 until w) {
            fun e(rr: Int, cc: Int) = elev[rr.coerceIn(0, h - 1) * w + cc.coerceIn(0, w - 1)].toFloat()
            val dzdx = ((e(r - 1, c + 1) + 2 * e(r, c + 1) + e(r + 1, c + 1)) - (e(r - 1, c - 1) + 2 * e(r, c - 1) + e(r + 1, c - 1))) / (8 * cell * 10)
            val dzdy = ((e(r + 1, c - 1) + 2 * e(r + 1, c) + e(r + 1, c + 1)) - (e(r - 1, c - 1) + 2 * e(r - 1, c) + e(r - 1, c + 1))) / (8 * cell * 10)
            slope[r * w + c] = degrees(atan(hypot(dzdx, dzdy)).toDouble()).roundToInt().coerceIn(0, 90).toByte()
        }
        near = maxFilter(slope, 2)
    }

    private fun maxFilter(a: ByteArray, k: Int): ByteArray {
        val rows = ByteArray(a.size)
        for (r in 0 until h) for (c in 0 until w) {
            var m = 0
            for (cc in maxOf(0, c - k)..minOf(w - 1, c + k)) m = maxOf(m, a[r * w + cc].toInt())
            rows[r * w + c] = m.toByte()
        }
        val out = ByteArray(a.size)
        for (r in 0 until h) for (c in 0 until w) {
            var m = 0
            for (rr in maxOf(0, r - k)..minOf(h - 1, r + k)) m = maxOf(m, rows[rr * w + c].toInt())
            out[r * w + c] = m.toByte()
        }
        return out
    }

    fun index(x: Float, y: Float): Int {
        val c = floor((x - x0) / cell).toInt()
        val r = floor((y - y0) / cell).toInt()
        return if (c in 0 until w && r in 0 until h) r * w + c else -1
    }

    fun x(i: Int) = x0 + (i % w + 0.5f) * cell
    fun y(i: Int) = y0 + (i / w + 0.5f) * cell

    /** Elevation in metres. */
    fun z(i: Int) = base + elev[i] / 10f

    /** The height of the ground at [p] in whole metres, as a signpost gives it; null outside the grid. */
    fun heightAt(p: de.aletschnavi.app.nav.LatLon): Int? = index(Proj.x(p), Proj.y(p)).takeIf { it >= 0 }?.let { z(it).roundToInt() }
    fun slopeAt(i: Int) = slope[i].toInt()
    fun nearAt(i: Int) = near[i].toInt()
    fun has(i: Int, flag: Int) = flags[i].toInt() and flag != 0

    /** Light on the ground from the north-west, 0 (shadow) to 1 (full light), for the relief of the map. */
    fun light(i: Int): Float {
        val r = i / w
        val c = i % w
        fun e(rr: Int, cc: Int) = elev[rr.coerceIn(0, h - 1) * w + cc.coerceIn(0, w - 1)].toFloat() / 10f
        val dzdx = ((e(r - 1, c + 1) + 2 * e(r, c + 1) + e(r + 1, c + 1)) - (e(r - 1, c - 1) + 2 * e(r, c - 1) + e(r + 1, c - 1))) / (8 * cell)
        val dzdy = ((e(r + 1, c - 1) + 2 * e(r + 1, c) + e(r + 1, c + 1)) - (e(r - 1, c - 1) + 2 * e(r - 1, c) + e(r - 1, c + 1))) / (8 * cell)
        // The sun 45° high in the north-west; y grows to the south.
        val nx = -dzdx
        val ny = -dzdy
        val len = kotlin.math.sqrt(nx * nx + ny * ny + 1f)
        val l = (nx * -0.5f + ny * -0.5f + 0.7071f) / len
        return l.coerceIn(0f, 1f)
    }

    companion object {
        const val FOREST = 1
        const val WATER = 2
        const val BUILDING = 4
        const val PROTECTED = 8
        const val VILLAGE = 16
        const val NODATA = 32

        /** From the app's files; [context] is the Android Context (nothing on iOS). */
        fun load(context: Any? = null): Terrain? = runCatching { parse(readAsset(context, "aletsch_terrain.bin")) }.getOrNull()

        fun parse(bytes: ByteArray): Terrain {
            val b = LittleEndian(bytes)
            require(bytes.copyOfRange(0, 4).decodeToString() == "ATRN") { "not a terrain" }
            b.p = 4
            require(b.short.toInt() == 1) { "unknown version" }
            val w = b.short.toInt() and 0xFFFF
            val h = b.short.toInt() and 0xFFFF
            val cell = b.float
            val x0 = b.float
            val y0 = b.float
            val base = b.short.toInt() and 0xFFFF
            // Steps along each row, from 0 at its start.
            val elev = ShortArray(w * h)
            for (r in 0 until h) {
                var acc = 0
                for (c in 0 until w) { acc += b.short; elev[r * w + c] = acc.toShort() }
            }
            val flags = bytes.copyOfRange(b.p, b.p + w * h)
            return Terrain(w, h, cell, x0, y0, elev, base, flags)
        }

        /** Reads the file's numbers, low byte first. */
        private class LittleEndian(private val b: ByteArray) {
            var p = 0
            private fun byte(): Int = b[p++].toInt() and 0xFF
            val short: Short get() = (byte() or (byte() shl 8)).toShort()
            val float: Float get() = Float.fromBits(byte() or (byte() shl 8) or (byte() shl 16) or (byte() shl 24))
        }
    }
}
