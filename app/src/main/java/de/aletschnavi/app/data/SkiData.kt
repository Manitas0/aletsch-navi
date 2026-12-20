package de.aletschnavi.app.data

import de.aletschnavi.app.platform.readAsset
import de.aletschnavi.app.nav.Edge
import de.aletschnavi.app.nav.LatLon
import de.aletschnavi.app.nav.LiftLine
import de.aletschnavi.app.nav.PisteLine
import de.aletschnavi.app.nav.WalkLine
import de.aletschnavi.app.nav.WayLine
import org.json.JSONArray
import org.json.JSONObject

/**
 * The lines of the ski area, shipped as assets/aletsch_ski.json (built by tools/aletsch_ski.py):
 * the pistes of OpenStreetMap with their numbers on the piste map (none on a link between pistes), the lifts of the status
 * page (OpenStreetMap, stations of BAV), other lifts in sight (swissTLM3D), the official winter walks (ASTRA/SchweizMobil),
 * and the exact line of every way of the network: runs along their pistes, one line for each choice of open pistes,
 * walks along the winter walks, the train along the railway.
 * © OpenStreetMap contributors (ODbL), swisstopo, ASTRA, BAV.
 */
class SkiData(
    val pistes: List<PisteLine>,
    val lifts: Map<String, LiftLine>,
    val others: List<LiftLine>,
    val walks: List<WalkLine>,
    val ways: Map<String, List<WayLine>>,
) {
    /** For each piste, the pistes that touch one of its ends or that it touches with one of its ends (within 3 m). */
    val joins: List<IntArray> by lazy {
        fun close(a: LatLon, b: LatLon): Boolean {
            val dy = (a.lat - b.lat) * 111_000.0
            val dx = (a.lon - b.lon) * 76_800.0
            return dx * dx + dy * dy < 9.0
        }
        pistes.mapIndexed { i, p ->
            val ends = listOf(p.points.first(), p.points.last())
            pistes.indices.filter { j ->
                j != i && (pistes[j].points.let { q -> listOf(q.first(), q.last()) }.any { e -> p.points.any { close(it, e) } } ||
                    ends.any { e -> pistes[j].points.any { close(it, e) } })
            }.toIntArray()
        }
    }

    /**
     * The line of [e]: for a run the one along its pistes that are [open] (one list for each group of the edge), else its
     * first; for a lift the line of lift [code] between its stations; null where none is known.
     */
    fun line(e: Edge, open: List<List<String>> = emptyList(), code: String? = null): List<LatLon>? {
        lifts[code]?.let { l -> l.between(e.a, e.b)?.let { return it } }
        val all = ways[e.key] ?: return null
        val fits = all.firstOrNull { v -> v.refs.isNotEmpty() && v.refs.size == open.size && v.refs.indices.all { v.refs[it] in open[it] } }
        return (fits ?: all.first()).points
    }

    companion object {
        val EMPTY = SkiData(emptyList(), emptyMap(), emptyList(), emptyList(), emptyMap())

        /** From the app's files; [context] is the Android Context (nothing on iOS). */
        fun load(context: Any? = null): SkiData = runCatching {
            parse(readAsset(context, "aletsch_ski.json").decodeToString())
        }.getOrDefault(EMPTY)

        fun parse(text: String): SkiData {
            val root = JSONObject(text)
            fun points(a: JSONArray) = (0 until a.length()).map { a.getJSONArray(it).let { p -> LatLon(p.getDouble(0), p.getDouble(1)) } }
            fun strings(a: JSONArray) = (0 until a.length()).map { a.getString(it) }
            val p = root.getJSONArray("pistes")
            val pistes = (0 until p.length()).map { i ->
                val o = p.getJSONObject(i)
                PisteLine(strings(o.getJSONArray("refs")), points(o.getJSONArray("pts")), o.optString("diff"))
            }
            val l = root.getJSONObject("lifts")
            val lifts = l.keys().asSequence().associateWith { code ->
                val o = l.getJSONObject(code)
                LiftLine(code, o.optString("name"), points(o.getJSONArray("pts")))
            }
            val o2 = root.optJSONArray("others") ?: JSONArray()
            val others = (0 until o2.length()).map { i -> o2.getJSONObject(i).let { LiftLine("", it.optString("name"), points(it.getJSONArray("pts"))) } }
            val w = root.getJSONArray("walks")
            val walks = (0 until w.length()).map { i -> w.getJSONObject(i).let { WalkLine(it.optString("name"), points(it.getJSONArray("pts"))) } }
            val paths = root.getJSONArray("paths").let { a -> (0 until a.length()).map { points(a.getJSONArray(it)) } }
            val e = root.getJSONArray("edges")
            val ways = (0 until e.length()).associate { i ->
                val o = e.getJSONObject(i)
                val v = o.getJSONArray("v")
                o.getString("e") to (0 until v.length()).map { j -> v.getJSONArray(j).let { WayLine(strings(it.getJSONArray(0)), paths[it.getInt(1)]) } }
            }
            return SkiData(pistes, lifts, others, walks, ways)
        }
    }
}
