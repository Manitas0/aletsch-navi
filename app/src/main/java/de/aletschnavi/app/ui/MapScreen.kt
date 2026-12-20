package de.aletschnavi.app.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.ButtonDefaults
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.activity.compose.BackHandler
import android.content.Context
import androidx.core.content.edit
import androidx.compose.foundation.border
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.IntOffset
import de.aletschnavi.app.map.Danger
import de.aletschnavi.app.map.Freeride
import de.aletschnavi.app.map.FreerideResult
import de.aletschnavi.app.map.FreerideTap
import de.aletschnavi.app.map.freerideTap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.graphics.ImageBitmap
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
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
import de.aletschnavi.app.data.SkiData
import de.aletschnavi.app.map.xyOf
import de.aletschnavi.app.data.hhmm
import de.aletschnavi.app.map.BaseMap
import de.aletschnavi.app.map.Live
import de.aletschnavi.app.map.MapLift
import de.aletschnavi.app.map.MapPiste
import de.aletschnavi.app.map.Pick
import de.aletschnavi.app.map.Proj
import de.aletschnavi.app.map.Layers
import de.aletschnavi.app.map.Terrain
import de.aletschnavi.app.map.Zone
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

/**
 * What the map needs besides the screen state, loaded once: the ground and the lines of runs, lifts, winter walks and of
 * every way of the network; for the relief and freeride lines the terrain, and the protected areas.
 */
class MapAssets(
    val base: BaseMap, val ski: SkiData, val terrain: Terrain? = null, val zones: List<Zone> = emptyList(),
    val relief: ImageBitmap? = null, val slopes: ImageBitmap? = null,
) {
    companion object {
        /** Everything, with the pictures of relief and slopes drawn from the terrain. */
        fun of(base: BaseMap, ski: SkiData, terrain: Terrain?, zones: List<Zone>) =
            MapAssets(base, ski, terrain, zones, terrain?.let { Layers.relief(it) }, terrain?.let { Layers.slopes(it) })
    }
}

/**
 * Where the map looks, the middle in metres ([Proj]) and the scale in pixels a metre, and whether it follows you;
 * kept while you switch tabs and when the phone turns.
 */
class MapState(
    cx: Float = Float.NaN, cy: Float = Float.NaN, scale: Float = Float.NaN, follow: Boolean = false,
    freeride: Boolean = false, danger: Danger? = null, startX: Float = Float.NaN, startY: Float = Float.NaN, startName: String = "",
    goal: String? = null, goalName: String = "", editGoal: Boolean = false,
) {
    var cx by mutableFloatStateOf(cx)
    var cy by mutableFloatStateOf(cy)
    var scale by mutableFloatStateOf(scale)
    var follow by mutableStateOf(follow)

    /**
     * Freeride: on or off, the avalanche danger chosen today, the start in metres with its name, the goal with its name
     * ([FreerideTap.Goal]), and which of the two the next tap on the map sets: the goal when [editGoal], else the start.
     */
    var freeride by mutableStateOf(freeride)
    var danger by mutableStateOf(danger)
    var startX by mutableFloatStateOf(startX)
    var startY by mutableFloatStateOf(startY)
    var startName by mutableStateOf(startName)
    var goal by mutableStateOf(goal)
    var goalName by mutableStateOf(goalName)
    var editGoal by mutableStateOf(editGoal)

    /** Sets what a tap found; after the start, the next tap sets the goal if there is none yet. */
    fun set(tap: FreerideTap) {
        when (tap) {
            is FreerideTap.Start -> { startX = tap.x; startY = tap.y; startName = tap.name; if (goal == null) editGoal = true }
            is FreerideTap.Goal -> { goal = tap.goal; goalName = tap.name; if (startX.isNaN()) editGoal = false }
        }
    }

    companion object {
        val Saver = listSaver<MapState, Any>(
            save = {
                listOf(
                    it.cx, it.cy, it.scale, it.follow, it.freeride, it.danger?.ordinal ?: -1, it.startX, it.startY, it.startName, it.goal ?: "",
                    it.goalName, it.editGoal,
                )
            },
            restore = {
                MapState(
                    it[0] as Float, it[1] as Float, it[2] as Float, it[3] as Boolean, it[4] as Boolean,
                    Danger.entries.getOrNull(it[5] as Int), it[6] as Float, it[7] as Float, it[8] as String, (it[9] as String).ifEmpty { null },
                    it.getOrNull(10) as? String ?: "", it.getOrNull(11) as? Boolean ?: false,
                )
            },
        )
    }
}

/**
 * The colours of the ground, as on a Swiss winter map: snow white, forest and water soft, the railway and the lifts
 * black; runs keep the colours of their level, your route the yellow of the signposts, you are the only turquoise.
 * [sheet] is the table around the edge of the map.
 */
private class MapColors(
    val ground: Color, val sheet: Color, val edge: Color, val rock: Color, val forest: Color, val village: Color, val water: Color, val building: Color,
    val stream: Color, val river: Color, val street: Color, val road: Color, val rail: Color,
    val ink: Color, val soft: Color, val halo: Color, val me: Color, val route: Color, val casing: Color,
    val zone: Color = Color(0xFFD52B1E), val walk: Color = Color(0xFFD6338A),
)

private val LightMap = MapColors(
    ground = Color(0xFFFFFFFF), sheet = Color(0xFFEDEFF1), edge = Color(0xFF9AA3AB),
    rock = Color(0xFFEBEDEF), forest = Color(0xFFD8E6D4), village = Color(0xFFEFEBE6),
    water = Color(0xFFBFDDF2), building = Color(0xFFBCC2C8), stream = Color(0xFFA6CDE9), river = Color(0xFF8DBDE2),
    street = Color(0xFFDCDFE3), road = Color(0xFFC4C9CF), rail = Color(0xFF000000),
    ink = Color(0xFF000000), soft = Color(0xFF5A646E), halo = Color(0xFFFFFFFF), me = Color(0xFF0B9FB0),
    route = SignYellow, casing = Color(0x59000000),
)

private val DarkMap = MapColors(
    ground = Color(0xFF0A0C0E), sheet = Color(0xFF17191C), edge = Color(0xFF4A5057),
    rock = Color(0xFF15181B), forest = Color(0xFF10211A), village = Color(0xFF1B1E21),
    water = Color(0xFF0F2E47), building = Color(0xFF30363C), stream = Color(0xFF1F3B54), river = Color(0xFF2A5375),
    street = Color(0xFF24282C), road = Color(0xFF353B41), rail = Color(0xFFA3ACB4),
    ink = Color(0xFFF2F4F6), soft = Color(0xFFA3ACB4), halo = Color(0xFF0A0C0E), me = Color(0xFF2CC7D8),
    route = SignYellow, casing = Color(0x99000000), walk = Color(0xFFFF7DBE),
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
    val ground = remember(map.base) { Ground(map.base) }
    val zonePath = remember(map.zones) { Path().apply { map.zones.forEach { z -> z.rings.forEach { r -> addLine(r); close() } } } }
    val status = ui.snapshot?.status
    val pistes = remember(map.ski, status) { Live.pistes(map.ski, status) }
    val lifts = remember(map.ski, status, ui.now, ui.day) { Live.lifts(map.ski, status, ui.now, ui.day.dayOfWeek.value) }
    // The official winter walks and the lifts of the ski areas around, thin under all.
    val walks = remember(map.ski) { Path().apply { map.ski.walks.forEach { addLine(xyOf(it.points)) } } }
    val otherLifts = remember(map.ski) { Path().apply { map.ski.others.forEach { addLine(xyOf(it.points)) } } }
    // The route: solid where it follows runs, lifts and the railway, dashed on foot; each piece on its exact line.
    val route = remember(ui.plan, map.ski) {
        (ui.plan as? Plan.Route)?.let { r ->
            val lines = Live.route(r, map.ski)
            Path().apply { lines.filter { !it.dashed }.forEach { addLine(it.xy) } } to Path().apply { lines.filter { it.dashed }.forEach { addLine(it.xy) } }
        }
    }
    val stops = remember(ui.plan, map.ski) { (ui.plan as? Plan.Route)?.let { Live.stops(it, map.ski) } ?: emptyList() }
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

    // Freeride: accepted once, then a line from the start to the goal for the danger of the day.
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("freeride", Context.MODE_PRIVATE) }
    var accepted by remember { mutableStateOf(prefs.getBoolean("accepted", false)) }
    var asking by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<FreerideResult?>(null) }
    /** Which of the lines found is shown first and described in the panel. */
    var shown by remember { mutableIntStateOf(0) }
    /** Where the freeride panel begins, in pixels from the top of the map: the lines are shown above it. */
    var panelTop by remember { mutableIntStateOf(0) }
    /** The freeride panel opened to all it says; small, it leaves the map free. */
    var panelOpen by rememberSaveable { mutableStateOf(false) }
    var mapTop by remember { mutableFloatStateOf(0f) }
    var busy by remember { mutableStateOf(false) }
    fun goalPoints(goal: String?): List<Pair<Float, Float>> = when {
        goal == null -> emptyList()
        goal.startsWith("S:") -> Network.BY_KEY[goal.drop(2)]?.points?.map { Proj.x(it) to Proj.y(it) } ?: emptyList()
        goal.startsWith("X:") -> listOfNotNull(FreerideTap.pointOf(goal))
        else -> pistes.filter { it.ref == goal.drop(2) }.flatMap { p -> (p.xy.indices step 2).map { p.xy[it] to p.xy[it + 1] } }
    }
    /**
     * Which runs the ski patrol secures now: those open by the report of today, in the hours of the runs; none without
     * that report or after hours, when the runs are ground like any other.
     */
    val runsSecured = status != null && oldReport(ui) == null && skiNow(ui.now)
    val secured = remember(pistes, runsSecured) { pistes.map { runsSecured && it.open } }
    LaunchedEffect(state.freeride, state.startX, state.startY, state.goal, state.danger, map.terrain, secured) {
        result = null
        shown = 0
        val t = map.terrain
        val d = state.danger
        if (!state.freeride || t == null || d == null || state.startX.isNaN() || state.goal == null) return@LaunchedEffect
        val pts = goalPoints(state.goal)
        // The runs and ski routes, which a freeride line keeps off where it can, and uses where only they are secured.
        val tracks = pistes.mapIndexed { i, p -> Freeride.Track(p.ref, p.xy, secured[i]) }
        busy = true
        try {
            result = withContext(Dispatchers.Default) {
                Freeride.plan(t, state.startX, state.startY, pts, d, tracks) { x, y -> Zone.at(map.zones, x, y)?.label }
            }
        } finally { busy = false }
    }
    // New lines are shown whole, with the start and the goal, in the part of the map above the panel and left of the
    // buttons.
    LaunchedEffect(result) {
        val r = result ?: return@LaunchedEffect
        if (cx.isNaN() || area.width == 0) return@LaunchedEffect
        withFrameNanos { }   // the panel has laid out what it says about the result
        // The lines; or where there is none for being too steep, the start, the goal and the steepest point between.
        val pts = when (r) {
            is FreerideResult.Lines -> r.all.flatMap { l -> (l.xy.indices step 2).map { l.xy[it] to l.xy[it + 1] } }
            is FreerideResult.None -> if (r.cruxX.isNaN()) return@LaunchedEffect else listOf(r.cruxX to r.cruxY)
        } + listOf(state.startX to state.startY) + goalPoints(state.goal).take(1)
        val xs = pts.map { it.first }
        val ys = pts.map { it.second }
        val left = 28 * density
        val right = 88 * density
        val top = 28 * density
        val above = (panelTop.takeIf { it > 0 }?.toFloat() ?: area.height * 0.55f) - 64 * density
        val s = min((area.width - left - right) / max(60f, xs.max() - xs.min()), (above - top) / max(60f, ys.max() - ys.min()))
            .coerceAtMost(0.8f * density)
        // The middle of the lines in the middle of that part, not of the whole map.
        val mx = (left + area.width - right) / 2f
        val my = (top + above) / 2f
        glide((xs.min() + xs.max()) / 2 + (area.width / 2f - mx) / s, (ys.min() + ys.max()) / 2 + (area.height / 2f - my) / s, s)
    }
    BackHandler(enabled = picked == null && state.freeride) { state.freeride = false }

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
                .onGloballyPositioned { mapTop = it.positionInRoot().y }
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
                            val tol = 22.dp.toPx() / scale
                            if (state.freeride) {
                                // The plate marked in the panel, start or goal, is what this tap sets; the panel closes
                                // to show the line.
                                val hit = Live.pick(x, y, tol, null, emptyList(), pickLifts, pickPistes)
                                state.set(freerideTap(hit, state.editGoal, x, y, map.terrain))
                                panelOpen = false
                            } else {
                                // Places to eat count only where the map shows them.
                                val foods = if (scale / density >= FOOD_DP_PER_M) foodsNow else emptyList()
                                picked = Live.pick(x, y, tol, meNow, foods, pickLifts, pickPistes)
                            }
                        },
                    )
                }
                .semantics { contentDescription = "Karte der Aletsch Arena" },
        ) {
            // The map is a sheet on a table: grey around it, a fine line along its edge.
            drawRect(c.sheet)
            if (cx.isNaN()) return@Canvas
            val s = scale
            val dpm = s / density
            fun line(w: Float, dash: Float? = null) = Stroke(
                width = w * density / s, cap = StrokeCap.Round, join = StrokeJoin.Round,
                pathEffect = dash?.let { PathEffect.dashPathEffect(floatArrayOf(it * density / s, it * density / s)) },
            )
            // Dots, for the winter walks: round ends of dashes of no length.
            fun dots(w: Float, gap: Float) = Stroke(
                width = w * density / s, cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(0.01f, gap * density / s)),
            )
            withTransform({
                translate(size.width / 2f - cx * s, size.height / 2f - cy * s)
                scale(s, s, pivot = Offset.Zero)
            }) {
                map.base.box.let { b -> drawRect(c.ground, Offset(b[0], b[1]), Size(b[2] - b[0], b[3] - b[1])) }
                drawPath(ground.rock, c.rock)
                drawPath(ground.forest, c.forest)
                drawPath(ground.village, c.village)
                drawPath(ground.water, c.water)
                map.terrain?.let { t ->
                    val at = IntOffset(t.x0.roundToInt(), t.y0.roundToInt())
                    val span = IntSize((t.w * t.cell).roundToInt(), (t.h * t.cell).roundToInt())
                    map.relief?.let { drawImage(it, dstOffset = at, dstSize = span, alpha = if (dark) 0.75f else 1f, filterQuality = FilterQuality.Low) }
                    if (state.freeride) map.slopes?.let { drawImage(it, dstOffset = at, dstSize = span, filterQuality = FilterQuality.None) }
                }
                if (state.freeride) {
                    drawPath(zonePath, c.zone.copy(alpha = 0.10f))
                    drawPath(zonePath, c.zone, style = line(1.5f, dash = 4f))
                }
                if (dpm >= 0.35f) drawPath(ground.building, c.building)
                if (dpm >= 0.12f) drawPath(ground.stream, c.stream, style = line(1f))
                drawPath(ground.river, c.river, style = line(2.5f))
                if (dpm >= 0.2f) drawPath(ground.street, c.street, style = line(2f))
                drawPath(ground.road, c.road, style = line(2.5f))
                drawPath(ground.rail, c.rail, style = line(3f))
                drawPath(ground.rail, c.ground, style = line(1.2f, dash = 5f))
                if (dpm >= 0.2f) drawPath(walks, c.walk, style = dots(2.6f, 5f))
                drawPath(otherLifts, c.soft, style = line(1.2f))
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
                // The freeride line over all, with its goal.
                if (state.freeride) {
                    // A run as the goal: all of it in the yellow of the signposts.
                    state.goal?.takeIf { it.startsWith("P:") }?.let { g ->
                        pistes.filter { it.ref == g.drop(2) }.forEach { p ->
                            val path = Path().apply { addLine(p.xy) }
                            drawPath(path, c.casing, style = line(10f))
                            drawPath(path, c.route, style = line(7f))
                        }
                    }
                    (result as? FreerideResult.Lines)?.let { r ->
                        // The other lines thin and dashed, the one shown on top of them.
                        r.all.forEachIndexed { k, l ->
                            if (k == shown) return@forEachIndexed
                            val path = Path().apply { addLine(l.xy) }
                            drawPath(path, c.halo.copy(alpha = 0.8f), style = line(6f))
                            drawPath(path, c.ink.copy(alpha = 0.6f), style = line(3f, dash = 6f))
                        }
                        r.all.getOrNull(shown)?.let { l ->
                            val path = Path().apply { addLine(l.xy) }
                            drawPath(path, c.halo, style = line(8f))
                            drawPath(path, c.ink, style = line(4.5f))
                        }
                    }
                }
            }
            fun sx(x: Float) = size.width / 2f + (x - cx) * s
            fun sy(y: Float) = size.height / 2f + (y - cy) * s
            // The edge of the sheet: what lies beyond is not on this map.
            map.base.box.let { b ->
                drawRect(c.edge, Offset(sx(b[0]), sy(b[1])), Size((b[2] - b[0]) * s, (b[3] - b[1]) * s), style = Stroke(1f * density))
            }
            val taken = ArrayList<Rect>()
            fun free(r: Rect): Boolean {
                if (r.right < 0 || r.left > size.width || r.bottom < 0 || r.top > size.height) return false
                val grown = r.inflate(2 * density)
                if (taken.any { it.overlaps(grown) }) return false
                taken += r
                return true
            }
            // Stations: a white dot; the stops of the route in yellow.
            Network.PLACES.filter { !it.hub }.forEach { p ->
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
            if (dpm >= 0.06f) Network.PLACES.filter { it.key !in MAIN && it.key !in named && !it.hub }.forEach { p ->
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
                val sec = l.longestSection()
                if (lineLength(sec) * s < 56 * density) return@forEach
                val (mx, my) = middleOf(sec)
                val fill = if (l.open) c.ink else c.soft
                badge(measure(l.code, badgeStyle, inkOn(fill)), inkOn(fill), sx(mx), sy(my), fill, ::free, density, rounded = true)
            }
            if (dpm >= 0.12f) pisteLabels.forEach { p ->
                val (x, y) = middleOf(p.xy)
                val color = (LevelColorsPlain.of(p.level, trail) ?: c.soft).let { if (p.open) it else it.copy(alpha = 0.55f) }
                badge(measure(p.ref, badgeStyle, inkOn(color)), inkOn(color), sx(x), sy(y), color, ::free, density, rounded = false)
            }
            // Freeride: the start as a white ring, the goal in the yellow of the signposts, the steepest point of the line.
            if (state.freeride) {
                if (!state.startX.isNaN()) {
                    val o = Offset(sx(state.startX), sy(state.startY))
                    drawCircle(c.halo, 9f * density, o)
                    drawCircle(c.ink, 9f * density, o, style = Stroke(3f * density))
                    label("Start", stationStyle, o.x, o.y, c.ink)
                }
                state.goal?.let { g ->
                    val q = when {
                        g.startsWith("S:") -> Network.BY_KEY[g.drop(2)]?.points?.first()?.let { Proj.x(it) to Proj.y(it) }
                        else -> FreerideTap.pointOf(g)
                    } ?: return@let
                    val o = Offset(sx(q.first), sy(q.second))
                    drawCircle(c.route, 9f * density, o)
                    drawCircle(c.ink, 9f * density, o, style = Stroke(3f * density))
                    label("Ziel", stationStyle, o.x, o.y, c.ink)
                }
                (result as? FreerideResult.Lines)?.let { r ->
                    // The steepest point off the runs; a line that is all on runs has none.
                    r.all.getOrNull(shown)?.takeIf { it.maxSlope > 0 }?.let { l ->
                        badge(measure("${l.maxSlope}°", badgeStyle, Color.White), Color.White, sx(l.steepX), sy(l.steepY), c.ink, ::free, density, rounded = true)
                    }
                    // With several lines, each has its number in its middle, as in the panel.
                    if (r.all.size > 1) r.all.forEachIndexed { k, l ->
                        val (mx, my) = middleOf(l.xy)
                        val fill = if (k == shown) c.ink else c.soft
                        badge(measure("${k + 1}", badgeStyle, inkOn(fill)), inkOn(fill), sx(mx), sy(my), fill, ::free, density, rounded = true)
                    }
                }
                // No line: where it gets too steep, in red.
                (result as? FreerideResult.None)?.takeIf { !it.cruxX.isNaN() }?.let { r ->
                    badge(measure("${r.cruxSlope}°", badgeStyle, Color.White), Color.White, sx(r.cruxX), sy(r.cruxY), c.zone, ::free, density, rounded = true)
                }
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
                when {
                    state.freeride -> FreerideLegend(c, Modifier.weight(1f))
                    picked == null -> Legend(c, trail.blue, if (cx.isNaN()) 0f else scale / density, Modifier.weight(1f))
                    else -> Spacer(Modifier.weight(1f))
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // On, freeride has its panel with its own close: the switch is only there to turn it on.
                    if (map.terrain != null && !state.freeride) FreerideToggle(on = false) {
                        when {
                            state.freeride -> state.freeride = false
                            accepted -> { picked = null; panelOpen = false; state.editGoal = !state.startX.isNaN(); state.freeride = true }
                            else -> asking = true
                        }
                    }
                    // Zoom in and out in one box, as one control.
                    MapBox {
                        Column {
                            MapIconButton(Icons.Default.Add, "Vergrössern") { if (!cx.isNaN()) glide(cx, cy, scale * 2) }
                            Hair(Modifier.width(44.dp))
                            MapIconButton(AppIcons.Minus, "Verkleinern") { if (!cx.isNaN()) glide(cx, cy, scale / 2) }
                        }
                    }
                    MapBox(fill = if (follow) c.me else null) {
                        MapIconButton(AppIcons.MyLocation, if (follow) "Folgt deinem Standort" else "Mein Standort", tint = if (follow) Color.White else null) {
                            when {
                                !ui.gpsAllowed -> askGps()
                                else -> {
                                    follow = true
                                    if (me != null && !cx.isNaN()) glide(me.first, me.second, max(scale, 0.5f * density))
                                }
                            }
                        }
                    }
                }
            }
            if (state.freeride) {
                Spacer(Modifier.height(8.dp))
                FreeridePanel(
                    state, result, shown, { shown = it }, busy, ui.gpsAllowed && me != null,
                    when {
                        runsSecured -> null
                        !skiNow(ui.now) -> "Nach Betriebsschluss sind alle Pisten gesperrt: Die Linie meidet sie und quert sie höchstens."
                        else -> "Ohne Pistenbericht von heute gelten alle Pisten als gesperrt: Die Linie meidet sie und quert sie höchstens."
                    },
                    c,
                    onMyPosition = { me?.let { (x, y) -> state.set(FreerideTap.Start(x, y, "Dein Standort")) } },
                    onClose = { state.freeride = false },
                    maxOpen = with(LocalDensity.current) { (area.height * 0.6f).toDp() },
                    open = panelOpen, onOpen = { panelOpen = it },
                    modifier = Modifier.onGloballyPositioned { panelTop = (it.positionInRoot().y - mapTop).roundToInt() },
                )
            } else picked?.let { p ->
                Spacer(Modifier.height(8.dp))
                PickCard(p, ui, act, onClose = { picked = null })
            }
        }
    }
    if (asking) FreerideNotice(
        onAccept = { prefs.edit { putBoolean("accepted", true) }; accepted = true; asking = false; picked = null; panelOpen = false; state.editGoal = !state.startX.isNaN(); state.freeride = true },
        onDismiss = { asking = false },
    )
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
    val path = Path().apply { addLine(l.xy) }
    drawPath(path, c.halo, style = Stroke(w + 3f * density / s, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(
        path, color,
        style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = if (l.open) null else PathEffect.dashPathEffect(floatArrayOf(4f * density / s, 3f * density / s))),
    )
    // A short bar across the line at each station, the middle one too.
    for (i in l.stations) {
        val j = if (i == 0) 1 else i - 1
        val dx = l.xy[2 * i] - l.xy[2 * j]
        val dy = l.xy[2 * i + 1] - l.xy[2 * j + 1]
        val len = hypot(dx, dy)
        if (len == 0f) continue
        val nx = -dy / len * 4f * density / s
        val ny = dx / len * 4f * density / s
        val p = Offset(l.xy[2 * i], l.xy[2 * i + 1])
        drawLine(color, Offset(p.x - nx, p.y - ny), Offset(p.x + nx, p.y + ny), strokeWidth = 2f * density / s, cap = StrokeCap.Round)
    }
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

/** A white box on the map with a hairline and a faint shadow, so that it lifts off the ground. */
@Composable
private fun MapBox(fill: Color? = null, onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(4.dp)
    val m = Modifier.shadow(2.dp, shape)
    val color = fill ?: MaterialTheme.colorScheme.surface
    val border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    if (onClick != null) Surface(onClick = onClick, shape = shape, color = color, border = border, modifier = m) { content() }
    else Surface(shape = shape, color = color, border = border, modifier = m) { content() }
}

@Composable
private fun MapIconButton(icon: ImageVector, label: String, tint: Color? = null, onClick: () -> Unit) {
    Box(Modifier.size(44.dp).clickable(onClickLabel = label, role = Role.Button, onClick = onClick).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(22.dp), tint = tint ?: MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun MapChip(onClick: (() -> Unit)? = null, content: @Composable RowScope.() -> Unit) {
    MapBox(onClick = onClick) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) { content() }
    }
}

/** The route as a signpost over the map: the goal, when you are there, whether it works. A tap opens the Navi. */
@Composable
private fun RouteChip(ui: Ui, goal: String, showNavi: () -> Unit) {
    val v = verdictOf(ui)
    SignPlate(
        title = goal, time = v?.time?.let { "an ${hhmm(it)}" }, onClick = showNavi,
        note = when {
            ui.startKey == null -> "Wähle den Start in der Navi"
            v == null -> "Warte auf den Bericht"
            else -> v.pill
        },
        height = 52.dp, big = false, modifier = Modifier.shadow(2.dp, ArrowPlateShape()),
    )
}

/** What the lines mean: open runs solid, closed ones pale and dashed, walks dotted; the scale; whose map it is. */
@Composable
private fun Legend(c: MapColors, blue: Color, dpPerM: Float, modifier: Modifier) {
    Column(modifier) {
        MapBox {
            Column(Modifier.padding(horizontal = 10.dp, vertical = 7.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Canvas(Modifier.size(22.dp, 10.dp)) { drawLine(blue, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 3.dp.toPx()) }
                    Text(" offen   ", style = MaterialTheme.typography.labelMedium)
                    Canvas(Modifier.size(22.dp, 10.dp)) {
                        drawLine(
                            blue.copy(alpha = 0.4f), Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 2.5.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.5.dp.toPx(), 3.5.dp.toPx())),
                        )
                    }
                    Text(" zu   ", style = MaterialTheme.typography.labelMedium)
                    Canvas(Modifier.size(16.dp, 10.dp)) {
                        drawLine(
                            c.walk, Offset(1.dp.toPx(), size.height / 2), Offset(size.width, size.height / 2), 2.6.dp.toPx(), StrokeCap.Round,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(0.01f, 5.dp.toPx())),
                        )
                    }
                    Text(" Weg", style = MaterialTheme.typography.labelMedium)
                }
                if (dpPerM > 0f) ScaleBar(dpPerM, c)
                Text("© OpenStreetMap-Mitwirkende, swisstopo, BAV, ASTRA", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = c.soft)
            }
        }
    }
}

/** The scale, as on a printed map: a bar of a round length in black and white halves. */
@Composable
private fun ScaleBar(dpPerM: Float, c: MapColors) {
    val metres = listOf(50, 100, 200, 500, 1000, 2000, 5000).lastOrNull { it * dpPerM <= 96f } ?: 50
    val w = (metres * dpPerM).coerceAtLeast(8f)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(w.dp, 6.dp)) {
            val h = size.height
            drawRect(c.ink, Offset.Zero, Size(size.width / 2, h))
            drawRect(c.halo, Offset(size.width / 2, 0f), Size(size.width / 2, h))
            drawRect(c.ink, Offset.Zero, size, style = Stroke(1.dp.toPx()))
        }
        Text(
            "  " + if (metres >= 1000) "${metres / 1000} km" else "$metres m",
            style = MaterialTheme.typography.labelMedium.merge(Tabular),
        )
    }
}

/** What a tap found: a lift with its hours, a run with its state, a station or restaurant to go to, or yourself. */
@Composable
private fun PickCard(p: Pick, ui: Ui, act: UiActions, onClose: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().shadow(4.dp, RoundedCornerShape(8.dp)),
    ) {
        Column(Modifier.padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 14.dp)) {
            val trail = LocalTrail.current
            Row(verticalAlignment = Alignment.CenterVertically) {
                // A lift or a run shows its code in its box first, as in the lists.
                when (p) {
                    is Pick.OfLift -> { CodeBadge(p.lift.code, open = p.lift.open); Spacer(Modifier.width(10.dp)) }
                    is Pick.OfPiste -> if (p.piste.ref.isNotEmpty()) { RunBadge(p.piste.ref, p.piste.level, open = p.piste.open); Spacer(Modifier.width(10.dp)) }
                    else -> Unit
                }
                Text(
                    when (p) {
                        is Pick.OfLift -> "Lift ${p.lift.code}"
                        is Pick.OfPiste -> if (p.piste.ref.isEmpty()) "Verbindung" else "Piste ${p.piste.ref}"
                        is Pick.OfPlace -> p.place.name
                        is Pick.OfFood -> p.food.label
                        Pick.OfMe -> "Du"
                    },
                    Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                IconButton(onClick = onClose) { Icon(Icons.Default.Close, contentDescription = "Schliessen") }
            }
            Column(Modifier.padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                when (p) {
                    is Pick.OfLift -> {
                        Text(liftName(p.lift.name), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        val l = p.lift.lift
                        val (text, on) = when {
                            l == null -> "Nicht im Bericht" to false
                            !l.open -> "Heute zu" to false
                            l.timetable -> valleyState(l.id, ui.now, ui.day.dayOfWeek.value)?.let { (s, on) -> s.replaceFirstChar { it.uppercase() } to on }
                                ?: ("Offen, Fahrplan prüfen" to true)
                            l.openAt(ui.now, ui.day.dayOfWeek.value) -> "Offen bis ${hhmm(l.span!!.last)}" to true
                            ui.now < l.span!!.first -> "Öffnet ${hhmm(l.span!!.first)}" to false
                            else -> "Für heute zu" to false
                        }
                        Text(text, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold).merge(Tabular), color = if (on) trail.open else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    is Pick.OfPiste -> {
                        p.piste.name?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        val state = when {
                            // A link between pistes: open with the pistes it joins.
                            p.piste.ref.isEmpty() && ui.snapshot != null -> (if (p.piste.open) "Offen" else "Zu") + " mit den Pisten daran" + (p.piste.level?.let { ", $it" } ?: "")
                            !p.piste.known -> "Nicht im Bericht"
                            p.piste.open -> "Offen" + (p.piste.level?.let { ", $it" } ?: "")
                            else -> "Zu" + (p.piste.level?.let { ", $it" } ?: "")
                        }
                        Text(state, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = if (p.piste.open && p.piste.known) trail.open else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    is Pick.OfPlace -> GoButtons(act, p.place.key, food = false)
                    is Pick.OfFood -> {
                        Text(foodMeta(p.food), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        foodNow(p.food, ui.day, ui.now)?.let { (text, open) ->
                            Text(
                                when { open -> "Offen $text"; text == "zu" -> "Jetzt zu"; else -> "Öffnet " + text.removePrefix("ab ") },
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold).merge(Tabular), color = if (open) trail.open else MaterialTheme.colorScheme.onSurfaceVariant,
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

/** Go there (a small yellow signpost), start there, or, for a restaurant, stop there on the way. */
@Composable
private fun GoButtons(act: UiActions, key: String, food: Boolean) {
    Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        SignPlate("Hierhin", null, onClick = { act.update { it.copy(goal = key) } }, height = 48.dp, big = false)
        if (food) SideButton("Einkehren", onClick = { act.update { it.copy(via = key, viaStay = if (it.viaStay == 0) 60 else it.viaStay) } })
        else SideButton("Von hier", onClick = { act.update { it.copy(start = key) } })
    }
}

/** The switch for freeride: off a white box, on a black one. */
@Composable
private fun FreerideToggle(on: Boolean, onClick: () -> Unit) {
    val ink = MaterialTheme.colorScheme.onSurface
    Surface(
        onClick = onClick, shape = RoundedCornerShape(4.dp),
        color = if (on) ink else MaterialTheme.colorScheme.surface, contentColor = if (on) MaterialTheme.colorScheme.surface else ink,
        border = if (on) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.shadow(2.dp, RoundedCornerShape(4.dp)).semantics { contentDescription = if (on) "Freeride beenden" else "Freeride, experimentell" },
    ) {
        Row(Modifier.heightIn(min = 44.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(AppIcons.Ski, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Freeride", style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** Said once, before the first line: what the lines are, and what they are not. */
@Composable
private fun FreerideNotice(onAccept: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Freeride ist ein Experiment") },
        text = {
            Text(
                "Die App rechnet Linien nur aus dem Gelände: Höhe, Hangneigung, Wald und Schutzgebiete. Schnee, Lawinen, " +
                    "Wechten, Felsen unter dem Schnee und Sperrungen kennt sie nicht.\n\n" +
                    "Abseits der Pisten bist du selbst verantwortlich. Prüfe das Lawinenbulletin, fahre nur mit LVS, Schaufel " +
                    "und Sonde, nie allein, und im Zweifel mit einem Bergführer.\n\n" +
                    "Wildruhezonen und Schutzgebiete meidet die Linie. Halte dich auch vor Ort daran.",
            )
        },
        confirmButton = { TextButton(onClick = onAccept) { Text("Verstanden") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}

/**
 * Freeride: the danger of the day, start and goal, and the line found, or why there is none.
 *
 * Small by default, so that the map stays free to tap: the title with the level, start and goal side by side, and one
 * or two lines on the line found. Opened (by the arrow, a drag up, or a tap on the summary), it shows the levels to
 * choose, what a tap may set, the variants and all notes, at most [maxOpen] high and scrolling within.
 */
@Composable
private fun FreeridePanel(
    state: MapState, result: FreerideResult?, shown: Int, onShow: (Int) -> Unit, busy: Boolean, canUseMe: Boolean, runsNote: String?,
    c: MapColors, onMyPosition: () -> Unit, onClose: () -> Unit, maxOpen: Dp, open: Boolean, onOpen: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val uri = LocalUriHandler.current
    val ink = MaterialTheme.colorScheme.onSurface
    var drag by remember { mutableFloatStateOf(0f) }
    val lines = result as? FreerideResult.Lines
    val l = lines?.all?.getOrNull(shown.coerceIn(0, lines.all.size - 1))
    Surface(
        shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth().shadow(4.dp, RoundedCornerShape(8.dp)).animateContentSize(),
    ) {
        Column(Modifier.padding(start = 14.dp, end = 4.dp, bottom = 12.dp)) {
            // The handle: drag up to open, down to close.
            Column(
                Modifier.fillMaxWidth().padding(end = 10.dp).draggable(
                    orientation = Orientation.Vertical, state = rememberDraggableState { drag += it },
                    onDragStopped = { if (drag < -24f) onOpen(true) else if (drag > 24f) onOpen(false); drag = 0f },
                ),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.padding(top = 6.dp).size(36.dp, 4.dp).background(MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(2.dp)))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Freeride", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.width(8.dp))
                Text(
                    "experimentell", Modifier.border(1.dp, LocalTrail.current.soon, RoundedCornerShape(2.dp)).padding(horizontal = 5.dp, vertical = 1.dp),
                    style = MaterialTheme.typography.labelSmall, color = LocalTrail.current.soon,
                )
                Spacer(Modifier.weight(1f))
                // The level of the day, once chosen: a tap opens the choice.
                state.danger?.let { d ->
                    Surface(
                        onClick = { onOpen(true) }, shape = RoundedCornerShape(4.dp), color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.semantics { contentDescription = "Lawinenstufe ${d.label}, ändern" },
                    ) {
                        Row(Modifier.heightIn(min = 32.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            DangerSquare(d)
                            Spacer(Modifier.width(6.dp))
                            Text("Stufe " + if (d == Danger.HIGH) "4+" else "${d.level}", style = MaterialTheme.typography.labelLarge.merge(Tabular))
                        }
                    }
                }
                IconButton(onClick = { onOpen(!open) }) {
                    Icon(if (open) AppIcons.ExpandMore else AppIcons.ExpandLess, contentDescription = if (open) "Weniger zeigen" else "Mehr zeigen")
                }
                IconButton(onClick = onClose) { Icon(Icons.Default.Close, contentDescription = "Freeride beenden") }
            }
            Column(
                Modifier.padding(end = 10.dp).then(if (open) Modifier.heightIn(max = maxOpen).verticalScroll(rememberScrollState()) else Modifier),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // The levels: always until one is chosen, else when open.
                if (state.danger == null || open) {
                    if (open) Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Lawinengefahr heute", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                        TextButton(onClick = { uri.openUri("https://whiterisk.ch/de/conditions") }, colors = ButtonDefaults.textButtonColors(contentColor = ink)) {
                            Text("Bulletin", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                    DangerChoice(state.danger) { state.danger = it }
                    if (state.danger == null) Text(
                        "Wähle die Stufe aus dem Lawinenbulletin von heute.", style = MaterialTheme.typography.bodySmall, color = LocalTrail.current.soon,
                    )
                }
                // Start and goal side by side: white where it begins, yellow where it goes. The framed one is what the
                // next tap on the map sets; a tap on a plate frames it, and closes the panel to free the map.
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    EndPlate(
                        "Start", state.startName.takeIf { !state.startX.isNaN() }, marked = !state.editGoal, goal = false,
                        onClick = { state.editGoal = false; onOpen(false) }, modifier = Modifier.weight(1f),
                    )
                    EndPlate(
                        "Ziel", state.goal?.let { g -> state.goalName.ifBlank { goalLabel(g) } }, marked = state.editGoal, goal = true,
                        onClick = { state.editGoal = true; onOpen(false) }, modifier = Modifier.weight(1f),
                    )
                    if (canUseMe) Surface(
                        onClick = onMyPosition, shape = RoundedCornerShape(4.dp), color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline), modifier = Modifier.size(46.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) { Icon(AppIcons.MyLocation, contentDescription = "Start bei meinem Standort", Modifier.size(20.dp)) }
                    }
                }
                // What the next tap sets: short when closed; open, also what it may be.
                Text(
                    when {
                        !state.editGoal && state.startX.isNaN() -> "Tippe auf die Karte für den Start." +
                            if (open) " Ein Lift gilt ab seiner Bergstation; sonst eine Station oder ein Punkt." else ""
                        !state.editGoal -> "Ein Tipp auf die Karte versetzt den Start."
                        state.goal == null -> "Tippe auf die Karte für das Ziel, tiefer als der Start." +
                            if (open) " Eine Station, eine Piste, ein Lift (seine Talstation) oder ein Punkt." else ""
                        else -> "Ein Tipp auf die Karte versetzt das Ziel."
                    },
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                when {
                    state.danger == null -> Unit
                    busy -> Text("Suche eine Linie …", style = MaterialTheme.typography.bodyMedium)
                    l != null -> {
                        val all = lines.all
                        // Several lines: each by its number on the map and what sets it apart.
                        if (all.size > 1) {
                            if (open) Tabs(all.mapIndexed { k, x -> "${k + 1} ${x.label}" }, shown.coerceIn(0, all.size - 1), onSelect = onShow)
                        }
                        Row(
                            Modifier.fillMaxWidth().clickable(onClickLabel = if (open) "Weniger zeigen" else "Mehr zeigen") { onOpen(!open) },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "${km(l.length / 1000.0)}, ${l.drop.roundToInt()} m abwärts, ca. ${l.minutes} Min",
                                Modifier.weight(1f), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold).merge(Tabular),
                            )
                            // Closed: the next of the lines on a tap, with its number.
                            if (all.size > 1 && !open) OptionChip(
                                "${shown.coerceIn(0, all.size - 1) + 1}/${all.size}", onClick = { onShow((shown + 1) % all.size) },
                                trailing = AppIcons.ChevronRight,
                            )
                        }
                        val share = if (l.length > 0) l.onPiste / l.length else 0f
                        // Closed, the one line that matters most: a closed run crossed, little off the runs, or the steepest.
                        val crossing = if (l.onClosed > 0f)
                            (if (l.closedPistes.size == 1) "Quert die gesperrte Piste ${l.closedPistes[0]}" else if (l.closedPistes.isEmpty()) "Quert gesperrte Pisten" else "Quert gesperrte Pisten (Nr. ${l.closedPistes.take(3).joinToString(", ")})") +
                                ": nur queren, nicht darauf fahren."
                        else null
                        val steepest = l.maxSlope.takeIf { it > 0 }?.let { if (l.onPiste >= 50) "Steilste Stelle abseits der Pisten $it°" else "Steilste Stelle $it°" }
                        if (!open) {
                            Text(
                                listOfNotNull(steepest, crossing?.let { "quert gesperrte Pisten" }, "abseits kaum möglich".takeIf { share >= 0.5f }).joinToString(", "),
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (crossing != null || share >= 0.5f) LocalTrail.current.soon else MaterialTheme.colorScheme.onSurface,
                                maxLines = 2, overflow = TextOverflow.Ellipsis,
                            )
                        } else {
                            listOfNotNull(
                                steepest,
                                "${l.over30.roundToInt()} m über 30°".takeIf { l.over30 >= 10 },
                                "${(l.forest * 100).roundToInt()} % im Wald".takeIf { l.forest >= 0.1f },
                            ).takeIf { it.isNotEmpty() }?.let { Text(it.joinToString(", "), style = MaterialTheme.typography.bodyMedium) }
                            // How much of it lies on groomed runs: honest where there is no way off them.
                            Text(
                                when {
                                    l.onPiste < 50 -> if (l.onClosed > 0f) "Abseits der Pisten" else "Ganz abseits der Pisten"
                                    else -> (if (share >= 0.5f) "Abseits geht es hier kaum: " else "") + metres(l.onPiste) + " auf Pisten" +
                                        (if (l.pistes.isNotEmpty()) " (Nr. ${l.pistes.take(3).joinToString(", ")})" else "")
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (share >= 0.5f) LocalTrail.current.soon else MaterialTheme.colorScheme.onSurface,
                            )
                            // Closed runs: crossed where it must, never followed.
                            crossing?.let { Note(it, Modifier.padding(vertical = 2.dp), mark = Mark.WARN) }
                            result.note?.let { Note(it, Modifier.padding(vertical = 2.dp), mark = Mark.WARN) }
                            Text(
                                "Nur mit LVS, Schaufel und Sonde. Gelände und Schnee vor Ort prüfen." +
                                    (if (l.onPiste >= 50) " Pisten sind nur in der Betriebszeit gesichert." else ""),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    result is FreerideResult.None -> Text(
                        result.why, Modifier.clickable(onClickLabel = "Mehr zeigen") { onOpen(true) },
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error,
                        maxLines = if (open) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis,
                    )
                }
                // Without the report of today, or after hours, no run counts as secured: a line may then find no way where only
                // a run leads down.
                if (open && runsNote != null && result != null) Text(runsNote, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** The four levels in the colours of the European danger scale, as the bulletin shows them. */
@Composable
private fun DangerChoice(chosen: Danger?, onChoose: (Danger) -> Unit) {
    val ink = MaterialTheme.colorScheme.onSurface
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Danger.entries.forEach { d ->
            val on = chosen == d
            Surface(
                onClick = { onChoose(d) }, shape = RoundedCornerShape(4.dp), color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(if (on) 2.dp else 1.dp, if (on) ink else MaterialTheme.colorScheme.outline),
                modifier = Modifier.weight(1f).semantics { selected = on; contentDescription = "Gefahrenstufe ${d.label}" },
            ) {
                Row(Modifier.heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    DangerSquare(d)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (d == Danger.HIGH) "4+" else "${d.level}",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = if (on) FontWeight.Bold else FontWeight.Medium).merge(Tabular),
                    )
                }
            }
        }
    }
}

@Composable
private fun DangerSquare(d: Danger) =
    Box(Modifier.size(14.dp).background(dangerColor(d), RoundedCornerShape(2.dp)).border(1.dp, Color.Black.copy(alpha = 0.3f), RoundedCornerShape(2.dp)))

/** In freeride, the map's own legend: the classes of slope, the protected areas, and whose ground it is. */
@Composable
private fun FreerideLegend(c: MapColors, modifier: Modifier) {
    Column(modifier) {
        MapBox {
            Column(Modifier.padding(horizontal = 10.dp, vertical = 7.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                SlopeLegend(c)
                Text("Gelände © swisstopo, Schutzgebiete © BAFU, Pro Natura", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = c.soft)
            }
        }
    }
}

/** The name of a freeride goal kept without one: the station, the run, or a point. */
private fun goalLabel(goal: String) = when {
    goal.startsWith("S:") -> Network.name(goal.drop(2))
    goal.startsWith("P:") -> "Piste " + goal.drop(2)
    else -> "Gewählter Punkt"
}

/**
 * The start or the goal of a freeride line, as a plate of a signpost: white for the start, a yellow arrow for the goal.
 * [marked] with a black frame: the next tap on the map sets it.
 */
@Composable
private fun EndPlate(label: String, name: String?, marked: Boolean, goal: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val ink = MaterialTheme.colorScheme.onSurface
    val shape = if (goal) ArrowPlateShape() else RoundedCornerShape(3.dp)
    val fg = if (goal) Color.Black else ink
    Surface(
        onClick = onClick, shape = shape, color = if (goal) SignYellow else MaterialTheme.colorScheme.surface, contentColor = fg,
        border = when {
            marked -> BorderStroke(2.5.dp, if (goal) Color.Black else ink)
            goal -> null
            else -> BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        },
        modifier = modifier.semantics {
            selected = marked
            contentDescription = "$label: " + (name ?: "noch nicht gewählt") + if (marked) ", der nächste Tipp auf die Karte setzt ihn" else ""
        },
    ) {
        Column(Modifier.heightIn(min = 46.dp).padding(start = 10.dp, end = if (goal) 24.dp else 10.dp, top = 5.dp, bottom = 5.dp), verticalArrangement = Arrangement.Center) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = fg.copy(alpha = 0.7f), maxLines = 1)
            Text(
                name ?: if (marked) "Tippe auf die Karte" else "noch offen",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = if (name != null) FontWeight.Bold else FontWeight.Normal),
                color = if (name != null) fg else fg.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** The colours of the European avalanche danger scale: 1 green, 2 yellow, 3 orange, 4 and 5 red. */
private fun dangerColor(d: Danger) = when (d) {
    Danger.LOW -> Color(0xFFCCFF66)
    Danger.MODERATE -> Color(0xFFFFFF00)
    Danger.CONSIDERABLE -> Color(0xFFFF9900)
    Danger.HIGH -> Color(0xFFFF0000)
}

/** A distance in metres, in tens below a kilometre. */
private fun metres(m: Float) = if (m >= 1000) km(m / 1000.0) else "${(m / 10).roundToInt() * 10} m"

/** What the colours of the slopes mean, and the protected areas. */
@Composable
private fun SlopeLegend(c: MapColors) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Layers.CLASSES.forEach { (deg, rgb) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).background(Color(0xFF000000 or rgb.toLong()).copy(alpha = 0.75f)))
                Text(" ${deg}°", style = MaterialTheme.typography.labelMedium.merge(Tabular))
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).border(1.5.dp, c.zone))
            Text(" Schutzgebiet", style = MaterialTheme.typography.labelMedium)
        }
    }
}
