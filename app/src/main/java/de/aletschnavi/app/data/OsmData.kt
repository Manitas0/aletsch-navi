package de.aletschnavi.app.data

import android.content.Context
import de.aletschnavi.app.nav.LatLon
import de.aletschnavi.app.nav.LiftLine
import de.aletschnavi.app.nav.PisteLine
import org.json.JSONArray
import org.json.JSONObject

/** Pistes and lifts from OpenStreetMap (© OpenStreetMap contributors, ODbL), shipped with the app as assets/aletsch_osm.json. */
class OsmData(val pistes: List<PisteLine>, val lifts: Map<String, LiftLine>) {
    companion object {
        val EMPTY = OsmData(emptyList(), emptyMap())

        fun load(context: Context): OsmData = runCatching {
            val root = JSONObject(context.assets.open("aletsch_osm.json").bufferedReader().use { it.readText() })
            fun point(a: JSONArray) = LatLon(a.getDouble(0), a.getDouble(1))
            val p = root.getJSONArray("pistes")
            val pistes = (0 until p.length()).map { i ->
                val o = p.getJSONObject(i)
                val refs = o.getJSONArray("refs").let { r -> (0 until r.length()).map { r.getString(it) } }
                val pts = o.getJSONArray("pts").let { a -> (0 until a.length()).map { point(a.getJSONArray(it)) } }
                PisteLine(refs, pts)
            }
            val l = root.getJSONObject("lifts")
            val lifts = l.keys().asSequence().associateWith { code ->
                val o = l.getJSONObject(code)
                LiftLine(code, o.optString("name"), point(o.getJSONArray("from")), point(o.getJSONArray("to")))
            }
            OsmData(pistes, lifts)
        }.getOrDefault(EMPTY)
    }
}
