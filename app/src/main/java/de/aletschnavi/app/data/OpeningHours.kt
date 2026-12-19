package de.aletschnavi.app.data

/**
 * Opening hours as OpenStreetMap writes them, in the forms the places of the Aletsch Arena use:
 * "Mo-Sa 10:00-22:30; Su 10:00-17:00", "Dec-Apr 10:00-16:15", "Mo off;Tu-Su 08:30-17:00", "Fr,Sa 21:00-02:00", "24/7".
 * A later rule replaces an earlier one for the days it names. Anything else is not guessed: [parse] gives null.
 */
class OpeningHours private constructor(private val rules: List<Rule>) {

    /** Months 1–12 and days 1 (Monday) – 7 (Sunday), null for all; spans in minutes of the day, past 1440 after midnight. */
    private class Rule(val months: Set<Int>?, val days: Set<Int>?, val spans: List<IntRange>?, val off: Boolean)

    sealed interface State {
        /** Open now, until minute [until] of the day (past 1440: after midnight). */
        data class Open(val until: Int) : State

        /** Closed now; opens at minute [opens] later today, or not today (null). */
        data class Closed(val opens: Int?) : State

        /** Open that day, but the hours are not given. */
        data object Unknown : State
    }

    /** The state on day [dow] (1 Monday … 7 Sunday) in month [month] (1–12) at minute [minute] of the day. */
    fun at(dow: Int, month: Int, minute: Int): State {
        // A span of the evening before that runs past midnight.
        val yesterday = ruleFor(if (dow == 1) 7 else dow - 1, month)
        yesterday?.spans?.filter { it.last > 1440 }?.firstOrNull { minute < it.last - 1440 }?.let { return State.Open(it.last - 1440) }
        val rule = ruleFor(dow, month) ?: return State.Closed(null)
        if (rule.off) return State.Closed(null)
        val spans = rule.spans ?: return State.Unknown
        spans.firstOrNull { minute >= it.first && minute < it.last }?.let { return State.Open(it.last) }
        return State.Closed(spans.map { it.first }.filter { it > minute }.minOrNull())
    }

    private fun ruleFor(dow: Int, month: Int): Rule? =
        rules.lastOrNull { (it.days == null || dow in it.days) && (it.months == null || month in it.months) }

    companion object {
        private val DAYS = listOf("Mo", "Tu", "We", "Th", "Fr", "Sa", "Su")
        private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
        private val TIME = Regex("(\\d{1,2}):(\\d{2})-(\\d{1,2}):(\\d{2})")

        fun parse(text: String): OpeningHours? = runCatching {
            val t = text.trim()
            if (t == "24/7") return OpeningHours(listOf(Rule(null, null, listOf(0..1440), false)))
            OpeningHours(t.split(";").map { it.trim() }.filter { it.isNotEmpty() }.mapNotNull { rule(it) })
        }.getOrNull()

        /** One rule; null if it does not apply on ordinary days (public holidays only), and a failure if it cannot be read. */
        private fun rule(text: String): Rule? {
            var months: Set<Int>? = null
            var days: Set<Int>? = null
            var spans: List<IntRange>? = null
            var off = false
            for (token in text.split(Regex("\\s+"))) {
                when {
                    token == "off" || token == "closed" -> off = true
                    token.split(",").all { TIME.matches(it) } -> spans = token.split(",").map { span(it) }
                    token.split(",").all { part -> part.split("-").all { it in MONTHS } } -> months = set(token, MONTHS, 12)
                    token.split(",").all { part -> part == "PH" || part.split("-").all { it in DAYS } } -> {
                        val ordinary = token.split(",").filter { it != "PH" }
                        if (ordinary.isEmpty()) return null
                        days = set(ordinary.joinToString(","), DAYS, 7)
                    }
                    else -> error("cannot read $token")
                }
            }
            return Rule(months, days, spans, off)
        }

        private fun span(t: String): IntRange {
            val (h1, m1, h2, m2) = TIME.matchEntire(t)!!.destructured
            val a = h1.toInt() * 60 + m1.toInt()
            var b = h2.toInt() * 60 + m2.toInt()
            if (b <= a) b += 1440   // past midnight
            return a..b
        }

        /** "Mo-We,Fr" or "Dec-Apr" as numbers from 1; ranges may wrap ("Su-Mo", "Dec-Apr"). */
        private fun set(token: String, names: List<String>, size: Int): Set<Int> = token.split(",").flatMap { part ->
            val ends = part.split("-").map { names.indexOf(it) + 1 }
            if (ends.size == 1) listOf(ends[0])
            else {
                val (a, b) = ends
                if (a <= b) (a..b).toList() else (a..size).toList() + (1..b).toList()
            }
        }.toSet()
    }
}
