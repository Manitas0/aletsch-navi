package de.aletschnavi.app.map

import de.aletschnavi.app.platform.readAsset
import org.json.JSONArray
import org.json.JSONObject

/**
 * A protected area: a Wildruhezone (binding or recommended), a nature reserve of Pro Natura or a federal hunting ban
 * area; its outlines in metres ([Proj]). From geo.admin.ch (© BAFU, © Pro Natura), assets/aletsch_protected.json.
 */
class Zone(val name: String, val kind: String, val binding: Boolean, val rings: List<FloatArray>) {
    val label: String get() = "$kind $name"

    /** Whether ([x], [y]) lies inside, by the even-odd rule over its rings. */
    fun contains(x: Float, y: Float): Boolean {
        var inside = false
        for (r in rings) {
            var j = r.size - 2
            var i = 0
            while (i < r.size) {
                val xi = r[i]; val yi = r[i + 1]; val xj = r[j]; val yj = r[j + 1]
                if ((yi > y) != (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) inside = !inside
                j = i
                i += 2
            }
        }
        return inside
    }

    companion object {
        /** From the app's files; [context] is the Android Context (nothing on iOS). */
        fun load(context: Any? = null): List<Zone> = runCatching {
            parse(readAsset(context, "aletsch_protected.json").decodeToString())
        }.getOrDefault(emptyList())

        fun parse(json: String): List<Zone> {
            val root = JSONObject(json)
            val origin = root.getJSONArray("origin")
            val lat0 = origin.getDouble(0)
            val lon0 = origin.getDouble(1)
            val unit = root.getDouble("unit")
            fun decode(a: JSONArray): FloatArray {
                val out = FloatArray(a.length())
                var y = 0
                var x = 0
                var i = 0
                while (i + 1 < a.length()) {
                    y += a.getInt(i); x += a.getInt(i + 1)
                    out[i] = Proj.x(lon0 + x * unit); out[i + 1] = Proj.y(lat0 + y * unit)
                    i += 2
                }
                return out
            }
            val zones = root.getJSONArray("zones")
            return (0 until zones.length()).map { k ->
                val z = zones.getJSONObject(k)
                val rings = z.getJSONArray("rings")
                Zone(z.getString("name"), z.getString("kind"), z.getBoolean("binding"), (0 until rings.length()).map { decode(rings.getJSONArray(it)) })
            }
        }

        /** The name of the protected area at ([x], [y]), if any. */
        fun at(zones: List<Zone>, x: Float, y: Float): Zone? = zones.firstOrNull { it.contains(x, y) }
    }
}
