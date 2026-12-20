package de.aletschnavi.app.map

import de.aletschnavi.app.nav.LatLon
import de.aletschnavi.app.nav.radians
import de.aletschnavi.app.platform.readAsset
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.cos

/**
 * Metres around the middle of the ski area, as the screen counts: x to the east, y to the south. The metres of a degree are
 * those of the WGS84 ellipsoid at [LAT0] (76'906 m of longitude, 111'159 m of latitude), true to 0.1 % over the whole map.
 */
object Proj {
    const val LAT0 = 46.40
    const val LON0 = 8.06
    private val PHI = radians(LAT0)
    val KX = 111_412.84 * cos(PHI) - 93.5 * cos(3 * PHI) + 0.118 * cos(5 * PHI)
    val KY = 111_132.954 - 559.822 * cos(2 * PHI) + 1.175 * cos(4 * PHI)

    fun x(lon: Double) = ((lon - LON0) * KX).toFloat()
    fun y(lat: Double) = ((LAT0 - lat) * KY).toFloat()
    fun x(p: LatLon) = x(p.lon)
    fun y(p: LatLon) = y(p.lat)
    fun latLon(x: Float, y: Float) = LatLon(LAT0 - y / KY, LON0 + x / KX)
}

/** A name on the map: a village or hamlet ([kind] as OpenStreetMap says), or a peak with its height. */
data class MapLabel(val text: String, val kind: String, val ele: Int?, val x: Float, val y: Float)

/**
 * The ground under the runs: forest, rock, water, villages and houses as rings, rivers, roads and the railway as lines,
 * all as x, y pairs in metres. From OpenStreetMap (© OpenStreetMap contributors, ODbL), assets/aletsch_map.json.
 */
class BaseMap(
    val areas: Map<String, List<FloatArray>>,
    val lines: Map<String, List<FloatArray>>,
    val labels: List<MapLabel>,
    /** The part of the world the map covers: west, north, east, south in metres. */
    val box: FloatArray,
) {
    companion object {
        val EMPTY = BaseMap(emptyMap(), emptyMap(), emptyList(), floatArrayOf(-6000f, -4000f, 6000f, 4000f))

        /** From the app's files; [context] is the Android Context (nothing on iOS). */
        fun load(context: Any? = null): BaseMap = runCatching {
            parse(readAsset(context, "aletsch_map.json").decodeToString())
        }.getOrDefault(EMPTY)

        fun parse(json: String): BaseMap {
            val root = JSONObject(json)
            val origin = root.getJSONArray("origin")
            val lat0 = origin.getDouble(0)
            val lon0 = origin.getDouble(1)
            val unit = root.getDouble("unit")
            // Delta-coded integers: the first point, then the steps from one point to the next.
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
            fun layers(o: JSONObject) = o.keys().asSequence().associateWith { k ->
                val list = o.getJSONArray(k)
                (0 until list.length()).map { decode(list.getJSONArray(it)) }
            }
            val l = root.getJSONArray("labels")
            val labels = (0 until l.length()).map { i ->
                val o = l.getJSONObject(i)
                val p = o.getJSONArray("p")
                MapLabel(o.getString("t"), o.getString("k"), if (o.isNull("e") || !o.has("e")) null else o.getInt("e"), Proj.x(p.getDouble(1)), Proj.y(p.getDouble(0)))
            }
            val b = root.getJSONArray("box")   // south, west, north, east in degrees
            val box = floatArrayOf(Proj.x(b.getDouble(1)), Proj.y(b.getDouble(2)), Proj.x(b.getDouble(3)), Proj.y(b.getDouble(0)))
            return BaseMap(layers(root.getJSONObject("areas")), layers(root.getJSONObject("lines")), labels, box)
        }
    }
}
