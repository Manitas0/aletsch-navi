package de.aletschnavi.app.nav

import kotlin.math.roundToLong
import de.aletschnavi.app.data.Lift
import de.aletschnavi.app.data.Slope
import de.aletschnavi.app.data.Walk

/** Which slopes a route may use. */
enum class Levels(val label: String, val allowed: Set<String?>?) {
    ALL("Alle Pisten", null),
    NO_BLACK("Ohne Schwarz", setOf("blau", "rot", null)),
    BLUE("Nur Blau", setOf("blau")),
}

/** What a route may use besides the lifts, which it always may: the runs, the train in the valley, the winter walks. */
enum class Means(val label: String, val short: String) {
    SKI("Pisten", "Pisten"),
    TRAIN("Zug im Tal", "Zug"),
    WALK("Winterwanderwege", "zu Fuss"),
}

/**
 * How the route is planned: [pace] stretches runs and walks (1.5 gemütlich, 0.75 zügig), [levels] limits the slopes,
 * [means] what it may use besides the lifts.
 */
/** [day]: the weekday (1 Monday … 7 Sunday), for the timetables of the train and of the cable cars from the valley. */
data class Options(val pace: Double = 1.0, val levels: Levels = Levels.ALL, val means: Set<Means> = Means.entries.toSet(), val day: Int = 1) {
    /** The trains run by the Sunday timetable. */
    val sunday: Boolean get() = day == 7
}

/** What the planner knows: the state of lifts, slopes and walks. */
data class Ski(val lifts: List<Lift>, val slopes: List<Slope>, val walks: List<Walk>) {
    /** All open, for the question what stands in the way. */
    fun allOpen() = Ski(lifts.map { it.copy(open = true) }, slopes.map { it.copy(open = true) }, walks.map { it.copy(open = true) })
}

/** You can take [edge] at minute [dep] (after waiting, if it opens later); it closes at [close]; a train takes [ride] minutes by its timetable. */
data class Go(val dep: Int, val close: Int?, val lift: Lift? = null, val slopes: List<List<Slope>> = emptyList(), val ride: Int? = null)

/** A step of a route: there at [ready], leaving at [dep], arriving at [arr]. */
data class Step(val edge: Edge, val ready: Int, val dep: Int, val arr: Int, val close: Int?, val lift: Lift?, val slopes: List<List<Slope>>) {
    val wait: Int get() = dep - ready
}

/** A pause of [minutes] at the stop reached at minute [at], before step [before] of the route. */
data class Pause(val before: Int, val at: Int, val minutes: Int)

sealed interface Plan {
    data class Route(val steps: List<Step>, val end: Int, val pauses: List<Pause> = emptyList()) : Plan {
        /** The least time between leaving on a step and its closing (999 without closing). */
        val spare: Int get() = steps.minOfOrNull { s -> s.close?.let { it - s.dep } ?: 999 } ?: 999
    }
    data class Shut(val why: String) : Plan
}

class Planner(private val ski: Ski, private val opts: Options = Options()) {

    private fun allowed(p: Slope) = opts.levels.allowed?.contains(p.level) ?: true

    /** Whether the route may use ways of kind [k] at all. */
    private fun uses(k: Kind) = when (k) {
        Kind.LIFT -> true
        Kind.RUN -> Means.SKI in opts.means
        Kind.TRAIN -> Means.TRAIN in opts.means
        Kind.WALK -> Means.WALK in opts.means
    }

    /** Can you take [e] if you are at its start at minute [t], and when does it leave? Each waits for its hours to begin, if that is later today. */
    fun take(e: Edge, t: Int): Go? {
        if (!uses(e.kind)) return null
        fun win(open: Int, close: Int) = if (t < close) Go(maxOf(t, open), close) else null
        return when (e.kind) {
            Kind.TRAIN -> Network.train(e.a, e.b, t, opts.sunday)?.let { (dep, arr) -> Go(dep, Network.lastTrain(e.a, e.b, opts.sunday), ride = arr - dep) }
            Kind.WALK -> {
                val start = norm(Network.WALKS[e.walk])
                if (ski.walks.any { it.open && norm(it.name).startsWith(start) }) win(Network.WALK_HOURS.first, Network.WALK_HOURS.last) else null
            }
            Kind.LIFT -> ski.lifts.filter { it.open && it.id in e.groups[0] }.mapNotNull { l ->
                val sp = l.span
                when {
                    // A cable car from the valley: by its timetable, the next run and its ride, closing with the last run.
                    sp == null && Network.inValley(l.id) -> Network.valley(l.id, e.a, e.b, t, opts.day)?.let { (dep, arr) ->
                        Go(dep, Network.lastValley(l.id, e.a, e.b, opts.day), l, ride = arr - dep)
                    }
                    // Without hours and timetable: from 6:00 to 23:00, with no closing time to show.
                    sp == null -> if (t < Lift.TIMETABLE.last) Go(maxOf(t, Lift.TIMETABLE.first), null, l) else null
                    t < sp.last -> Go(maxOf(t, sp.first), sp.last, l)
                    else -> null
                }
            }.minByOrNull { it.dep }
            Kind.RUN -> {
                val open = e.groups.map { g -> ski.slopes.filter { it.open && it.id in g && allowed(it) } }
                if (open.all { it.isNotEmpty() }) win(Network.RUN_HOURS.first, Network.RUN_HOURS.last)?.copy(slopes = open) else null
            }
        }
    }

    private fun duration(e: Edge) = if (e.kind == Kind.LIFT || e.kind == Kind.TRAIN) e.min else (e.min * opts.pace).roundToLong().toInt()

    private class Leg(val steps: List<Step>, val end: Int, val node: String)

    /** The earliest arrival from the start places at one of the goal places, leaving at minute [t0], over what is open when you get there. */
    private fun route1(starts: List<String>, goals: List<String>, t0: Int): Leg? {
        val best = HashMap<String, Int>()
        starts.forEach { best[it] = t0 }
        val prev = HashMap<String, Step>()
        val queue = ArrayList(starts)
        while (queue.isNotEmpty()) {
            queue.sortBy { best.getValue(it) }
            val node = queue.removeAt(0)
            val t = best.getValue(node)
            if (node in goals) {
                val steps = ArrayList<Step>()
                var n = node
                while (true) { val s = prev[n] ?: break; steps.add(0, s); n = s.edge.a }
                return Leg(steps, t, node)
            }
            for (e in Network.OUT[node].orEmpty()) {
                val go = take(e, t) ?: continue
                val arr = go.dep + (go.ride ?: duration(e))
                val old = best[e.b]
                if (old == null || arr < old) {
                    best[e.b] = arr
                    prev[e.b] = Step(e, t, go.dep, arr, go.close, go.lift, go.slopes)
                    queue.add(e.b)
                }
            }
        }
        return null
    }

    /** Leg by leg, through the stops on the way; at each stop on the way a pause of [stays] minutes (in their order). */
    fun legs(stops: List<List<String>>, t0: Int, stays: List<Int> = emptyList()): Plan.Route? {
        val steps = ArrayList<Step>()
        val pauses = ArrayList<Pause>()
        var from = stops.first()
        var t = t0
        for (i in 1 until stops.size) {
            val r = route1(from, stops[i], t) ?: return null
            steps.addAll(r.steps)
            t = r.end
            val stay = if (i < stops.size - 1) stays.getOrElse(i - 1) { 0 } else 0
            if (stay > 0) {
                pauses += Pause(steps.size, t, stay)
                t += stay
            }
            from = listOf(r.node)
        }
        return Plan.Route(steps, t, pauses)
    }

    /** The route through [stops] (each a list of place keys, the first the start), leaving at minute [at], with pauses on the way. */
    fun plan(stops: List<List<String>>, at: Int, stays: List<Int> = emptyList()): Plan =
        legs(stops, at, stays) ?: Plan.Shut(whyShut(stops, at))

    private fun shutName(e: Edge): String = when (e.kind) {
        Kind.LIFT -> "Lift " + e.groups[0].joinToString("/") + " (" + Network.name(e.a) + " → " + Network.name(e.b) + ")"
        Kind.WALK -> "Weg " + Network.WALKS[e.walk]
        Kind.TRAIN -> "Zug"
        Kind.RUN -> {
            val g = e.groups.firstOrNull { g -> ski.slopes.none { it.open && it.id in g && allowed(it) } } ?: e.groups[0]
            (if (g.size > 1) "Pisten " else "Piste ") + g.take(3).joinToString(", ") + if (g.size > 3) " …" else ""
        }
    }

    /** The route with the fewest closed parts (then the earliest), as if those were open: its closed parts. Null without any way. */
    private fun blockers(starts: List<String>, goals: List<String>, t0: Int, all: Planner): List<Edge>? {
        val best = HashMap<String, Pair<Int, Int>>()
        starts.forEach { best[it] = 0 to t0 }
        val prev = HashMap<String, Pair<Edge, Boolean>>()
        val queue = ArrayList(starts)
        val order = compareBy<Pair<Int, Int>>({ it.first }, { it.second })
        while (queue.isNotEmpty()) {
            queue.sortWith { x, y -> order.compare(best.getValue(x), best.getValue(y)) }
            val node = queue.removeAt(0)
            val (c, t) = best.getValue(node)
            if (node in goals) {
                val out = ArrayList<Edge>()
                var n = node
                while (true) { val (e, shut) = prev[n] ?: break; if (shut) out.add(0, e); n = e.a }
                return out
            }
            // Runs that meet where no station is (a hub) are one way: two closed ones on it count once.
            for (e in Network.THROUGH[node].orEmpty()) {
                var go = take(e, t)
                var shut = false
                if (go == null) { go = all.take(e, t); shut = true }
                if (go == null) continue
                val v = (c + if (shut) 1 else 0) to (go.dep + (go.ride ?: duration(e)))
                val old = best[e.b]
                if (old == null || order.compare(v, old) < 0) { best[e.b] = v; prev[e.b] = e to shut; queue.add(e.b) }
            }
        }
        return null
    }

    /**
     * The fewest of the means left out that would make the route work, with [stays] on the way; of those that do,
     * the one that arrives first. Null if none does, or nothing is left out.
     */
    fun needs(stops: List<List<String>>, t0: Int, stays: List<Int> = emptyList()): Set<Means>? {
        val missing = Means.entries.filter { it !in opts.means }
        val sets = (1 until (1 shl missing.size)).map { bits -> missing.filterIndexed { i, _ -> bits and (1 shl i) != 0 }.toSet() }
        for (n in 1..missing.size) {
            val works = sets.filter { it.size == n }.mapNotNull { add ->
                Planner(ski, opts.copy(means = opts.means + add)).legs(stops, t0, stays)?.let { add to it.end }
            }
            if (works.isNotEmpty()) return works.minBy { it.second }.first
        }
        return null
    }

    /** Why a route is shut: the means or levels chosen, the closed parts in the way (at most 2), or the end of the operating hours. */
    fun whyShut(stops: List<List<String>>, t0: Int): String {
        needs(stops, t0)?.let { add -> return "Nur mit " + add.sortedBy { it.ordinal }.joinToString(" und ") { it.label } }
        if (opts.levels != Levels.ALL && Planner(ski, opts.copy(levels = Levels.ALL)).legs(stops, t0) != null)
            return "Nur über Pisten, die du ausgeschlossen hast (${opts.levels.label})"
        val all = Planner(ski.allOpen(), opts)
        val shut = ArrayList<String>()
        for (i in 1 until stops.size) {
            val b = blockers(stops[i - 1], stops[i], t0, all) ?: return "Heute keine Verbindung mehr · morgen früh neu prüfen"
            for (e in b) {
                val n = shutName(e)
                val dup = shut.any { it == n || (e.kind == Kind.LIFT && it.startsWith("Lift " + e.groups[0].joinToString("/") + " (")) }
                if (!dup) shut.add(n)
            }
        }
        return if (shut.isEmpty()) "Ein Lift schliesst unterwegs zu früh"
        else "Zu: " + shut.take(2).joinToString(", ") + if (shut.size > 2) " und ${shut.size - 2} weitere" else ""
    }

    companion object {
        /** Words to compare: small letters, umlauts as plain letters, no brackets or signs. */
        fun fold(t: String): String = t.lowercase()
            .replace(Regex("[äàâá]"), "a").replace(Regex("[öôó]"), "o").replace(Regex("[üûú]"), "u").replace(Regex("[éèêë]"), "e")
            .replace("ß", "ss").replace("ae", "a").replace("oe", "o").replace("ue", "u")

        fun norm(t: String): String = fold(t).replace(Regex("\\(.*?\\)"), " ").replace(Regex("[^a-z0-9 ]"), " ").replace(Regex("\\s+"), " ").trim()
    }
}
