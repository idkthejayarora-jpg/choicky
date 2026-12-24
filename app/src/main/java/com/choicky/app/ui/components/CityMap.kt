package com.choicky.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import com.choicky.app.ui.theme.Day
import com.choicky.app.ui.theme.Palette
import com.choicky.app.ui.theme.Ty
import com.choicky.core.social.Area
import com.choicky.core.social.AreaPulse
import com.choicky.core.social.Cities
import com.choicky.core.social.Worlds
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/*
 * The city, drawn flat: a dark room, water a shade cooler, the
 * train lines as faint wire, and a point of light for each neighbourhood. Lamplight where
 * there are plans, daylight where there are chores. No map service: nobody else learns what
 * you looked at.
 */

private val Water = Color(0xFF14232E)

/** A city's outlines on a flat sheet: x grows east and y south, in thousandths of a degree. */
internal class Sheet(city: String) {
    val areas = Worlds[city]!!.areas
    private val centre = Cities[city]!!
    private val squash = cos(centre.lat * PI / 180).toFloat()

    private fun at(lat: Double, lng: Double) = Offset(((lng - centre.lng) * 1000).toFloat() * squash, ((centre.lat - lat) * 1000).toFloat())

    val spots: Map<String, Offset> = areas.associate { it.id to at(it.lat, it.lng) }

    /** What has to be on screen to call it the city. */
    val frame: Rect = Rect(spots.values.minOf { it.x }, spots.values.minOf { it.y }, spots.values.maxOf { it.x }, spots.values.maxOf { it.y })

    val water: Path = Path().apply {
        fillType = PathFillType.EvenOdd
        Worlds.water(city).forEach { piece -> piece.forEach { ring -> trace(ring, close = true) } }
    }
    val lines: Path = Path().apply { Worlds[city]!!.lines.forEach { trace(Worlds.track(it.id), close = false) } }

    private fun Path.trace(points: List<Pair<Double, Double>>, close: Boolean) {
        points.forEachIndexed { i, (lat, lng) -> at(lat, lng).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) } }
        if (close) close()
    }
}

/**
 * The water and the train lines as a picture, kept until the view of them moves. A coastline is
 * hundreds of points running well past the screen: drawn straight to it, the graphics chip works
 * the whole thing out again every frame, for every map on screen. Cheap phones feel that.
 */
internal class Ground(private val sheet: Sheet) {
    private val pen = CanvasDrawScope()
    private var picture: ImageBitmap? = null
    private var view: List<Any>? = null

    /** The sheet's [middle] at [centre] of a picture of [size], magnified by [scale]. */
    fun picture(size: IntSize, density: Density, centre: Offset, middle: Offset, scale: Float): ImageBitmap {
        val now = listOf(size, density.density, centre, middle, scale)
        picture?.let { if (view == now) return it }
        val into = picture?.takeIf { it.width == size.width && it.height == size.height } ?: ImageBitmap(size.width, size.height)
        pen.draw(density, LayoutDirection.Ltr, Canvas(into), size.toSize()) {
            drawRect(Color.Black, blendMode = BlendMode.Clear)
            withTransform({
                translate(centre.x - middle.x * scale, centre.y - middle.y * scale)
                scale(scale, scale, Offset.Zero)
            }) {
                drawPath(sheet.water, Water)
                drawPath(sheet.water, Day.Sky.copy(alpha = 0.34f), style = Stroke(1.dp.toPx() / scale, join = StrokeJoin.Round))
                drawPath(sheet.lines, Palette.Accent.copy(alpha = 0.24f), style = Stroke(1.3.dp.toPx() / scale, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
        picture = into
        view = now
        return into
    }
}

/**
 * [city]'s map. [selected] is brought to the middle; [mine] are ringed; [pulse] lights what's
 * on. With [onSelect] it can be dragged, pinched and tapped; without, it's a picture. It says
 * nothing to a screen reader beyond what it is, so whatever it's on has to list the places too.
 */
@Composable
fun CityMap(
    city: String,
    modifier: Modifier = Modifier,
    selected: String? = null,
    mine: Collection<String> = emptyList(),
    pulse: Map<String, AreaPulse> = emptyMap(),
    labels: Boolean = true,
    credit: Boolean = true,
    /** Starts close in on this area instead of on the whole city: a corner of the map, for a small space. */
    near: String? = null,
    onSelect: ((Area) -> Unit)? = null,
) {
    val sheet = remember(city) { Sheet(city) }
    val ground = remember(sheet) { Ground(sheet) }
    val measure = rememberTextMeasurer()
    val style = Ty.caption.copy(fontSize = 11.sp, fontWeight = FontWeight.Medium)
    // Measured the first time each is shown: laying out sixty names at once held up the screen.
    val names = remember(city, style, LocalDensity.current) { HashMap<String, TextLayoutResult>() }
    fun name(a: Area) = names.getOrPut(a.id) { measure.measure(a.name, style) }

    // Zoom 1 fits the whole city. The middle is in the sheet's own units, so it survives a resize.
    val start = sheet.spots[near]
    var zoom by remember(city, near) { mutableFloatStateOf(if (start == null) 1f else 3.4f) }
    var middle by remember(city, near) { mutableStateOf(start ?: sheet.frame.center) }
    var fit by remember { mutableFloatStateOf(1f) }
    val pick by rememberUpdatedState(onSelect)

    // The first time it's seen, the light comes up from where you are and spreads over the city.
    var seen by rememberSaveable(city) { mutableStateOf(false) }
    val wave = remember(city) { Animatable(if (seen) 1f else 0f) }
    LaunchedEffect(city) {
        seen = true
        wave.animateTo(1f, tween(1100, easing = LinearEasing))
    }
    val source = start ?: sheet.spots[mine.firstOrNull()] ?: sheet.spots[pulse.values.maxByOrNull { it.people }?.area] ?: sheet.frame.center
    val mark = remember(city) { Animatable(1f) }
    LaunchedEffect(selected) {
        if (selected == null) return@LaunchedEffect
        mark.snapTo(0f)
        mark.animateTo(1f, tween(420, easing = Emphasized))
    }

    // Glides to what's chosen, and back out to the whole city when nothing is.
    LaunchedEffect(city, selected) {
        if (start != null) return@LaunchedEffect
        val to = sheet.spots[selected] ?: sheet.frame.center
        val zoomTo = if (selected == null) 1f else maxOf(zoom, 2.6f)
        val from = middle
        val zoomFrom = zoom
        if (from == to && zoomFrom == zoomTo) return@LaunchedEffect
        Animatable(0f).animateTo(1f, tween(620, easing = Glide)) {
            middle = from + (to - from) * value
            zoom = zoomFrom + (zoomTo - zoomFrom) * value
        }
    }

    val gestures = if (onSelect == null) Modifier else Modifier
        .pointerInput(sheet) {
            detectTransformGestures { at, pan, pinch, _ ->
                val centre = Offset(size.width / 2f, size.height / 2f)
                val under = middle + (at - centre) / (fit * zoom)
                zoom = (zoom * pinch).coerceIn(1f, 9f)
                // What's under the fingers stays under them.
                val next = under - (at - centre) / (fit * zoom) - pan / (fit * zoom)
                val f = sheet.frame
                middle = Offset(next.x.coerceIn(f.left, f.right), next.y.coerceIn(f.top, f.bottom))
            }
        }
        .pointerInput(sheet) {
            detectTapGestures { at ->
                val scale = fit * zoom
                val here = middle + (at - Offset(size.width / 2f, size.height / 2f)) / scale
                val near = sheet.areas.minByOrNull { (sheet.spots.getValue(it.id) - here).getDistanceSquared() } ?: return@detectTapGestures
                if ((sheet.spots.getValue(near.id) - here).getDistance() * scale < 34.dp.toPx()) pick?.invoke(near)
            }
        }

    Box(modifier.clipToBounds().clearAndSetSemantics { contentDescription = "Map of ${Cities[city]?.name}" }) {
        Canvas(Modifier.fillMaxSize().then(gestures)) {
            val pad = if (onSelect == null) 14.dp.toPx() else 30.dp.toPx()
            fit = min((size.width - pad * 2) / sheet.frame.width, (size.height - pad * 2) / sheet.frame.height)
            val scale = fit * zoom
            val centre = Offset(size.width / 2f, size.height / 2f)
            // Too small to hold a map: nothing to draw, and no picture can be made of no size.
            if (scale <= 0f) return@Canvas
            drawImage(ground.picture(IntSize(ceil(size.width).toInt(), ceil(size.height).toInt()), this, centre, middle, scale))
            fun screen(id: String) = centre + (sheet.spots.getValue(id) - middle) * scale
            // How far there is to spread is what's on screen, so a corner of the map takes as long as all of it.
            val far = hypot(size.width, size.height) * 0.6f / scale
            fun lit(id: String) = if (wave.value >= 1f) 1f else ((wave.value * 1.35f - (sheet.spots.getValue(id) - source).getDistance() / far) / 0.35f).coerceIn(0f, 1f)
            sheet.areas.forEach { a -> light(screen(a.id), pulse[a.id], a.id in mine, if (a.id == selected) mark.value else 0f, zoom, lit(a.id)) }
            val told = ((wave.value - 0.45f) / 0.55f).coerceIn(0f, 1f)
            if (labels && told > 0f) nameAreas(sheet.areas, ::screen, ::name, pulse, mine, selected, zoom, if (credit) Size(200.dp.toPx() * fontScale, 24.dp.toPx() * fontScale) else Size.Zero, told)
        }
        if (credit) Text("© OpenStreetMap contributors", style = Ty.caption.copy(fontSize = 9.sp), color = Palette.Label3, modifier = Modifier.align(Alignment.BottomEnd).padding(horizontal = 10.dp, vertical = 5.dp))
    }
}

/**
 * One neighbourhood's point of light, [lit] so far (0 to 1) as the light spreads over the map.
 * Flat circles: a gradient for each of sixty places, every frame, is what a cheap phone chokes on.
 */
private fun DrawScope.light(at: Offset, p: AreaPulse?, mine: Boolean, chosen: Float, zoom: Float, lit: Float) {
    if (lit <= 0f || at.x < -60f || at.y < -60f || at.x > size.width + 60f || at.y > size.height + 60f) return
    // Comes on a touch bigger than it stays.
    val grow = (1f + (zoom - 1f) * 0.12f) * (lit + 0.55f * sin(lit * PI.toFloat()))
    val plans = p?.plans ?: 0
    val chores = p?.chores ?: 0
    // Somewhere with something on answers with a ring, as the light gets to it.
    if (lit < 1f && plans + chores > 0) drawCircle((if (plans > 0) Palette.Accent else Day.Sky).copy(alpha = 0.7f * (1f - lit)), (6f + 26f * lit).dp.toPx(), at, style = Stroke(1.5.dp.toPx()))
    // People around: warmth, not a number.
    if (p != null && p.people > 0) drawCircle(Palette.Accent.copy(alpha = 0.10f * lit), (8f + min(p.people, 60) * 0.16f).dp.toPx() * grow, at)
    if (plans > 0) drawCircle(Palette.Accent.copy(alpha = 0.28f * lit), (6f + min(plans, 6) * 0.9f).dp.toPx() * grow, at)
    val dot = (if (plans > 0) 3.8f else 2f).dp.toPx() * grow
    drawCircle(if (plans > 0) Palette.Glow else if (chores > 0) Day.Sky else Palette.Label.copy(alpha = 0.5f), if (chores > 0 && plans == 0) dot * 1.6f else dot, at)
    if (chores > 0) {
        val r = 7.dp.toPx() * grow
        drawArc(Day.Sky, -85f, 80f * lit, false, at - Offset(r, r), Size(r * 2, r * 2), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
    }
    if (mine) drawCircle(Palette.Accent, 6.5.dp.toPx() * grow, at, style = Stroke(1.5.dp.toPx()))
    // Closes in on the place you chose.
    if (chosen > 0f) drawCircle(Palette.Label.copy(alpha = chosen), (15f + 26f * (1f - chosen)).dp.toPx(), at, style = Stroke(2.dp.toPx()))
}

/** As many names as fit without touching: what's chosen, yours, what's on, then the rest. */
private fun DrawScope.nameAreas(areas: List<Area>, screen: (String) -> Offset, name: (Area) -> TextLayoutResult, pulse: Map<String, AreaPulse>, mine: Collection<String>, selected: String?, zoom: Float, credit: Size, told: Float) {
    val taken = ArrayList<Rect>()
    if (credit != Size.Zero) taken += Rect(Offset(size.width - credit.width, size.height - credit.height), credit)
    val gap = 3.dp.toPx()
    fun lit(id: String) = (pulse[id]?.let { it.plans + it.chores } ?: 0) > 0
    // The lights themselves: a name never covers one.
    val dots = areas.map { a -> a.id to Rect(screen(a.id), (if (a.id in mine || lit(a.id)) 6 else 2).dp.toPx()) }
    val first = areas.sortedByDescending { a -> (if (a.id == selected) 1000 else 0) + (if (a.id in mine) 100 else 0) + ((pulse[a.id]?.let { it.plans * 2 + it.chores } ?: 0) * 5).coerceAtMost(60) }
    // Zoomed out, only a few: a map with fifty names on it is a list.
    val most = (10 * zoom * zoom).toInt()
    for (a in first) {
        if (taken.size > most && a.id != selected) break
        val at = screen(a.id)
        if (at.x < 0 || at.y < 0 || at.x > size.width || at.y > size.height) continue
        val t = name(a)
        val away = (if (a.id == selected) 21 else if (a.id in mine || lit(a.id)) 11 else 7).dp.toPx()
        val w = t.size.width.toFloat()
        val h = t.size.height.toFloat()
        val spot = listOf(Offset(at.x + away, at.y - h / 2), Offset(at.x - away - w, at.y - h / 2), Offset(at.x - w / 2, at.y + away), Offset(at.x - w / 2, at.y - away - h))
            .firstOrNull { o ->
                val r = Rect(o, Size(w, h)).inflate(gap)
                r.left >= 0 && r.top >= 0 && r.right <= size.width && r.bottom <= size.height && taken.none { it.overlaps(r) } && dots.none { (id, d) -> id != a.id && d.overlaps(r) }
            } ?: continue
        taken += Rect(spot, Size(w, h)).inflate(gap)
        drawText(t, if (a.id == selected || a.id in mine) Palette.Label else Palette.Label2, spot, alpha = if (told >= 1f) Float.NaN else told)
    }
}
