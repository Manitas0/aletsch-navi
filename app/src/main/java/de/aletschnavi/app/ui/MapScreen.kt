package de.aletschnavi.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.aletschnavi.app.data.OsmData
import de.aletschnavi.app.data.hhmm
import de.aletschnavi.app.map.BaseMap
import de.aletschnavi.app.map.Live
import de.aletschnavi.app.map.MapLift
import de.aletschnavi.app.map.MapPiste
import de.aletschnavi.app.map.Pick
import de.aletschnavi.app.map.Proj
import de.aletschnavi.app.nav.Geo
import de.aletschnavi.app.nav.Network
import de.aletschnavi.app.nav.Plan
import de.aletschnavi.app.nav.Where
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** What the map needs besides the screen state: the ground and the lines of runs and lifts, loaded once. */
class MapAssets(val base: BaseMap, val osm: OsmData)

/**
 * Where the map looks, the middle in metres ([Proj]) and the scale in pixels a metre, and whether it follows you;
 * kept while you switch tabs and when the phone turns.
 */
class MapState(cx: Float = Float.NaN, cy: Float = Float.NaN, scale: Float = Float.NaN, follow: Boolean = false) {
    var cx by mutableFloatStateOf(cx)
    var cy by mutableFloatStateOf(cy)
    var scale by mutableFloatStateOf(scale)
    var follow by mutableStateOf(follow)

    companion object {
        val Saver = listSaver<MapState, Any>(
            save = { listOf(it.cx, it.cy, it.scale, it.follow) },
            restore = { MapState(it[0] as Float, it[1] as Float, it[2] as Float, it[3] as Boolean) },
        )
    }
}

/** The colours of the ground; runs keep the colours of their level, you are the only turquoise. */
private class MapColors(
    val ground: Color, val rock: Color, val forest: Color, val village: Color, val water: Color, val building: Color,
    val stream: Color, val river: Color, val street: Color, val road: Color, val rail: Color,
    val ink: Color, val soft: Color, val halo: Color, val me: Color, val route: Color, val casing: Color,
)

private val LightMap = MapColors(
    ground = Color(0xFFF6F8F9), rock = Color(0xFFE7E9EC), forest = Color(0xFFDCE7DE), village = Color(0xFFECE7E0),
    water = Color(0xFFC6DEF0), building = Color(0xFFC3C8CF), stream = Color(0xFFB9D5EA), river = Color(0xFF9DC2DF),
    street = Color(0xFFD9DDE2), road = Color(0xFFC0C6CD), rail = Color(0xFF6A7581),
    ink = Color(0xFF1C2430), soft = Color(0xFF5B6673), halo = Color(0xFFF6F8F9), me = Color(0xFF0B9FB0),
    route = Color(0xFFF5C400), casing = Color(0x401C2430),
)

private val DarkMap = MapColors(
    ground = Color(0xFF10161D), rock = Color(0xFF1A2129), forest = Color(0xFF16241D), village = Color(0xFF1F262E),
    water = Color(0xFF16324A), building = Color(0xFF2F3843), stream = Color(0xFF1F3B54), river = Color(0xFF2A5375),
    street = Color(0xFF262E38), road = Color(0xFF34404C), rail = Color(0xFF8A949E),
    ink = Color(0xFFE6EBF0), soft = Color(0xFFA9B3BE), halo = Color(0xFF10161D), me = Color(0xFF2CC7D8),
    route = Color(0xFFF5C400), casing = Color(0x80000000),
)

/** The paths of the ground, in metres, built once. */
private class Ground(base: BaseMap) {
    private fun rings(list: List<FloatArray>?) = Path().apply {
        list?.forEach { r ->
            if (r.size < 6) return@forEach
            moveTo(r[0], r[1])
            var i = 2
            while (i + 1 < r.size) { lineTo(r[i], r[i + 1]); i += 2 }
            close()
        }
    }
    private fun lines(list: List<FloatArray>?) = Path().apply { list?.forEach { addLine(it) } }

    val forest = rings(base.areas["forest"])
    val rock = rings(base.areas["rock"])
    val water = rings(base.areas["water"])
    val village = rings(base.areas["village"])
    val building = rings(base.areas["building"])
    val stream = lines(base.lines["stream"])
    val river = lines(base.lines["river"])
    val street = lines(base.lines["street"])
    val road = lines(base.lines["road"])
    val rail = lines(base.lines["rail"])
}

private fun Path.addLine(xy: FloatArray) {
    if (xy.size < 4) return
    moveTo(xy[0], xy[1])
    var i = 2
    while (i + 1 < xy.size) { lineTo(xy[i], xy[i + 1]); i += 2 }
}

/** Smallest and largest scale in dp a metre: the whole area on a phone, and about a lift station filling it. */
private const val MIN_DP_PER_M = 0.02f
private const val MAX_DP_PER_M = 2.5f
private const val FOOD_DP_PER_M = 0.3f

/** "Auf Piste 56 Richtung Bettmeralp": where you are, in a few words. */
fun whereText(ui: Ui): String = when (val w = ui.where) {
    is Where.AtPlace -> if (w.meters <= 150) "Bei ${w.place.name}" else "${Geo.meters(w.meters.toDouble())} von ${w.place.name}"
    is Where.OnPiste -> "Auf Piste ${w.ref} Richtung ${Network.name(w.edge.b)}"
    is Where.OnLift -> "Im Lift ${w.code} Richtung ${Network.name(w.edge.b)}"
    is Where.Far -> "${String.format(java.util.Locale.GERMANY, "%.0f", w.km)} km vom Skigebiet entfernt"
    null -> when {
        !ui.locationOn -> "Standort ist am Handy ausgeschaltet"
        ui.location != null && ui.accuracy != null -> "Standort nur ungefähr (± ${Geo.meters(ui.accuracy.toDouble())})"
        else -> "Suche GPS …"
    }
}

/**
 * The map: the ground of OpenStreetMap, the runs and lifts in the state of the report (closed ones pale and dashed),
 * the route, the places to eat and where you are, live. Drag, pinch or double tap to move and zoom; tap a lift, run,
 * station or restaurant for what it is.
 */
@Composable
fun MapScreen(
    ui: Ui, map: MapAssets?, act: UiActions, askGps: () -> Unit, showNavi: () -> Unit,
    state: MapState = rememberSaveable(saver = MapState.Saver) { MapState() }, startPick: Pick? = null,
) {
    if (map == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val c = if (dark) DarkMap else LightMap
    val trail = LocalTrail.current
    val ground = remember(map) { Ground(map.base) }
    val status = ui.snapshot?.status
    val pistes = remember(map, status) { Live.pistes(map.osm, status) }
    val lifts = remember(map, status, ui.now) { Live.lifts(map.osm, status, ui.now) }
    // The route: solid where it follows runs, lifts and the railway, dashed on foot.
    val route = remember(ui.plan, pistes) {
        (ui.plan as? Plan.Route)?.let { r ->
            val lines = Live.route(r, map.osm, pistes, map.base.lines["rail"] ?: emptyList())
            Path().apply { lines.filter { !it.dashed }.forEach { addLine(it.xy) } } to Path().apply { lines.filter { it.dashed }.forEach { addLine(it.xy) } }
        }
    }
    val stops = remember(ui.plan) { (ui.plan as? Plan.Route)?.let { Live.stops(it) } ?: emptyList() }
    // The runs by colour and state, each one path; the longest line of each number carries its label.
    val pisteLayers = remember(pistes, trail) {
        pistes.groupBy { (LevelColorsPlain.of(it.level, trail) ?: Color.Unspecified) to it.open }
            .map { (k, list) -> Triple(k.first, k.second, Path().apply { list.forEach { addLine(it.xy) } }) }
    }
    val pisteLabels = remember(pistes) {
        pistes.filter { it.known }.groupBy { it.ref }.values.map { same -> same.maxBy { lineLength(it.xy) } }
    }
    val density = LocalDensity.current.density
    var area by remember { mutableStateOf(IntSize.Zero) }
    var cx by state::cx
    var cy by state::cy
    var scale by state::scale
    var follow by state::follow
    var picked by remember { mutableStateOf(startPick) }
    val scope = rememberCoroutineScope()
    var anim by remember { mutableStateOf<Job?>(null) }
    // Out at most to the whole map: beyond it there is no ground.
    val minScale = map.base.box.let { b ->
        if (area.width == 0) MIN_DP_PER_M * density else max(MIN_DP_PER_M * density, min(area.width / (b[2] - b[0]), area.height / (b[3] - b[1])))
    }
    val maxScale = MAX_DP_PER_M * density
    // The gestures are set up once; they read the limits as they are now.
    val minNow by rememberUpdatedState(minScale)
    val here = ui.location
    val me = here?.let { Proj.x(it) to Proj.y(it) }

    fun keep(x: Float, y: Float, s: Float) {
        val b = map.base.box
        cx = x.coerceIn(b[0], b[2]); cy = y.coerceIn(b[1], b[3]); scale = s.coerceIn(minNow, maxScale)
    }
    fun glide(x: Float, y: Float, s: Float) {
        anim?.cancel()
        val x0 = cx; val y0 = cy; val s0 = scale
        anim = scope.launch {
            animate(0f, 1f, animationSpec = tween(450, easing = FastOutSlowInEasing)) { t, _ ->
                keep(x0 + (x - x0) * t, y0 + (y - y0) * t, s0 + (s - s0) * t)
            }
        }
    }
    // At first the whole ski area: all runs and lifts, with a margin.
    LaunchedEffect(area, map) {
        if (area.width > 0 && cx.isNaN()) {
            val xs = pistes.flatMap { p -> (p.xy.indices step 2).map { p.xy[it] } } + lifts.flatMap { listOf(it.ax, it.bx) }
            val ys = pistes.flatMap { p -> (p.xy.indices step 2).map { p.xy[it + 1] } } + lifts.flatMap { listOf(it.ay, it.by) }
            if (xs.isEmpty()) return@LaunchedEffect
            val pad = 24 * density
            val s = min((area.width - 2 * pad) / (xs.max() - xs.min()), (area.height - 2 * pad) / (ys.max() - ys.min()))
            keep((xs.min() + xs.max()) / 2, (ys.min() + ys.max()) / 2, s)
        }
    }
    // Following you: each new position moves the map with you.
    LaunchedEffect(follow, here) {
        if (follow && me != null && !cx.isNaN()) glide(me.first, me.second, max(scale, 0.5f * density))
    }
    BackHandler(enabled = picked != null) { picked = null }

    val foodsNow by rememberUpdatedState(ui.foods)
    val pickLifts by rememberUpdatedState(lifts)
    val pickPistes by rememberUpdatedState(pistes)
    val meNow by rememberUpdatedState(me)
    // One measurer for each colour and for the halos: a measurer's cache keys on the layout only and could hand back
    // a text painted in another colour.
    val resolver = LocalFontFamilyResolver.current
    val dens = LocalDensity.current
    val dir = LocalLayoutDirection.current
    val measurers = remember(resolver, dens, dir) { HashMap<Pair<Color, Boolean>, TextMeasurer>() }
    fun measure(text: String, style: TextStyle, color: Color, halo: Boolean = false): TextLayoutResult =
        measurers.getOrPut(color to halo) { TextMeasurer(resolver, dens, dir, 192) }.measure(
            text, style.copy(color = color, drawStyle = if (halo) Stroke(width = 3f * dens.density, join = StrokeJoin.Round) else Fill),
        )
    val labelStyle = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp)
    val stationStyle = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp)
    val peakStyle = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp)
    val badgeStyle = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, color = Color.White)
    val fork = rememberVectorPainter(AppIcons.Restaurant)

    Box(Modifier.fillMaxSize()) {
        Canvas(
            Modifier.fillMaxSize()
                .onSizeChanged { area = it }
                .pointerInput(Unit) {
                    detectTransformGestures { centroid, pan, zoom, _ ->
                        if (cx.isNaN()) return@detectTransformGestures
                        anim?.cancel()
                        if (pan.getDistance() > 2f) follow = false
                        val s1 = (scale * zoom).coerceIn(minNow, maxScale)
                        // The point under the fingers stays under them; the pan moves the map.
                        val wx = cx + (centroid.x - this.size.width / 2f) / scale
                        val wy = cy + (centroid.y - this.size.height / 2f) / scale
                        keep(wx - (centroid.x - this.size.width / 2f) / s1 - pan.x / s1, wy - (centroid.y - this.size.height / 2f) / s1 - pan.y / s1, s1)
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onDoubleTap = { p ->
                            if (cx.isNaN()) return@detectTapGestures
                            follow = false
                            val s1 = (scale * 2).coerceIn(minNow, maxScale)
                            val wx = cx + (p.x - this.size.width / 2f) / scale
                            val wy = cy + (p.y - this.size.height / 2f) / scale
                            glide(wx - (p.x - this.size.width / 2f) / s1, wy - (p.y - this.size.height / 2f) / s1, s1)
                        },
                        onTap = { p ->
                            if (cx.isNaN()) return@detectTapGestures
                            val x = cx + (p.x - this.size.width / 2f) / scale
                            val y = cy + (p.y - this.size.height / 2f) / scale
                            // Places to eat count only where the map shows them.
                            val foods = if (scale / density >= FOOD_DP_PER_M) foodsNow else emptyList()
                            picked = Live.pick(x, y, 22.dp.toPx() / scale, meNow, foods, pickLifts, pickPistes)
                        },
                    )
                }
                .semantics { contentDescription = "Karte der Aletsch Arena" },
        ) {
            drawRect(c.ground)
            if (cx.isNaN()) return@Canvas
            val s = scale
            val dpm = s / density
            fun line(w: Float, dash: Float? = null) = Stroke(
                width = w * density / s, cap = StrokeCap.Round, join = StrokeJoin.Round,
                pathEffect = dash?.let { PathEffect.dashPathEffect(floatArrayOf(it * density / s, it * density / s)) },
            )
            withTransform({
                translate(size.width / 2f - cx * s, size.height / 2f - cy * s)
                scale(s, s, pivot = Offset.Zero)
            }) {
                drawPath(ground.rock, c.rock)
                drawPath(ground.forest, c.forest)
                drawPath(ground.village, c.village)
                drawPath(ground.water, c.water)
                if (dpm >= 0.35f) drawPath(ground.building, c.building)
                if (dpm >= 0.12f) drawPath(ground.stream, c.stream, style = line(1f))
                drawPath(ground.river, c.river, style = line(2.5f))
                if (dpm >= 0.2f) drawPath(ground.street, c.street, style = line(2f))
                drawPath(ground.road, c.road, style = line(2.5f))
                drawPath(ground.rail, c.rail, style = line(3f))
                drawPath(ground.rail, c.ground, style = line(1.2f, dash = 5f))
                route?.let { (solid, dashed) ->
                    drawPath(solid, c.casing, style = line(14f))
                    drawPath(solid, c.route, style = line(11f))
                    drawPath(dashed, c.route, style = line(7f, dash = 7f))
                }
                // Closed runs pale and dashed under the open ones; open runs with a light edge, so they read on forest.
                pisteLayers.filter { !it.second }.forEach { (color, _, path) ->
                    drawPath(path, (if (color == Color.Unspecified) c.soft else color).copy(alpha = 0.4f), style = line(2.5f, dash = 3.5f))
                }
                pisteLayers.filter { it.second }.forEach { (color, _, path) -> drawPath(path, c.halo, style = line(5.5f)) }
                pisteLayers.filter { it.second }.forEach { (color, _, path) ->
                    drawPath(path, if (color == Color.Unspecified) c.soft else color, style = line(3.2f))
                }
                (picked as? Pick.OfPiste)?.piste?.let { p ->
                    drawPath(Path().apply { addLine(p.xy) }, LevelColorsPlain.of(p.level, trail) ?: c.soft, style = line(7f))
                }
                lifts.sortedBy { it.open }.forEach { l -> drawLift(l, c, density, s, selected = (picked as? Pick.OfLift)?.lift?.code == l.code) }
            }
            fun sx(x: Float) = size.width / 2f + (x - cx) * s
            fun sy(y: Float) = size.height / 2f + (y - cy) * s
            val taken = ArrayList<Rect>()
            fun free(r: Rect): Boolean {
                if (r.right < 0 || r.left > size.width || r.bottom < 0 || r.top > size.height) return false
                val grown = r.inflate(2 * density)
                if (taken.any { it.overlaps(grown) }) return false
                taken += r
                return true
            }
            // Stations: a white dot; the stops of the route in yellow.
            Network.PLACES.forEach { p ->
                val q = p.points.first()
                drawCircle(c.halo, 4.5f * density, Offset(sx(Proj.x(q)), sy(Proj.y(q))))
                drawCircle(c.ink, 4.5f * density, Offset(sx(Proj.x(q)), sy(Proj.y(q))), style = Stroke(1.5f * density))
            }
            stops.forEach { (_, p) ->
                drawCircle(c.route, 6f * density, Offset(sx(p.first), sy(p.second)))
                drawCircle(c.ink, 6f * density, Offset(sx(p.first), sy(p.second)), style = Stroke(1.5f * density))
            }
            // Names, most important first, none over another.
            fun label(text: String, style: TextStyle, x: Float, y: Float, color: Color, right: Boolean = true) {
                val t = measure(text, style, color)
                val left = if (right) x + 7 * density else x - t.size.width / 2f
                val top = y - t.size.height / 2f
                if (!free(Rect(left, top, left + t.size.width, top + t.size.height))) return
                drawText(measure(text, style, c.halo, halo = true), color = c.halo, topLeft = Offset(left, top))
                drawText(t, color = color, topLeft = Offset(left, top))
            }
            // You come first: nothing is written over the dot (it is drawn last, on top of all).
            val meAt = me?.let { Offset(sx(it.first), sy(it.second)) }
            meAt?.let { o -> taken += Rect(o.x - 10 * density, o.y - 10 * density, o.x + 10 * density, o.y + 10 * density) }
            // The stops of the route, then the main stations, then the places to eat where there is room, then the other stations.
            val named = stops.map { it.first }.toSet()
            stops.distinctBy { it.first }.forEach { (key, p) -> label(Network.name(key), stationStyle, sx(p.first), sy(p.second), c.ink) }
            Network.PLACES.filter { it.key in MAIN && it.key !in named }.forEach { p -> val q = p.points.first(); label(p.name, stationStyle, sx(Proj.x(q)), sy(Proj.y(q)), c.ink) }
            if (dpm >= FOOD_DP_PER_M) ui.foods.forEach { f ->
                val o = Offset(sx(Proj.x(f.lon)), sy(Proj.y(f.lat)))
                val r = 9f * density
                if (!free(Rect(o.x - r, o.y - r, o.x + r, o.y + r))) return@forEach
                drawCircle(c.halo, r, o)
                drawCircle(c.ink, r, o, style = Stroke(1.2f * density))
                val ic = 11f * density
                translate(o.x - ic / 2, o.y - ic / 2) { with(fork) { draw(Size(ic, ic), colorFilter = ColorFilter.tint(c.ink)) } }
            }
            if (dpm >= 0.06f) Network.PLACES.filter { it.key !in MAIN && it.key !in named }.forEach { p ->
                val q = p.points.first(); label(p.name, stationStyle, sx(Proj.x(q)), sy(Proj.y(q)), c.ink)
            }
            map.base.labels.filter { it.kind == "village" && Network.PLACES.none { p -> p.name == it.text } }
                .forEach { label(it.text, labelStyle, sx(it.x), sy(it.y), c.ink, right = false) }
            if (dpm >= 0.05f) map.base.labels.filter { it.kind == "peak" }.forEach { pk ->
                val o = Offset(sx(pk.x), sy(pk.y))
                drawPath(Path().apply {
                    moveTo(o.x, o.y - 4 * density); lineTo(o.x + 4 * density, o.y + 3 * density); lineTo(o.x - 4 * density, o.y + 3 * density); close()
                }, c.soft)
                label(pk.text + (pk.ele?.let { " $it" } ?: ""), peakStyle, o.x, o.y, c.soft)
            }
            if (dpm >= 0.08f) map.base.labels.filter { it.kind == "hamlet" }.forEach { label(it.text, peakStyle, sx(it.x), sy(it.y), c.soft, right = false) }
            // Lift codes on their line, and run numbers in the colour of their level, when there is room.
            lifts.forEach { l ->
                val ax = sx(l.ax); val ay = sy(l.ay); val bx = sx(l.bx); val by = sy(l.by)
                if (hypot(bx - ax, by - ay) < 56 * density) return@forEach
                val fill = if (l.open) c.ink else c.soft
                badge(measure(l.code, badgeStyle, inkOn(fill)), inkOn(fill), (ax + bx) / 2, (ay + by) / 2, fill, ::free, density, rounded = true)
            }
            if (dpm >= 0.12f) pisteLabels.forEach { p ->
                val (x, y) = middleOf(p.xy)
                val color = (LevelColorsPlain.of(p.level, trail) ?: c.soft).let { if (p.open) it else it.copy(alpha = 0.55f) }
                badge(measure(p.ref, badgeStyle, inkOn(color)), inkOn(color), sx(x), sy(y), color, ::free, density, rounded = false)
            }
            // You: how exact the position is, where you head, and the dot.
            meAt?.let { o ->
                ui.accuracy?.let { a ->
                    val r = a * s
                    if (r > 12 * density) {
                        drawCircle(c.me.copy(alpha = 0.12f), r, o)
                        drawCircle(c.me.copy(alpha = 0.4f), r, o, style = Stroke(1f * density))
                    }
                }
                ui.motion?.takeIf { it.speed >= 1.0 }?.let { m -> drawHeading(o, m.bearing, c.me, density) }
                drawCircle(Color.White, 9.5f * density, o)
                drawCircle(c.me, 6.5f * density, o)
            }
        }

        // Above the map: the route in short, and where you are.
        Column(Modifier.padding(12.dp).widthIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ui.goalSpot?.let { goal -> RouteChip(ui, goal.name, showNavi) }
            if (ui.gpsAllowed) MapChip {
                Box(Modifier.size(10.dp).background(c.me, CircleShape))
                Spacer(Modifier.width(8.dp))
                Text(whereText(ui), style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        // Below: what was tapped, or the legend; to the right the buttons.
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                if (picked == null) Legend(c, trail.blue, Modifier.weight(1f)) else Spacer(Modifier.weight(1f))
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SmallFloatingActionButton(onClick = { if (!cx.isNaN()) glide(cx, cy, scale * 2) }, containerColor = MaterialTheme.colorScheme.surface) {
                        Icon(Icons.Default.Add, contentDescription = "Vergrössern")
                    }
                    SmallFloatingActionButton(onClick = { if (!cx.isNaN()) glide(cx, cy, scale / 2) }, containerColor = MaterialTheme.colorScheme.surface) {
                        Icon(AppIcons.Minus, contentDescription = "Verkleinern")
                    }
                    SmallFloatingActionButton(
                        onClick = {
                            when {
                                !ui.gpsAllowed -> askGps()
                                else -> {
                                    follow = true
                                    if (me != null && !cx.isNaN()) glide(me.first, me.second, max(scale, 0.5f * density))
                                }
                            }
                        },
                        containerColor = if (follow) c.me else MaterialTheme.colorScheme.surface,
                        contentColor = if (follow) Color.White else MaterialTheme.colorScheme.onSurface,
                    ) { Icon(AppIcons.MyLocation, contentDescription = if (follow) "Folgt deinem Standort" else "Mein Standort") }
                }
            }
            picked?.let { p ->
                Spacer(Modifier.height(8.dp))
                PickCard(p, ui, act, onClose = { picked = null })
            }
        }
    }
}

/** The stations named even on the whole map. */
private val MAIN = setOf("RA", "BA", "FA", "BH", "EH", "MF", "FI", "MO", "BT")

/** Dark ink on light fills, white on dark ones. */
private fun inkOn(fill: Color) = if (fill.copy(alpha = 1f).luminance() > 0.35f) Color(0xFF10161D) else Color.White

/** A plain colour for a level, outside of composition. */
private object LevelColorsPlain {
    fun of(level: String?, t: Trail): Color? = when (level) {
        "blau" -> t.blue
        "rot" -> t.red
        "schwarz" -> t.black
        "Skiroute" -> t.route
        else -> null
    }
}

private fun lineLength(xy: FloatArray): Float {
    var d = 0f
    var i = 0
    while (i + 3 < xy.size) { d += hypot(xy[i + 2] - xy[i], xy[i + 3] - xy[i + 1]); i += 2 }
    return d
}

/** The point halfway along a line. */
private fun middleOf(xy: FloatArray): Pair<Float, Float> {
    val half = lineLength(xy) / 2
    var d = 0f
    var i = 0
    while (i + 3 < xy.size) {
        val seg = hypot(xy[i + 2] - xy[i], xy[i + 3] - xy[i + 1])
        if (d + seg >= half && seg > 0) {
            val t = (half - d) / seg
            return (xy[i] + t * (xy[i + 2] - xy[i])) to (xy[i + 1] + t * (xy[i + 3] - xy[i + 1]))
        }
        d += seg
        i += 2
    }
    return xy[0] to xy[1]
}

/** A lift: a line with a bar at each station; closed ones pale and dashed. In metres, inside the map's transform. */
private fun DrawScope.drawLift(l: MapLift, c: MapColors, density: Float, s: Float, selected: Boolean) {
    val color = if (l.open) c.ink else c.soft.copy(alpha = 0.55f)
    val w = (if (selected) 4f else 2f) * density / s
    val a = Offset(l.ax, l.ay)
    val b = Offset(l.bx, l.by)
    val len = hypot(l.bx - l.ax, l.by - l.ay)
    if (len == 0f) return
    val nx = -(l.by - l.ay) / len * 4f * density / s
    val ny = (l.bx - l.ax) / len * 4f * density / s
    drawLine(c.halo, a, b, strokeWidth = w + 3f * density / s, cap = StrokeCap.Round)
    drawLine(
        color, a, b, strokeWidth = w, cap = StrokeCap.Round,
        pathEffect = if (l.open) null else PathEffect.dashPathEffect(floatArrayOf(4f * density / s, 3f * density / s)),
    )
    for (p in listOf(a, b)) drawLine(color, Offset(p.x - nx, p.y - ny), Offset(p.x + nx, p.y + ny), strokeWidth = 2f * density / s, cap = StrokeCap.Round)
}

/** Where you head: a soft cone in your direction. */
private fun DrawScope.drawHeading(o: Offset, bearing: Double, color: Color, density: Float) {
    val r = 36f * density
    val a = (bearing - 90) * PI / 180   // 0° is north, up on the screen
    val wedge = Path().apply {
        moveTo(o.x, o.y)
        lineTo(o.x + r * cos(a - 0.45).toFloat(), o.y + r * sin(a - 0.45).toFloat())
        lineTo(o.x + r * cos(a + 0.45).toFloat(), o.y + r * sin(a + 0.45).toFloat())
        close()
    }
    drawPath(wedge, Brush.radialGradient(listOf(color.copy(alpha = 0.5f), color.copy(alpha = 0f)), center = o, radius = r))
}

/** A small label on a line: a lift code in a rounded box, a run number in a disc of its colour. */
private fun DrawScope.badge(t: TextLayoutResult, ink: Color, x: Float, y: Float, fill: Color, free: (Rect) -> Boolean, density: Float, rounded: Boolean) {
    val w = max(t.size.width + 8 * density, 18 * density)
    val h = 18 * density
    val r = Rect(x - w / 2, y - h / 2, x + w / 2, y + h / 2)
    if (!free(r)) return
    drawRoundRect(fill, r.topLeft, r.size, androidx.compose.ui.geometry.CornerRadius(if (rounded) 5 * density else h / 2))
    drawText(t, color = ink, topLeft = Offset(x - t.size.width / 2f, y - t.size.height / 2f))
}

@Composable
private fun MapChip(onClick: (() -> Unit)? = null, content: @Composable RowScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.shadow(2.dp, RoundedCornerShape(14.dp)).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) { content() }
    }
}

/** The route in one line: where to, when you arrive, whether it works. A tap opens the Navi. */
@Composable
private fun RouteChip(ui: Ui, goal: String, showNavi: () -> Unit) {
    val v = verdictOf(ui)
    MapChip(onClick = showNavi) {
        Icon(AppIcons.Flag, null, Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f, fill = false)) {
            Text("Nach $goal", style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                when {
                    ui.startKey == null -> "Wähle den Start in der Navi"
                    v == null -> "Warte auf den Bericht"
                    v.time != null -> "Ankunft ${hhmm(v.time)}, ${v.pill}"
                    else -> v.pill
                },
                style = MaterialTheme.typography.bodySmall.merge(Tabular), color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** What the lines mean: open runs solid, closed ones pale and dashed; and whose map it is. */
@Composable
private fun Legend(c: MapColors, blue: Color, modifier: Modifier) {
    Column(modifier) {
        Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)) {
            Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Canvas(Modifier.size(22.dp, 10.dp)) { drawLine(blue, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 3.dp.toPx(), StrokeCap.Round) }
                Text(" offen   ", style = MaterialTheme.typography.labelMedium)
                Canvas(Modifier.size(22.dp, 10.dp)) {
                    drawLine(
                        blue.copy(alpha = 0.4f), Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 2.5.dp.toPx(), StrokeCap.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.5.dp.toPx(), 3.5.dp.toPx())),
                    )
                }
                Text(" zu", style = MaterialTheme.typography.labelMedium)
            }
        }
        Text(
            "© OpenStreetMap-Mitwirkende", Modifier.padding(start = 4.dp, top = 4.dp),
            style = MaterialTheme.typography.labelSmall, color = c.soft,
        )
    }
}

/** What a tap found: a lift with its hours, a run with its state, a station or restaurant to go to, or yourself. */
@Composable
private fun PickCard(p: Pick, ui: Ui, act: UiActions, onClose: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth().shadow(4.dp, RoundedCornerShape(20.dp)),
    ) {
        Column(Modifier.padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 12.dp)) {
            val trail = LocalTrail.current
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    when (p) {
                        is Pick.OfLift -> "Lift ${p.lift.code}"
                        is Pick.OfPiste -> "Piste ${p.piste.ref}"
                        is Pick.OfPlace -> p.place.name
                        is Pick.OfFood -> p.food.label
                        Pick.OfMe -> "Du"
                    },
                    Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                IconButton(onClick = onClose) { Icon(Icons.Default.Close, contentDescription = "Schliessen") }
            }
            Column(Modifier.padding(end = 12.dp)) {
                when (p) {
                    is Pick.OfLift -> {
                        Text(liftName(p.lift.name), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        val l = p.lift.lift
                        val (text, on) = when {
                            l == null -> "Nicht im Bericht" to false
                            !l.open -> "Heute zu" to false
                            l.timetable -> "Offen, Fahrplan prüfen" to true
                            l.openAt(ui.now) -> "Offen bis ${hhmm(l.span!!.last)}" to true
                            ui.now < l.span!!.first -> "Öffnet ${hhmm(l.span!!.first)}" to false
                            else -> "Für heute zu" to false
                        }
                        Text(text, style = MaterialTheme.typography.titleSmall, color = if (on) trail.open else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    is Pick.OfPiste -> {
                        p.piste.name?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        val state = when {
                            !p.piste.known -> "Nicht im Bericht"
                            p.piste.open -> "Offen" + (p.piste.level?.let { ", $it" } ?: "")
                            else -> "Zu" + (p.piste.level?.let { ", $it" } ?: "")
                        }
                        Text(state, style = MaterialTheme.typography.titleSmall, color = if (p.piste.open && p.piste.known) trail.open else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    is Pick.OfPlace -> GoButtons(act, p.place.key, food = false)
                    is Pick.OfFood -> {
                        Text(foodMeta(p.food), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        foodNow(p.food, ui.day, ui.now)?.let { (text, open) ->
                            Text(
                                when { open -> "Offen $text"; text == "zu" -> "Jetzt zu"; else -> "Öffnet " + text.removePrefix("ab ") },
                                style = MaterialTheme.typography.titleSmall, color = if (open) trail.open else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        GoButtons(act, p.food.key, food = true)
                    }
                    Pick.OfMe -> {
                        Text(whereText(ui), style = MaterialTheme.typography.bodyLarge)
                        ui.accuracy?.let { Text("Genau auf ± ${Geo.meters(it.toDouble())}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
            }
        }
    }
}

/** Go there, start there, or, for a restaurant, stop there on the way. */
@Composable
private fun GoButtons(act: UiActions, key: String, food: Boolean) {
    Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalButton(onClick = { act.update { it.copy(goal = key) } }) { Text("Hierhin") }
        if (food) OutlinedButton(onClick = { act.update { it.copy(via = key, viaStay = if (it.viaStay == 0) 60 else it.viaStay) } }) { Text("Einkehren") }
        else OutlinedButton(onClick = { act.update { it.copy(start = key) } }) { Text("Von hier") }
    }
}
