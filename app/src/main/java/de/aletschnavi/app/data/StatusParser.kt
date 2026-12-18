package de.aletschnavi.app.data

/**
 * Reads the status report of the Aletsch Arena (the HTML page) into a [Status].
 * The page is turned into lines first: a block (a row, a cell) is a line, inline parts stay on it.
 */
object StatusParser {
    const val URL = "https://www.aletscharena.ch/en/here-now/live/status-report/status-report-winter"
    const val URL_FALLBACK = "https://www.aletscharena.ch/en/live/status-report"

    private const val WORDS = "open|opened|in operation|geöffnet|offen|in betrieb|closed|geschlossen|out of service|ausser betrieb|in preparation|in vorbereitung"
    private val CI = RegexOption.IGNORE_CASE
    private val STATE = Regex("^($WORDS)$", CI)
    private val STATE_IN = Regex("(?:^|\\s)($WORDS)(?=\\s|$)", CI)
    private val IS_OPEN = Regex("^(open|opened|in operation|geöffnet|offen|in betrieb)$", CI)
    private val LIFT = Regex("^([A-Z]{1,2}\\d?)\\s*[-–]\\s*(\\S.*)$")
    private val TIME = Regex("(\\d{1,2}:\\d{2})\\s*[-–]\\s*(\\d{1,2}:\\d{2})")
    private val LIFT_HEAD = Regex("^(lifts|anlagen|bergbahnen|lifte)$", CI)
    private val SLOPE_HEAD = Regex("^(slopes|pisten)$", CI)
    private val WALK_HEAD = Regex("^(winter hiking highlights|winter hiking trails|winter trails|winterwanderwege|winterwanderungen)$", CI)
    private val SLED_HEAD = Regex("^(sledging slopes?|tobogganing|schlittelwege|schlittelpisten|schlitteln)$", CI)
    private val HEADING = Regex(
        "^(lifts|anlagen|bergbahnen|lifte|slopes|pisten|winter hiking highlights|winter hiking trails|winter trails|winterwanderwege|winterwanderungen|" +
            "snowshoe trails|schneeschuhtrails|sledging slopes?|tobogganing|schlittelwege|schlittelpisten|schlitteln|snowparks?|cross-country skiing|" +
            "cross-country ski trails|langlauf|langlaufloipen|view points & more activities|weather-dependent leisure facilities)$",
        CI,
    )
    private val SCRIPT = Regex("<(script|style)[\\s\\S]*?</\\1>", CI)
    private val ATTR = Regex("<[a-z][^>]*?\\b(?:alt|title|aria-label|data-status)=\"([^\"]*)\"[^>]*>", CI)
    private val BLOCK = Regex(
        "</?(?:li|div|p|tr|td|th|h[1-6]|ul|ol|section|article|header|footer|br|dt|dd|dl|table|tbody|thead|main|nav|aside|figure)\\b[^>]*>",
        CI,
    )
    private val TAG = Regex("<[^>]+>")
    // Whitespace as JavaScript sees it, so that thin and no-break spaces count as spaces.
    private val SPACES = Regex("[\\s\\u00a0\\u1680\\u2000-\\u200a\\u2028\\u2029\\u202f\\u205f\\u3000\\ufeff]+")
    private val CODE_ONLY = Regex("^[A-Z]{1,2}\\d?$")
    private val KM = Regex("^(\\d+(?:[.,]\\d+)?)\\s*km$", CI)
    private val LEVEL_LINE = Regex("^((very )?(easy|moderate|difficult) slope|slope \\w+|(high)?speed slope|(leichte|mittlere|schwere) piste|skiroute)$", CI)
    private val NUMBERED = Regex("^(\\d{1,3}(?:\\s?[a-z](?=\\s))?)\\s+(\\S.*)$")
    private val DASH = Regex("\\s+[-–]\\s+")
    private val OUT_OF = Regex(" out of \\d", CI)
    private val RUN = Regex("Fiescheralp\\s*[-–]\\s*(?:Laxerwald\\s*[-–]\\s*)?Lax\\b", CI)
    private val RUN_WORD = Regex("\\b(open|opened|geöffnet|offen|closed|geschlossen|out of service|ausser betrieb|in preparation|in vorbereitung)\\b", CI)
    private val RUN_KM = Regex("(\\d+(?:[.,]\\d+)?)\\s*km", CI)
    private val UPDATE = Regex("Last update:\\s*(\\d{1,2})\\s+([A-Za-z]+)\\s+(\\d{4}),?\\s*(\\d{1,2}:\\d{2})", CI)
    private val MONTHS = listOf("january", "february", "march", "april", "may", "june", "july", "august", "september", "october", "november", "december")

    class ParseException(message: String) : Exception(message)

    fun read(html: String): Status {
        val lines = linesOf(html)
        val text = lines.joinToString("\n")
        val run = RUN.find(text) ?: throw ParseException("Schlittelpiste nicht gefunden")
        val near = text.substring(run.range.first, minOf(text.length, run.range.first + 300))
        val word = RUN_WORD.find(near) ?: throw ParseException("Kein Status der Schlittelpiste")
        val w = word.groupValues[1].lowercase()
        val km = RUN_KM.find(near.substring(0, word.range.first))?.groupValues?.get(1)?.replace(",", ".")?.toDoubleOrNull()
        val up = UPDATE.find(text)
        val month = up?.let { MONTHS.indexOf(it.groupValues[2].lowercase()) } ?: -1
        val lifts = liftsOf(lines)
        // A page without lifts has changed beyond reading: better the last good report than an empty one.
        if (lifts.size < 5) throw ParseException("Keine Lifte gefunden")
        return Status(
            run = when {
                Regex("open|geöffnet|offen").containsMatchIn(w) -> "open"
                Regex("prep|vorb").containsMatchIn(w) -> "soon"
                else -> "closed"
            },
            km = km ?: 11.0,
            stamp = if (up != null && month >= 0) Stamp(up.groupValues[1].toInt(), month + 1, up.groupValues[4]) else null,
            lifts = lifts,
            slopes = sectionOf(lines, SLOPE_HEAD, ::slopesFrom),
            walks = sectionOf(lines, WALK_HEAD, ::namesFrom),
            sleds = sectionOf(lines, SLED_HEAD, ::slopesFrom),
        )
    }

    fun linesOf(html: String): List<String> {
        val raw = html.replace(SCRIPT, " ")
            .replace(ATTR) { m -> val v = m.groupValues[1].trim(); if (STATE.matches(v)) m.value + "<br>" + v + "<br>" else m.value }
            .replace(BLOCK, "\n").replace(TAG, " ")
            .replace("&nbsp;", " ").replace("\u00a0", " ").replace("&amp;", "&")
            .replace("&ndash;", "–").replace("&#8211;", "–").replace("&#039;", "'").replace("&#39;", "'")
            .split("\n").map { it.replace(SPACES, " ").replace("( ", "(").replace(" )", ")").trim() }.filter { it.isNotEmpty() }
        val out = ArrayList<String>(raw.size)
        for (l in raw) {
            if (out.isNotEmpty() && CODE_ONLY.matches(out.last()) && (l.startsWith("-") || l.startsWith("–"))) out[out.size - 1] = out.last() + " " + l
            else out.add(l)
        }
        return out
    }

    /** Hours as "8:30–16:30", or null where the page gives none (or 0:00 – 0:00). */
    fun hoursOf(text: String?): String? {
        val t = TIME.find(text ?: "") ?: return null
        val (a, b) = t.destructured
        return if ((a == "0:00" && b == "0:00") || (a == "00:00" && b == "00:00")) null else "$a–$b"
    }

    /** The lifts: a line "A1 - Name", its hours and state in that line or in the next 4. */
    fun liftsOf(lines: List<String>): List<Lift> {
        val lifts = ArrayList<Lift>()
        val seen = HashSet<String>()
        fun push(id: String, rawName: String, word: String, hours: String?) {
            val name = rawName.replace(TIME, "").replace(DASH, " – ").replace(SPACES, " ").trim().take(120)
            if (name.isEmpty() || !seen.add(id + name) || lifts.size >= 90) return
            lifts.add(Lift(id, name, IS_OPEN.matches(word), hours))
        }
        lines.forEachIndexed { i, l ->
            val m = LIFT.find(l) ?: return@forEachIndexed
            val id = m.groupValues[1]
            val rest = m.groupValues[2]
            val inLine = STATE_IN.find(rest)
            if (inLine != null) {
                push(id, rest.substring(0, inLine.range.first), inLine.groupValues[1], hoursOf(rest))
                return@forEachIndexed
            }
            var hours = hoursOf(rest)
            var n = i + 1
            while (n <= i + 4 && n < lines.size) {
                if (LIFT.containsMatchIn(lines[n])) return@forEachIndexed
                hours = hours ?: hoursOf(lines[n])
                val w = STATE.find(lines[n]) ?: if (lines[n].length < 40) STATE_IN.find(lines[n]) else null
                if (w != null) {
                    push(id, rest, w.groupValues[1], hours)
                    return@forEachIndexed
                }
                n++
            }
        }
        if (lifts.isNotEmpty()) return lifts
        // No codes: the rows between the heading Lifts and the next heading, each a name, its hours and its state.
        lines.forEachIndexed { from, l ->
            if (!LIFT_HEAD.matches(l)) return@forEachIndexed
            var name: String? = null
            var hours: String? = null
            var n = from + 1
            while (n < lines.size && !HEADING.matches(lines[n])) {
                val w = STATE.find(lines[n])
                if (w != null && name != null) {
                    push("", name, w.groupValues[1], hours); name = null; hours = null
                } else if (TIME.containsMatchIn(lines[n])) {
                    hours = hoursOf(lines[n])
                } else if (w == null && !Regex("^(bike transport|velotransport)$", CI).matches(lines[n]) && !OUT_OF.containsMatchIn(lines[n]) && lines[n].length > 2) {
                    name = lines[n]; hours = null
                }
                n++
            }
        }
        return lifts
    }

    fun levelOf(t: String): String? = when {
        Regex("difficult|schwer|black|schwarz", CI).containsMatchIn(t) -> "schwarz"
        Regex("moderate|mittel|red|rot", CI).containsMatchIn(t) -> "rot"
        Regex("easy|leicht|blue|blau", CI).containsMatchIn(t) -> "blau"
        Regex("yellow|gelb|route|freeride", CI).containsMatchIn(t) -> "Skiroute"
        else -> null
    }

    /** The page names each part more than once (a summary at the top, then the list): read under each heading, keep the longest. */
    private fun <T> sectionOf(lines: List<String>, head: Regex, readFrom: (List<String>, Int) -> List<T>): List<T> {
        var best: List<T> = emptyList()
        lines.forEachIndexed { i, l ->
            if (head.matches(l)) {
                val got = readFrom(lines, i)
                if (got.size > best.size) best = got
            }
        }
        return best
    }

    /** Rows with a number ("18 a Giltsteina" is 18a), a length, a level and a state, as the slopes and the sledging runs have them. */
    fun slopesFrom(lines: List<String>, from: Int): List<Slope> {
        val out = ArrayList<Slope>()
        val seen = HashSet<String>()
        var id = ""; var name = ""; var km: Double? = null; var level: String? = null; var cur = false
        var n = from + 1
        while (n < lines.size && !HEADING.matches(lines[n]) && out.size < 150) {
            val l = lines[n]
            val k = KM.find(l)
            when {
                STATE.matches(l) -> {
                    if (cur && seen.add(listOf(id, name, km, level).joinToString("|"))) out.add(Slope(id, name, km, level, IS_OPEN.matches(l)))
                    cur = false
                }
                k != null -> if (cur) km = k.groupValues[1].replace(",", ".").toDoubleOrNull()
                LEVEL_LINE.matches(l) -> if (cur) level = levelOf(l)
                !TIME.containsMatchIn(l) && l.length > 1 && l.length < 90 -> {
                    val m = NUMBERED.find(l)
                    id = m?.groupValues?.get(1)?.replace(" ", "") ?: ""
                    name = (m?.groupValues?.get(2) ?: l).replace(DASH, " – ")
                    km = null; level = null; cur = true
                }
            }
            n++
        }
        return out
    }

    /** Rows with a name and a state, as the winter walks have them. */
    fun namesFrom(lines: List<String>, from: Int): List<Walk> {
        val out = ArrayList<Walk>()
        var name: String? = null
        var n = from + 1
        while (n < lines.size && !HEADING.matches(lines[n]) && out.size < 40) {
            val l = lines[n]
            if (STATE.matches(l)) {
                name?.let { out.add(Walk(it.replace(DASH, " – "), IS_OPEN.matches(l))) }
                name = null
            } else if (l.length in 3..89 && !OUT_OF.containsMatchIn(l)) {
                name = l
            }
            n++
        }
        return out
    }
}
