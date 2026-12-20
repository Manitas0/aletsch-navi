package de.aletschnavi.app.nav

/** A point on the earth. */
data class LatLon(val lat: Double, val lon: Double)

/**
 * A place of the ski area: a station or a meeting point of runs, with other names and its GPS points: the stations of the lifts
 * (BAV, swissTLM3D, OpenStreetMap) and the stops of the train (BAV). A [hub] is a meeting point of runs on the mountain: the
 * routes pass it, but it is no goal of its own.
 */
data class Place(val key: String, val names: List<String>, val points: List<LatLon>, val hub: Boolean = false) {
    val name: String get() = names.first()
}

enum class Kind { LIFT, RUN, WALK, TRAIN }

/**
 * A way from place [a] to place [b] that takes about [min] minutes (with the wait).
 * A lift: [groups] holds its codes. A run: 1 open piste of each group is needed, the groups follow each other.
 * A walk: [walk] is its number in [Network.WALKS].
 */
data class Edge(val kind: Kind, val groups: List<List<String>>, val a: String, val b: String, val min: Int, val walk: Int = -1) {
    /** How the edge is written in [Network.MAP] and in the lines of assets/aletsch_ski.json: "53 BH>AJ", "~0 RA>BA". */
    val key: String get() = groups.joinToString("/") { it.joinToString(",") } + " " + a + ">" + b
}

/**
 * The ski area as a network, read from the official piste map 2026/27 and checked against OpenStreetMap, the stations of
 * BAV and the terrain of swissALTI3D (tools/aletsch_ski.py: every run goes down, its minutes come from its line).
 * "a<>b" goes both ways, "a>b" one way. "~n" is winter walk n, "=" the train in the valley.
 */
object Network {
    private fun p(vararg c: Double) = c.toList().chunked(2).map { LatLon(it[0], it[1]) }

    val PLACES: List<Place> = listOf(
        Place("RA", listOf("Riederalp", "Riederalp Mitte", "Riederalp West"), p(46.37796, 8.03325, 46.37599, 8.02603, 46.38119, 8.03970, 46.38028, 8.03561, 46.37522, 8.02402, 46.37768, 8.02693, 46.38203, 8.04182)),
        Place("RF", listOf("Riederfurka"), p(46.37477, 8.01554, 46.37772, 8.01761)),
        Place("HF", listOf("Hohfluh"), p(46.38614, 8.02784)),
        Place("MF", listOf("Moosfluh"), p(46.39584, 8.04831)),
        Place("BS", listOf("Blausee"), p(46.39021, 8.04500, 46.39084, 8.04543)),
        Place("SO", listOf("Scheene Bodu"), p(46.38799, 8.05043)),
        Place("GG", listOf("Golmenegg"), p(46.38729, 8.05066)),
        Place("ZB", listOf("Zenischbrunnu"), p(46.38936, 8.04815), hub = true),
        Place("BA", listOf("Bettmeralp"), p(46.38611, 8.05794, 46.38621, 8.05811, 46.38724, 8.05778, 46.39226, 8.06438, 46.39145, 8.06710, 46.39170, 8.06756, 46.39159, 8.06613, 46.38953, 8.05804, 46.39006, 8.06286, 46.38950, 8.06122)),
        Place("BE", listOf("Bettmersee", "Läger"), p(46.39236, 8.05784, 46.39086, 8.05562, 46.39205, 8.05879, 46.39142, 8.05977, 46.39392, 8.06069)),
        Place("AM", listOf("Alpmatten"), p(46.38919, 8.06453, 46.38908, 8.06341)),
        Place("AJ", listOf("Aletsch", "Biel"), p(46.39874, 8.05563), hub = true),
        Place("BH", listOf("Bettmerhorn"), p(46.41029, 8.07715)),
        Place("HB", listOf("Hohbalm"), p(46.40842, 8.07912, 46.40756, 8.07828), hub = true),
        Place("BB", listOf("Bärgeralpa"), p(46.40915, 8.08624, 46.40808, 8.08735), hub = true),
        Place("SB", listOf("Schönbiel", "Salzgäb"), p(46.40368, 8.07922)),
        Place("BI", listOf("Bättmerhitta"), p(46.40150, 8.08300, 46.40145, 8.08261)),
        Place("WB", listOf("Wurzenbord"), p(46.39693, 8.07897)),
        Place("LU", listOf("Laxeralp unten", "Laxeralp 1"), p(46.40642, 8.10139)),
        Place("LX", listOf("Laxeralp", "Laxeralp 2"), p(46.40495, 8.09565, 46.40521, 8.09622)),
        Place("LO", listOf("Laxeralp oben"), p(46.40882, 8.09254)),
        Place("FA", listOf("Fiescheralp", "Kühboden", "Schlittelpiste"), p(46.41328, 8.10367, 46.41307, 8.10315, 46.41365, 8.10294, 46.41374, 8.10329, 46.41686, 8.10575, 46.41225, 8.10382, 46.41134, 8.10050)),
        Place("EH", listOf("Eggishorn"), p(46.42709, 8.09344)),
        Place("FL", listOf("Flesch"), p(46.42133, 8.09043)),
        Place("TA", listOf("Talegga"), p(46.42378, 8.09921)),
        Place("HM", listOf("Heimatt"), p(46.41544, 8.11926)),
        Place("FI", listOf("Fiesch"), p(46.40600, 8.13407, 46.40618, 8.13390)),
        Place("LA", listOf("Lax"), p(46.38883, 8.11752, 46.38688, 8.11701)),
        Place("MO", listOf("Mörel", "Mörel-Filet"), p(46.35667, 8.04589, 46.35655, 8.04571, 46.35620, 8.04727)),
        Place("GR", listOf("Greich"), p(46.36703, 8.03971)),
        Place("RM", listOf("Ried-Mörel"), p(46.36024, 8.03458)),
        Place("BT", listOf("Betten Talstation", "Bettmeralp Talstation"), p(46.37134, 8.07680, 46.37141, 8.07700, 46.37117, 8.07656)),
        Place("BD", listOf("Betten Dorf", "Betten"), p(46.37510, 8.06807, 46.37519, 8.06803)),
    )
    val BY_KEY: Map<String, Place> = PLACES.associateBy { it.key }
    fun name(key: String): String = BY_KEY[key]?.name ?: key

    const val MAP = "A1 MO<>RM 8; A2 RM<>RA 8; A3 MO<>RA 12; A3 MO<>GR 6; A3 GR<>RA 7; B RA>RF 8; C RA>HF 8; E RA<>BS 6; E BS<>MF 5; E RA<>MF 10; " +
        "F RA>GG 6; I1 BA>BS 8; I1 BA>SO 5; J1,J2,K,P BA>BE 5; Q BA<>AM 3; L1,L2 AM>BA 5; H1 BT<>BD 6; H2 BD<>BA 8; H3 BT<>BA 10; " +
        "M BA<>BH 12; N BA>SB 8; O BA>WB 8; S1 LU>LX 5; S2 LX>LO 6; R1 FI<>FA 10; U FA>FL 8; X FA<>EH 8; Z FA>TA 8; W HM>FA 8; " +
        "2,3a,3b,4a,4b,4c,1a,1b RF>RA 4; 6a,6b,7,8a,8b,9 HF>RA 8; 12a MF>BS 5; 12a MF>RA 11; 21 MF>AJ 3; " +
        "12,12a,12b,12c,13,14,17,16 BS>RA 7; 12,12a,12b,12c,15 BS>ZB 2; 22/15 AJ>ZB 6; 12,12a,12b,12c,17 ZB>RA 4; 41a/41b ZB>BA 3; " +
        "41 SO>BA 3; 18,18a SO>RA 4; 18 GG>RA 4; 41c/41 GG>BA 3; 42,42b,42c,43,43a,43b,43c BE>BA 2; 44 BA>AM 2; " +
        "53 BH>AJ 9; 54 AJ>BA 8; 52,52a,60,60a/55 BH>HB 4; 55,55a,55b,56/45a,45b,46,46a HB>BA 8; 58 HB>BB 2; 57 BH>BB 8; " +
        "59/45a,45b,46,46a,47 BB>BA 10; 59/48 BB>LX 8; 71b BB>FA 5; 45a,47 SB>BA 8; 48 SB>LX 6; 47a SB>BI 3; 47 BI>BA 7; 48a LO>BI 5; " +
        "49,50 WB>BA 5; 76 LO>LX 2; 76a/93 LO>LX 4; 71b,76a LO>FA 3; 77 LX>LU 2; " +
        "70 EH>FL 6; 71 FL>BB 7; 72,73,74 FL>FA 7; 84,84a,86/74,75 TA>FA 6; 83b,83c/83a TA>HM 14; 83/83a EH>HM 17; " +
        "78,82,85 FA>HM 7; 92 FA>LU 3; 92/79 FA>LA 39; 80 HM>FI 19; " +
        "~0 RA>BA 61; ~0 BA>RA 59; ~1 SO>RA 48; ~1 RA>SO 59; ~2 SO>BA 57; ~2 BA>SO 62; ~3 BA>BI 82; ~3 BI>BA 64; ~4 FA>BI 43; ~4 BI>FA 44; " +
        "~5 MF>HF 49; ~5 HF>MF 58; ~6 HF>RF 34; ~6 RF>HF 46; " +
        "= MO<>BT 6; = MO<>LA 18; = MO<>FI 23; = BT<>LA 12; = BT<>FI 17; = LA<>FI 5"

    /** Winter walks, by the start of their name on the status page. */
    val WALKS = listOf("Riederalp – Bettmeralp", "Scheene Bodu – Riederalp", "Scheene Bodu – Bettmeralp", "Bettmeralp – Bättmerhitta", "Fiescheralp – Bättmerhitta", "Moosfluh – Hohfluh", "Hohfluh – Riederfurka")

    /** Walks count from 8:00 to 17:30, runs from 9:00 to 17:00 (the page sets them open at 9:00). */
    val WALK_HOURS = 480..1050
    val RUN_HOURS = 540..1020

    /**
     * The train in the valley (Matterhorn Gotthard Bahn, timetable 2026/27, from opentransportdata.swiss): every train
     * between Mörel and Fiesch, a line each, with the time it stops at each station in the order of the head line
     * ("arrival/departure" where it waits). Two an hour by day, one an hour after 19:30. "Mo-Sa" runs on all days but
     * Sundays (holidays too), "So" only on Sundays.
     */
    private val TIMETABLE = """
        MO BT LA FI
        0557 0603 0617 0622
        0633 0638/0639 0650 0655
        0657 0703 0717 0722
        0733 0738/0739 0750 0755
        0757 0803 0817 0822
        0833 0838/0839 0850 0855
        0857 0903 0917 0922
        0933 0938/0939 0950 0955
        0957 1003 1017 1022
        1033 1038/1039 1050 1055
        1057 1103 1117 1122
        1133 1138/1139 1150 1155
        1157 1203 1217 1222
        1233 1238/1239 1250 1255
        1257 1303 1317 1322
        1333 1338/1339 1350 1355
        1357 1403 1417 1422
        1433 1438/1439 1450 1455
        1457 1503 1517 1522
        1533 1538/1539 1550 1555
        1557 1603 1617 1622
        1633 1638/1639 1650 1655
        1657 1703 1717 1722
        1733 1738/1739 1750 1755
        1757 1803 1817 1822
        1833 1838/1839 1850 1855
        1857 1903 1917 1922
        1933 1938/1939 1950 1955
        2033 2038/2039 2050 2055
        2133 2138/2139 2150 2155
        2257 2303 2317 2322 Mo-Sa
        2319 2324/2325 2335 2341 So
        FI LA BT MO
        0629 0634 0647 0653
        0655 0701 0714/0715 0721
        0729 0734 0747 0753
        0755 0801 0814/0815 0821
        0829 0834 0847 0853
        0855 0901 0914/0915 0921
        0929 0934 0947 0953
        0955 1001 1014/1015 1021
        1029 1034 1047 1053
        1055 1101 1114/1115 1121
        1129 1134 1147 1153
        1155 1201 1214/1215 1221
        1229 1234 1247 1253
        1255 1301 1314/1315 1321
        1329 1334 1347 1353
        1355 1401 1414/1415 1421
        1429 1434 1447 1453
        1455 1501 1514/1515 1521
        1529 1534 1547 1553
        1555 1601 1614/1615 1621
        1629 1634 1647 1653
        1655 1701 1714/1715 1721
        1729 1734 1747 1753
        1755 1801 1814/1815 1821
        1829 1834 1847 1853
        1855 1901 1914/1915 1921
        1929 1934 1947 1953
        1955 2001 2014/2015 2021
        2031 2036 2047 2053
        2131 2136 2147 2153
        2158 2203 2215 2221
        2325 2331/2332 2344 2350 Mo-Sa
        2345 2350 2403 2409 So
    """.trimIndent()

    /** One train: its stops in order, when it arrives at and leaves each, and on which days it runs (null: every day). */
    class Trip(val stops: List<String>, val arr: IntArray, val dep: IntArray, val sunday: Boolean?)

    val TRIPS: List<Trip> = run {
        var stops = emptyList<String>()
        fun min(hhmm: String) = hhmm.take(2).toInt() * 60 + hhmm.drop(2).toInt()
        TIMETABLE.lines().map { it.trim() }.filter { it.isNotEmpty() }.mapNotNull { line ->
            val cells = line.split(" ")
            if (cells[0][0].isLetter()) { stops = cells; return@mapNotNull null }
            val times = cells.take(stops.size).map { c -> c.split("/").map(::min) }
            Trip(stops, times.map { it.first() }.toIntArray(), times.map { it.last() }.toIntArray(),
                when (cells.getOrNull(stops.size)) { "So" -> true; "Mo-Sa" -> false; else -> null })
        }
    }

    private fun trains(a: String, b: String, sunday: Boolean): List<Pair<Int, Int>> = TRIPS.mapNotNull { tr ->
        val i = tr.stops.indexOf(a)
        val j = tr.stops.indexOf(b)
        if (i >= 0 && j > i && (tr.sunday == null || tr.sunday == sunday)) tr.dep[i] to tr.arr[j] else null
    }

    /** The next train from [a] to [b] at minute [t] or later: when it leaves and when it arrives; null after the last one. */
    fun train(a: String, b: String, t: Int, sunday: Boolean = false): Pair<Int, Int>? =
        trains(a, b, sunday).filter { it.first >= t }.minByOrNull { it.first }

    /** When the last train of the day leaves [a] for [b]. */
    fun lastTrain(a: String, b: String, sunday: Boolean = false): Int? = trains(a, b, sunday).maxOfOrNull { it.first }

    /**
     * The cable cars from the valley, which the status page gives no hours (Aletsch Bahnen, timetable 2026/27 from
     * opentransportdata.swiss, as in the week of 11 January 2027): a line per way with the codes of its lifts and its
     * stations in order; the minutes from the first station to each of the others; and the runs, by when each leaves the
     * station where it begins, or the span of minutes in which a gondola leaves at any minute ("0903-1703"). A run with
     * other minutes has them after "=" ("-" where it does not stop or has not begun), one that does not run every day its
     * days after "@" (Mo Di Mi Do Fr Sa So). A holiday runs as the weekday it falls on. The widget has the same lines.
     */
    private val VALLEY = """
        A1 A2 MO RM RA | 0 5 14 | 0703@Di-So 0703-0901@Mo 0739@Di-So 0803@Di-So 0839@Di-So 0903-1703@Di-So 0903-1801@Mo 1739@Di-So 1803 1839 1903 1939 2003 2139 2320=0,5,-@Mo-Sa 2345=0,5,-@So
        A1 A2 RA RM MO | 0 5 14 | 0600=-,0,5 0633=-,0,5 0639=0,9,14@Mo 0703@Di-So 0703-0901@Mo 0739@Di-So 0803@Di-So 0839@Di-So 0903-1703@Di-So 0903-1801@Mo 1739@Di-So 1803 1839 1903 1939 2003 2139
        A3 MO GR RA | 0 4 12 | 0552 0639 0703 0739 0803 0839 0903 0939=0,4,10 1003 1039=0,-,10 1103 1139 1203 1239=0,-,10 1303 1339=0,-,10 1403 1439=0,-,10 1503 1539=0,-,10 1603 1639 1703 1739=0,4,10 1803 1839 1903 1939 2003 2039 2103=0,4,10 2203 2305@Mo-Sa 2330@So
        A3 RA GR MO | 0 4 12 | 0552 0639 0703 0739 0803 0839 0903 0939=0,4,10 1003 1039=0,-,10 1103 1139 1203 1239=0,-,10 1303 1339=0,-,10 1403 1439=0,-,10 1503 1539=0,-,10 1603 1639 1703 1739=0,4,10 1803 1839 1903 1939 2003 2039 2103 2203 2305@Mo-Sa 2330@So
        H1 BT BD | 0 4 | 0620 0650 0720 0750 0820 0850 0920 0950 1020 1050 1120 1150 1220 1250 1320 1350 1420 1450 1520 1550 1620 1650 1720 1750 1820 1850 1920 1950 2020 2050 2120 2150 2220 2245 2315@Mo-Sa 2336=0,3@So
        H1 BD BT | 0 4 | 0552 0632 0702 0732 0802 0832 0902 0932 1002 1032 1102 1132 1202 1232 1302 1332 1402 1432 1502 1532 1602 1632 1702 1732 1802 1832 1902 1932 2002 2032 2102 2132 2202 2232 2257 2327@Mo-Sa 2345@So
        H2 BD BA | 0 5 | 0545 0625 0655 0725 0755 0825 0855 0925 0955 1025 1055 1125 1155 1225 1255 1325 1355 1425 1455 1525 1555 1625 1655 1725 1755 1825 1855 1925 1955 2025 2055 2125 2155 2225 2250 2320@Mo-Sa 2340@So
        H2 BA BD | 0 5 | 0545 0625 0655 0725 0755 0825 0855 0925 0955 1025 1055 1125 1155 1225 1255 1325 1355 1425 1455 1525 1555 1625 1655 1725 1755 1825 1855 1925 1955 2025 2055 2125 2155 2225 2250 2320@Mo-Sa 2340=0,4@So
        H3 BT BA | 0 7 | 0550@Sa 0620@Sa 0650@Sa 0720@Sa 0750 0820 0850 0920 0950 1020 1050 1120 1150 1220 1250 1320 1350 1420 1450 1520 1550 1620 1650 1720 1750 1820@Fr-So 1850@Fr-So 1920@Fr-So 1950@Fr-So 2020@Fr-Sa 2050@Fr-Sa 2120@Fr 2150@Fr
        H3 BA BT | 0 7 | 0550@Sa 0620@Sa 0650@Sa 0720@Sa 0750 0820 0850 0920 0950 1020 1050 1120 1150 1220 1250 1320 1350 1420 1450 1520 1550 1620 1650 1720 1750 1820@Fr-So 1850@Fr-So 1920@Fr-So 1950@Fr-So 2020@Fr-Sa 2050@Fr-Sa 2120@Fr 2150@Fr
        R1 FI FA | 0 10 | 0715-1729 1830 1930 2135
        R1 FA FI | 0 10 | 0715-1729 1830 1930 2135
    """.trimIndent()

    /**
     * A run of a cable car from the valley, or a gondola's runs one a minute from [from] to [to]: by lifts [lifts], through
     * [stops], [after] minutes after leaving its first station at each (-1 where it does not stop), on [days] (1 Monday … 7 Sunday).
     */
    class Run(val lifts: List<String>, val stops: List<String>, val from: Int, val to: Int, val after: IntArray, val days: Set<Int>)

    private val WEEKDAYS = listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So")

    val RUNS: List<Run> = run {
        fun min(hhmm: String) = hhmm.take(2).toInt() * 60 + hhmm.drop(2).toInt()
        fun minutes(list: String) = list.split(" ", ",").map { it.toIntOrNull() ?: -1 }.toIntArray()
        fun days(s: String): Set<Int> = if (s.isEmpty()) (1..7).toSet() else s.split(",").flatMap { part ->
            val ends = part.split("-").map { WEEKDAYS.indexOf(it) + 1 }
            (ends.first()..ends.last()).toList()
        }.toSet()
        VALLEY.lines().map { it.trim() }.filter { it.isNotEmpty() }.flatMap { line ->
            val (head, usual, runs) = line.split("|").map { it.trim() }
            val heads = head.split(" ")
            val lifts = heads.filter { c -> c.any { it.isDigit() } }
            val stops = heads.filter { c -> c.none { it.isDigit() } }
            runs.split(" ").map { token ->
                val body = token.substringBefore("@")
                val span = body.substringBefore("=").split("-").map(::min)
                val after = body.substringAfter("=", "").ifEmpty { usual }
                Run(lifts, stops, span.first(), span.last(), minutes(after), days(token.substringAfter("@", "")))
            }
        }
    }

    /** Whether lift [lift] runs by the timetable of the cable cars from the valley. */
    fun inValley(lift: String): Boolean = RUNS.any { lift in it.lifts }

    /** The runs of lift [lift] from [a] to [b] on weekday [day] (1 Monday … 7 Sunday): the first and last minute each leaves [a], and the ride. */
    private fun valleyRuns(lift: String, a: String, b: String, day: Int): List<Triple<Int, Int, Int>> = RUNS.mapNotNull { r ->
        val i = r.stops.indexOf(a)
        val j = r.stops.indexOf(b)
        if (lift in r.lifts && day in r.days && i >= 0 && j > i && r.after[i] >= 0 && r.after[j] > r.after[i])
            Triple(r.from + r.after[i], r.to + r.after[i], r.after[j] - r.after[i]) else null
    }

    /** The next run of lift [lift] from [a] to [b] at minute [t] or later on weekday [day]: when it leaves and when it arrives; null after the last. */
    fun valley(lift: String, a: String, b: String, t: Int, day: Int): Pair<Int, Int>? =
        valleyRuns(lift, a, b, day).filter { it.second >= t }.map { (first, _, ride) -> maxOf(t, first).let { it to it + ride } }
            .minWithOrNull(compareBy({ it.first }, { it.second }))

    /** When the last run of lift [lift] of the day leaves [a] for [b]. */
    fun lastValley(lift: String, a: String, b: String, day: Int): Int? = valleyRuns(lift, a, b, day).maxOfOrNull { it.second }

    /**
     * The runs of lift [lift] on weekday [day] that serve its own stations: of a gondola with a middle station, each lift
     * is its own stretch (A1 Mörel – Ried-Mörel, A2 Ried-Mörel – Riederalp West).
     */
    private fun liftRuns(lift: String, day: Int): List<Run> {
        val pairs = EDGES.filter { it.kind == Kind.LIFT && lift in it.groups[0] }.map { it.a to it.b }
        return RUNS.filter { r ->
            lift in r.lifts && day in r.days && pairs.any { (a, b) ->
                val i = r.stops.indexOf(a)
                val j = r.stops.indexOf(b)
                i >= 0 && j > i && r.after[i] >= 0 && r.after[j] > r.after[i]
            }
        }
    }

    /** The next departure of lift [lift] at minute [t] or later on weekday [day], from where its runs begin; null after the last. */
    fun nextValley(lift: String, t: Int, day: Int): Int? = liftRuns(lift, day).filter { it.to >= t }.minOfOrNull { maxOf(t, it.from) }

    /** When lift [lift] runs on weekday [day]: from its first departure to its last, from where its runs begin; null without a timetable. */
    fun valleyHours(lift: String, day: Int): IntRange? =
        liftRuns(lift, day).takeIf { it.isNotEmpty() }?.let { runs -> runs.minOf { it.from }..runs.maxOf { it.to } }

    val EDGES: List<Edge> = MAP.split(";").map { it.trim() }.filter { it.isNotEmpty() }.flatMap { e ->
        val (ids, way, min) = e.split(" ")
        val both = way.contains("<>")
        val (a, b) = way.split(Regex("<>|>"))
        val kind = when {
            ids == "=" -> Kind.TRAIN
            ids.startsWith("~") -> Kind.WALK
            ids[0].isUpperCase() -> Kind.LIFT
            else -> Kind.RUN
        }
        val one = Edge(kind, ids.split("/").map { it.split(",") }, a, b, min.toInt(), if (kind == Kind.WALK) ids.drop(1).toInt() else -1)
        if (both) listOf(one, one.copy(a = b, b = a)) else listOf(one)
    }
    val OUT: Map<String, List<Edge>> = EDGES.groupBy { it.a }

    /**
     * The network as one sees what stands in the way: the runs into and out of each hub joined into one way (not back the
     * way it came), as the widget has them, so that two closed runs on one way down count once. From a hub, its own runs.
     */
    val THROUGH: Map<String, List<Edge>> = run {
        val hubs = listOf("AJ", "HB", "BB", "ZB")   // the hubs of [PLACES], in the widget's order
        val joined = hubs.fold(EDGES) { es, h ->
            es.filter { it.a != h && it.b != h } + es.filter { it.b == h }.flatMap { i ->
                es.filter { o -> o.a == h && o.b != i.a }.map { o -> Edge(i.kind, i.groups + o.groups, i.a, o.b, i.min + o.min) }
            }
        }
        (joined + EDGES.filter { it.a in hubs }).groupBy { it.a }
    }
}
