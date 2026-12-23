package com.choicky.app.ui.components

import androidx.compose.animation.core.Animatable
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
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
import kotlin.math.min

/*
 * The city, drawn the way the rest of Choicky is lit: a dark room, water a shade cooler, the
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
                drawPath(sheet.water, Day.SkyDeep.copy(alpha = 0.34f), style = Stroke(1.dp.toPx() / scale, join = StrokeJoin.Round))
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
    /** Room at the top for a bar laid over the map: nothing important is drawn behind it. */
    top: Dp = 0.dp,
    /** How much of the left is left for words laid over it, 0 to 1. The sea still reaches the edge. */
    lean: Float = 0f,
    onSelect: ((Area) -> Unit)? = null,
) {
    val sheet = remember(city) { Sheet(city) }
    val ground = remember(sheet) { Ground(sheet) }
    val measure = rememberTextMeasurer()
    val style = Ty.caption.copy(fontSize = 11.sp, fontWeight = FontWeight.Medium)
    val names = remember(city, style) { sheet.areas.associate { it.id to measure.measure(it.name, style) } }

    // Zoom 1 fits the whole city. The middle is in the sheet's own units, so it survives a resize.
    var zoom by remember(city) { mutableFloatStateOf(1f) }
    var middle by remember(city) { mutableStateOf(sheet.frame.center) }
    var fit by remember { mutableFloatStateOf(1f) }
    val pick by rememberUpdatedState(onSelect)

    // Glides to what's chosen, and back out to the whole city when nothing is.
    LaunchedEffect(city, selected) {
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
                val centre = Offset(size.width / 2f, (size.height + top.toPx()) / 2f)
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
                val here = middle + (at - Offset(size.width / 2f, (size.height + top.toPx()) / 2f)) / scale
                val near = sheet.areas.minByOrNull { (sheet.spots.getValue(it.id) - here).getDistanceSquared() } ?: return@detectTapGestures
                if ((sheet.spots.getValue(near.id) - here).getDistance() * scale < 34.dp.toPx()) pick?.invoke(near)
            }
        }

    Box(modifier.clipToBounds().clearAndSetSemantics { contentDescription = "Map of ${Cities[city]?.name}" }) {
        Canvas(Modifier.fillMaxSize().then(gestures)) {
            val pad = if (onSelect == null) 14.dp.toPx() else 30.dp.toPx()
            val bar = top.toPx()
            fit = min((size.width * (1f - lean) - pad * 2) / sheet.frame.width, (size.height - bar - pad * 2) / sheet.frame.height)
            val scale = fit * zoom
            val centre = Offset(size.width * (1f + lean) / 2f, (size.height + bar) / 2f)
            // Too small to hold a map: nothing to draw, and no picture can be made of no size.
            if (scale <= 0f) return@Canvas
            drawImage(ground.picture(IntSize(ceil(size.width).toInt(), ceil(size.height).toInt()), this, centre, middle, scale))
            fun screen(id: String) = centre + (sheet.spots.getValue(id) - middle) * scale
            sheet.areas.forEach { a -> light(screen(a.id), pulse[a.id], a.id in mine, a.id == selected, zoom) }
            if (labels) nameAreas(sheet.areas, ::screen, names, pulse, mine, selected, zoom, bar, if (credit) Size(200.dp.toPx() * fontScale, 24.dp.toPx() * fontScale) else Size.Zero)
            // The bar reads over it, and the map runs out from under the bar.
            if (bar > 0f) drawRect(Brush.verticalGradient(0f to Palette.Bg.copy(alpha = 0.94f), 0.7f to Palette.Bg.copy(alpha = 0.7f), 1f to Color.Transparent, endY = bar * 1.25f), size = Size(size.width, bar * 1.25f))
        }
        if (credit) Text("© OpenStreetMap contributors", style = Ty.caption.copy(fontSize = 9.sp), color = Palette.Label3, modifier = Modifier.align(Alignment.BottomEnd).padding(horizontal = 10.dp, vertical = 5.dp))
    }
}

/** One neighbourhood's point of light. */
private fun DrawScope.light(at: Offset, p: AreaPulse?, mine: Boolean, chosen: Boolean, zoom: Float) {
    if (at.x < -60f || at.y < -60f || at.x > size.width + 60f || at.y > size.height + 60f) return
    val grow = 1f + (zoom - 1f) * 0.12f
    val plans = p?.plans ?: 0
    val chores = p?.chores ?: 0
    // People around: warmth, not a number.
    if (p != null && p.people > 0) {
        val r = (9f + min(p.people, 60) * 0.22f).dp.toPx() * grow
        drawCircle(Brush.radialGradient(listOf(Palette.Peach.copy(alpha = 0.26f), Color.Transparent), at, r), r, at)
    }
    if (plans > 0) {
        val r = (11f + min(plans, 6) * 2f).dp.toPx() * grow
        drawCircle(Brush.radialGradient(listOf(Palette.Glow.copy(alpha = 0.7f), Palette.Glow.copy(alpha = 0.14f), Color.Transparent), at, r), r, at)
    }
    val dot = (if (plans > 0) 3.6f else 2f).dp.toPx() * grow
    drawCircle(if (plans > 0) Hot else if (chores > 0) Day.Sky else Palette.Label.copy(alpha = 0.5f), if (chores > 0 && plans == 0) dot * 1.6f else dot, at)
    if (chores > 0) {
        val r = 7.dp.toPx() * grow
        drawArc(Day.Sky, -85f, 80f, false, at - Offset(r, r), Size(r * 2, r * 2), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
    }
    if (mine) drawCircle(Palette.Accent, 6.5.dp.toPx() * grow, at, style = Stroke(1.4.dp.toPx()))
    if (chosen) {
        drawCircle(Palette.Glow.copy(alpha = 0.16f), 17.dp.toPx(), at)
        drawCircle(Palette.Glow, 17.dp.toPx(), at, style = Stroke(1.6.dp.toPx()))
    }
}

/** As many names as fit without touching: what's chosen, yours, what's on, then the rest. */
private fun DrawScope.nameAreas(areas: List<Area>, screen: (String) -> Offset, names: Map<String, TextLayoutResult>, pulse: Map<String, AreaPulse>, mine: Collection<String>, selected: String?, zoom: Float, bar: Float, credit: Size) {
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
        val t = names[a.id] ?: continue
        val at = screen(a.id)
        if (at.x < 0 || at.y < bar || at.x > size.width || at.y > size.height) continue
        val away = (if (a.id == selected) 21 else if (a.id in mine || lit(a.id)) 11 else 7).dp.toPx()
        val w = t.size.width.toFloat()
        val h = t.size.height.toFloat()
        val spot = listOf(Offset(at.x + away, at.y - h / 2), Offset(at.x - away - w, at.y - h / 2), Offset(at.x - w / 2, at.y + away), Offset(at.x - w / 2, at.y - away - h))
            .firstOrNull { o ->
                val r = Rect(o, Size(w, h)).inflate(gap)
                r.left >= 0 && r.top >= bar && r.right <= size.width && r.bottom <= size.height && taken.none { it.overlaps(r) } && dots.none { (id, d) -> id != a.id && d.overlaps(r) }
            } ?: continue
        taken += Rect(spot, Size(w, h)).inflate(gap)
        drawText(t, if (a.id == selected || a.id in mine) Palette.Label else Palette.Label2, spot)
    }
}
