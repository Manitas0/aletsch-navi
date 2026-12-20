package de.aletschnavi.app.parity

import de.aletschnavi.app.data.Day
import de.aletschnavi.app.data.FoodData
import de.aletschnavi.app.data.SkiData
import de.aletschnavi.app.data.Snapshot
import de.aletschnavi.app.data.StatusParser
import de.aletschnavi.app.data.standOf
import de.aletschnavi.app.map.BaseMap
import de.aletschnavi.app.map.Danger
import de.aletschnavi.app.map.Freeride
import de.aletschnavi.app.map.FreerideResult
import de.aletschnavi.app.map.Live
import de.aletschnavi.app.map.Proj
import de.aletschnavi.app.map.Terrain
import de.aletschnavi.app.map.Zone
import de.aletschnavi.app.nav.Geo
import de.aletschnavi.app.nav.LatLon
import de.aletschnavi.app.nav.Means
import de.aletschnavi.app.nav.Network
import de.aletschnavi.app.nav.Plan
import de.aletschnavi.app.nav.Where
import de.aletschnavi.app.platform.decimal
import de.aletschnavi.app.platform.zurich
import de.aletschnavi.app.platform.zurichMillis
import de.aletschnavi.app.ui.Query
import de.aletschnavi.app.ui.buildUi
import de.aletschnavi.app.ui.openAt
import de.aletschnavi.app.work.Warnings
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * What the iOS build must compute just as Android does, from the same files: one line a fact, "key<TAB>value". Keys that
 * begin with "~" hold numbers from floating-point maths (sines, roots), equal within 0.1 %; all other lines are equal.
 * Android writes parity.tsv from this; the iOS tests compare against it. Shared by both test builds.
 */
object Parity {
    class Files(val html: String, val ski: String, val food: String, val map: String, val zones: String, val terrain: ByteArray)

    fun lines(f: Files): List<String> {
        val out = ArrayList<String>()
        fun add(key: String, value: Any?) { out += "$key\t$value" }

        // Numbers, days and Swiss time.
        for (v in listOf(0.0, 0.04, 0.96, 1.25, 2.5, 12.345, 1234.0)) add("decimal $v", "${decimal(v, 0)}|${decimal(v, 1)}")
        for (m in listOf(0.0, 12.0, 949.0, 950.0, 1234.0, 25_000.0)) add("meters $m", Geo.meters(m))
        for (d in listOf(Day(2026, 12, 18), Day(2026, 12, 21), Day(2027, 1, 1), Day(2024, 2, 29), Day(2027, 3, 28), Day(2000, 1, 1))) add("dow $d", d.dow)
        for ((d, m) in listOf(Day(2026, 12, 20) to 600, Day(2027, 3, 28) to 180, Day(2027, 10, 31) to 150, Day(2027, 7, 1) to 0)) {
            val ms = zurichMillis(d, m)
            add("zurich $d $m", "$ms ${zurich(ms)}")
        }
        add("stand old", standOf(zurichMillis(Day(2026, 12, 17), 965), zurichMillis(Day(2026, 12, 18), 600)))
        add("stand today", standOf(zurichMillis(Day(2026, 12, 18), 598), zurichMillis(Day(2026, 12, 18), 600)))

        // The status page.
        val status = StatusParser.read(f.html)
        add("status", "${status.run}|${status.km}|${status.lifts.size}|${status.slopes.size}|${status.walks.size}")
        status.lifts.forEachIndexed { i, it -> add("lift $i ${it.id}", "${it.name}|${it.open}|${it.hours}|${it.span}|${it.timetable}") }
        status.slopes.forEachIndexed { i, it -> add("slope $i ${it.id}", it) }
        status.walks.forEachIndexed { i, it -> add("walk $i", it) }

        // The lines of the ski area, the ground of the map, the protected areas, the places to eat.
        val ski = SkiData.parse(f.ski)
        add("ski", "${ski.pistes.size} ${ski.lifts.size} ${ski.others.size} ${ski.lifts.keys.joinToString(",")}")
        ski.pistes.take(40).forEachIndexed { i, it -> add("piste $i ${it.refs}", "${it.difficulty}|${it.points.size}|${it.points.first()}") }
        val base = BaseMap.parse(f.map)
        add("base", "${base.areas.keys} ${base.lines.keys} ${base.labels.size}")
        base.areas.forEach { (k, v) -> add("area $k", "${v.size} ${v.sumOf { it.size }}") }
        base.lines.forEach { (k, v) -> add("line $k", "${v.size} ${v.sumOf { it.size }}") }
        val zones = Zone.parse(f.zones)
        add("zones", zones.joinToString(",") { "${it.label}:${it.binding}:${it.rings.sumOf { r -> r.size }}" })
        val foods = FoodData.parse(f.food, Network::name)
        foods.forEachIndexed { i, food -> add("food $i ${food.key}", "${food.label}|${food.place}|${food.meters}|${openAt(food, Day(2026, 12, 18), 630)}|${openAt(food, Day(2026, 12, 21), 1200)}") }

        // Where the phone is.
        for (p in Network.PLACES) {
            val at = p.points.first()
            for ((dy, dx) in listOf(0.0 to 0.0, 0.0012 to 0.0, -0.002 to 0.0015)) {
                val w = Geo.locate(LatLon(at.lat + dy, at.lon + dx), ski)
                add("locate ${p.key} $dy $dx", when (w) {
                    is Where.AtPlace -> "at ${w.place.key} ${w.meters}"
                    is Where.OnPiste -> "piste ${w.ref} ${w.edge.a}>${w.edge.b} ${w.minutesLeft} ${w.meters}"
                    is Where.OnLift -> "lift ${w.code} ${w.edge.a}>${w.edge.b} ${w.minutesLeft} ${w.meters}"
                    is Where.Far -> "far ${w.place.key} ${(w.km * 10).roundToLong()}"
                    else -> w.toString()
                })
            }
        }

        // Routes as the screen shows them, with the places to eat, on a Friday.
        val snap = Snapshot(status, 0L)
        val keys = listOf("BH", "BA", "RA", "FA", "MF", "EH", "MO", "FI", "BT", "LA")
        for (a in keys) for (b in keys) if (a != b) for (now in listOf(540, 690, 930)) {
            val q = Query(goal = b, start = a, means = Means.entries.toSet())
            val u = buildUi(snap, now, q, ski, foods = foods, day = Day(2026, 12, 18))
            add("route $a>$b $now", when (val p = u.plan) {
                is Plan.Route -> "${p.end} " + p.steps.joinToString(" ") { s -> "${s.edge.a}>${s.edge.b}@${s.dep}-${s.arr}" } +
                    " warn=" + Warnings.entries(p, now, "Ziel").joinToString(",") { "${it.at}:${it.title}" }
                is Plan.Shut -> "shut ${p.why}"
                null -> "none"
            })
        }

        // The terrain and freeride lines over it.
        val t = Terrain.parse(f.terrain)
        add("terrain", "${t.w}x${t.h} ${t.cell} ${t.x0} ${t.y0}")
        add("~terrain slope", t.slope.sumOf { it.toLong() })
        add("~terrain near", t.near.sumOf { it.toLong() })
        add("~terrain light", (0 until t.w * t.h step 101).sumOf { (t.light(it) * 1000).roundToLong() })
        for (k in listOf("BH", "BA", "FA", "EH")) add("~height $k", t.heightAt(Network.BY_KEY.getValue(k).points.first()))
        val tracks = Live.pistes(ski, status).map { Freeride.Track(it.ref, it.xy, it.open) }
        fun pts(key: String) = Network.BY_KEY.getValue(key).points.map { Proj.x(it) to Proj.y(it) }
        for ((from, to, d) in listOf(Triple("BH", "BA", Danger.MODERATE), Triple("MF", "RA", Danger.LOW), Triple("EH", "FA", Danger.MODERATE), Triple("BH", "BA", Danger.HIGH))) {
            val s = pts(from).first()
            val r = Freeride.plan(t, s.first, s.second, pts(to), d, tracks) { x, y -> Zone.at(zones, x, y)?.label }
            when (r) {
                is FreerideResult.Lines -> {
                    add("freeride $from>$to $d", "${r.all.size} ${r.note}")
                    r.all.forEachIndexed { i, l ->
                        add("freeride $from>$to $d $i", "${l.label}|${l.maxSlope}|${l.pistes}|${l.closedPistes}")
                        add("~freeride $from>$to $d $i length", l.length.roundToInt())
                        add("~freeride $from>$to $d $i drop", l.drop.roundToInt())
                        add("~freeride $from>$to $d $i minutes", l.minutes)
                    }
                }
                is FreerideResult.None -> add("freeride $from>$to $d", "none ${r.why} ${r.cruxSlope}")
            }
        }
        return out
    }

    /** The lines of [actual] that differ from [expected], or are missing; empty when all agree. */
    fun compare(expected: List<String>, actual: List<String>): List<String> {
        val bad = ArrayList<String>()
        val keys = actual.map { it.substringBefore('\t') }
        keys.groupingBy { it }.eachCount().filter { it.value > 1 }.forEach { (k, n) -> bad += "$k: $n lines with this key" }
        val a = actual.associate { it.substringBefore('\t') to it.substringAfter('\t') }
        for (line in expected) {
            val key = line.substringBefore('\t')
            val want = line.substringAfter('\t')
            val got = a[key]
            val ok = when {
                got == null -> false
                key.startsWith("~") -> {
                    val x = want.toDoubleOrNull(); val y = got.toDoubleOrNull()
                    if (x == null || y == null) want == got else kotlin.math.abs(x - y) <= maxOf(1.0, kotlin.math.abs(x) * 0.001)
                }
                else -> want == got
            }
            if (!ok) bad += "$key: expected <$want> but was <$got>"
        }
        if (actual.size != expected.size) bad += "lines: expected ${expected.size} but was ${actual.size}"
        return bad
    }
}
