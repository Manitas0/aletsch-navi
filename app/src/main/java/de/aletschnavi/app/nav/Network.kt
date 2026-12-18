package de.aletschnavi.app.nav

/** A point on the earth. */
data class LatLon(val lat: Double, val lon: Double)

/** A place of the ski area: a station or a meeting point of runs, with other names and its GPS points (swisstopo, OpenStreetMap). */
data class Place(val key: String, val names: List<String>, val points: List<LatLon>) {
    val name: String get() = names.first()
}

enum class Kind { LIFT, RUN, WALK, TRAIN }

/**
 * A way from place [a] to place [b] that takes about [min] minutes (with the wait).
 * A lift: [groups] holds its codes. A run: 1 open piste of each group is needed, the groups follow each other.
 * A walk: [walk] is its number in [Network.WALKS].
 */
data class Edge(val kind: Kind, val groups: List<List<String>>, val a: String, val b: String, val min: Int, val walk: Int = -1)

/**
 * The ski area as a network, read from the official piste map 2026/27 and checked against OpenStreetMap.
 * "a<>b" goes both ways, "a>b" one way. "~n" is winter walk n, "=" the train in the valley.
 */
object Network {
    private fun p(vararg c: Double) = c.toList().chunked(2).map { LatLon(it[0], it[1]) }

    val PLACES: List<Place> = listOf(
        Place("RA", listOf("Riederalp", "Riederalp Mitte", "Riederalp West"), p(46.37788, 8.03329, 46.37598, 8.02600, 46.38121, 8.03970, 46.38018, 8.03533, 46.37521, 8.02402, 46.37766, 8.02694, 46.38203, 8.04182)),
        Place("RF", listOf("Riederfurka"), p(46.37477, 8.01555)),
        Place("HF", listOf("Hohfluh"), p(46.38613, 8.02784)),
        Place("MF", listOf("Moosfluh"), p(46.39584, 8.04827)),
        Place("BS", listOf("Blausee"), p(46.38970, 8.04429, 46.39081, 8.04550)),
        Place("SO", listOf("Scheene Bodu", "Golmenegg", "Zenischbrunnu"), p(46.38729, 8.05066, 46.38824, 8.05117, 46.38715, 8.05349)),
        Place("BA", listOf("Bettmeralp"), p(46.38620, 8.05803, 46.38724, 8.05779, 46.39226, 8.06436, 46.39134, 8.06700, 46.39174, 8.06764, 46.38950, 8.06122, 46.39159, 8.06613, 46.38953, 8.05804)),
        Place("BE", listOf("Bettmersee", "Läger"), p(46.39236, 8.05784, 46.39086, 8.05562, 46.39392, 8.06069)),
        Place("AM", listOf("Alpmatten"), p(46.38919, 8.06453)),
        Place("BH", listOf("Bettmerhorn"), p(46.41036, 8.07714)),
        Place("SB", listOf("Schönbiel", "Salzgäb"), p(46.40369, 8.07920)),
        Place("BI", listOf("Bättmerhitta"), p(46.39967, 8.08084)),
        Place("WB", listOf("Wurzenbord"), p(46.39691, 8.07891)),
        Place("LU", listOf("Laxeralp unten", "Laxeralp 1"), p(46.40645, 8.10146)),
        Place("LX", listOf("Laxeralp", "Laxeralp 2"), p(46.40495, 8.09565, 46.40523, 8.09622)),
        Place("LO", listOf("Laxeralp oben"), p(46.40885, 8.09253)),
        Place("FA", listOf("Fiescheralp", "Kühboden", "Schlittelpiste"), p(46.41331, 8.10349, 46.41307, 8.10314, 46.41362, 8.10298, 46.41685, 8.10579, 46.41225, 8.10382)),
        Place("EH", listOf("Eggishorn"), p(46.42706, 8.09343)),
        Place("FL", listOf("Flesch"), p(46.42135, 8.09033)),
        Place("TA", listOf("Talegga"), p(46.42380, 8.09921)),
        Place("HM", listOf("Heimatt"), p(46.41544, 8.11922)),
        Place("FI", listOf("Fiesch"), p(46.40605, 8.13384, 46.40194, 8.13430)),
        Place("LA", listOf("Lax"), p(46.38852, 8.11705)),
        Place("MO", listOf("Mörel", "Mörel-Filet"), p(46.35675, 8.04586, 46.35627, 8.04575, 46.35557, 8.04418)),
        Place("GR", listOf("Greich"), p(46.36714, 8.03967)),
        Place("RM", listOf("Ried-Mörel"), p(46.36020, 8.03462)),
        Place("BT", listOf("Betten Talstation", "Bettmeralp Talstation"), p(46.37136, 8.07673)),
        Place("BD", listOf("Betten Dorf", "Betten"), p(46.37508, 8.06814, 46.37532, 8.06790)),
    )
    val BY_KEY: Map<String, Place> = PLACES.associateBy { it.key }
    fun name(key: String): String = BY_KEY[key]?.name ?: key

    const val MAP = "A1 MO<>RM 8; A2 RM<>RA 8; A3 MO<>RA 12; A3 MO<>GR 6; A3 GR<>RA 7; B RA>RF 8; C RA>HF 8; E RA<>BS 6; E BS<>MF 5; E RA<>MF 10; " +
        "I1 BA>BS 8; I1 BA>SO 5; F RA>SO 6; J1,J2 BA>BE 5; Q BA<>AM 3; L1,L2 AM>BA 5; H1 BT<>BD 6; H2 BD<>BA 8; H3 BT<>BA 10; M BA<>BH 12; N BA>SB 8; O BA>WB 8; " +
        "S1 LU>LX 5; S2 LX>LO 6; R1 FI<>FA 10; U FA>FL 8; X FA<>EH 8; Z FA>TA 8; W HM>FA 8; " +
        "1a,1b,2,3a,3b,4a,4b,4c RF>RA 8; 6a,6b,7,8a,8b,9,10 HF>RA 8; 11,11a HF>BS 6; 12a MF>BS 5; 12a MF>RA 10; 12,12b,12c,12d,12e,13,14,16,17,18 BS>RA 8; " +
        "15,41,41a,41b BS>BA 6; 18,18a,12e SO>RA 4; 41,41b SO>BA 4; 42,42a,42b,42c,43,43a,43b,43c BE>BA 3; 44 BA>AM 2; 21,22/53,54 MF>BA 12; " +
        "45a,45b,52,52a,53,54,55,55a,55b,56,60,60a BH>BA 10; 57,57b/71,71b BH>FA 15; 58,59,61/48 BH>LX 12; 45a,45b,46,46a,47,47b,51 SB>BA 6; 48 SB>LX 6; " +
        "47a SB>BI 3; 48 BI>LX 4; 48a/47 LO>BA 9; 48a LO>BI 4; 76 LO>LX 3; 71b,76a,93 LO>FA 6; 77,92 FA>LU 5; 49,50,51 WB>BA 6; " +
        "70,70a EH>FL 8; 71,72,73,74,90 FL>FA 8; 74,74a,74b,75,84,84a,86 TA>FA 8; 83a,83b,83c TA>HM 20; 78,82,85 FA>HM 8; 80 HM>FI 20; 79 FA>LA 30; 83,83a EH>HM 25; " +
        "~0 RA<>BA 35; ~1 SO<>RA 20; ~2 SO<>BA 20; ~3 BA<>BI 45; ~4 FA<>BI 40; ~5 MF<>HF 60; ~6 HF<>RF 30; " +
        "= MO<>BT 20; = MO<>LA 30; = MO<>FI 35; = BT<>LA 25; = BT<>FI 30; = LA<>FI 20"

    /** Winter walks, by the start of their name on the status page. */
    val WALKS = listOf("Riederalp – Bettmeralp", "Scheene Bodu – Riederalp", "Scheene Bodu – Bettmeralp", "Bettmeralp – Bättmerhitta", "Fiescheralp – Bättmerhitta", "Moosfluh – Hohfluh", "Hohfluh – Riederfurka")

    /** Walks count from 8:00 to 17:30, the valley train from 6:00 to 23:00, runs from 9:00 to 17:00 (the page sets them open at 9:00). */
    val WALK_HOURS = 480..1050
    val TRAIN_HOURS = 360..1380
    val RUN_HOURS = 540..1020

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
}
