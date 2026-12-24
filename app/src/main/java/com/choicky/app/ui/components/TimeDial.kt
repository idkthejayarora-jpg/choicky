package com.choicky.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.choicky.app.ui.theme.Palette
import com.choicky.app.ui.theme.Ty
import com.choicky.core.ClockFace
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.launch

/*
 * Choosing when, on the things people already tell the time with: a clock face you turn, and a
 * strip of a calendar. The face is the same one a chore's slip carries.
 */

private enum class Grip { Hand, Length }

// The face, on a square of 300: where the hours sit, and the minutes inside them.
private const val FACE = 300f
private const val HOURS = 122f
private const val KNOB = 21f
private const val MINUTES = 79f
private const val HANDLE = 12f

/**
 * A clock you set by hand, to the nearest [step] between [from] and [to]. Take the knob and turn
 * it, on past twelve for the other half of the day; or tap an hour. With [lengths] there's a
 * second ring, the minutes, where the stretch of time you mean is drawn as it falls: pull its end
 * to change [length]. Dragging anywhere else still scrolls the page.
 */
@Composable
fun TimeDial(
    minutes: Int,
    modifier: Modifier = Modifier,
    step: Int = 15,
    from: Int = 0,
    to: Int = 24 * 60 - step,
    length: Int = 0,
    lengths: List<Int> = emptyList(),
    onLength: (Int) -> Unit = {},
    onChange: (Int) -> Unit,
) {
    val light = LocalLight.current
    val face = groupFill
    val track = controlFill
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var held by remember { mutableStateOf<Grip?>(null) }
    // Angles, not times, so a tap across the face goes the short way there.
    // The first time, the hand comes round to the time: it's a clock, and it turns.
    var wound by rememberSaveable { mutableStateOf(false) }
    val back = if (wound) 0f else 80f
    val hour = remember { Animatable(minutes / 2f - back) }
    val minute = remember { Animatable(minutes * 6f - back * 1.5f) }
    val span = remember { Animatable(if (wound) length.toFloat() else 0f) }
    LaunchedEffect(minutes, held) {
        if (held == Grip.Hand) return@LaunchedEffect
        val settle = if (wound) spring<Float>(dampingRatio = 0.85f, stiffness = 420f) else spring(dampingRatio = 0.72f, stiffness = 90f)
        wound = true
        launch { minute.animateTo(minute.value + ClockFace.turn(minute.value, minutes * 6f), settle) }
        hour.animateTo(hour.value + ClockFace.turn(hour.value, minutes / 2f), settle)
    }
    // It fills your finger while you have hold of it.
    val grab = animateFloatAsState(if (held == Grip.Hand) 1f else 0f, spring(dampingRatio = 0.6f, stiffness = 600f), label = "grab")
    val pinch = animateFloatAsState(if (held == Grip.Length) 1f else 0f, spring(dampingRatio = 0.6f, stiffness = 600f), label = "pinch")
    LaunchedEffect(length, held) { if (held != Grip.Length) span.animateTo(length.toFloat(), spring(dampingRatio = 0.8f, stiffness = if (span.value == 0f) 110f else 420f)) }

    val now by rememberUpdatedState(minutes)
    val long by rememberUpdatedState(length)
    val first by rememberUpdatedState(from)
    val last by rememberUpdatedState(to)
    val set by rememberUpdatedState(onChange)
    val stretch by rememberUpdatedState(onLength)
    fun choose(m: Int) {
        if (m == now) return
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        set(m)
    }
    fun chooseLength(m: Int) {
        if (m == long) return
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        stretch(m)
    }

    val gestures = Modifier.pointerInput(lengths) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val middle = Offset(size.width / 2f, size.height / 2f)
            val u = size.width / FACE
            fun angle(p: Offset) = ClockFace.angle(p.x - middle.x, p.y - middle.y)
            fun apart(p: Offset, angle: Float, radius: Float) = (p - middle - direction(angle) * (radius * u)).getDistance() / u
            val toHand = apart(down.position, hour.value, HOURS)
            val toEnd = if (lengths.isEmpty()) Float.MAX_VALUE else apart(down.position, minute.value + span.value * 6f, MINUTES)
            val grip = when {
                toEnd < 26f && toEnd < toHand -> Grip.Length
                toHand < 36f -> Grip.Hand
                else -> null
            }
            if (grip == null) {
                // Not on a handle: a tap goes there, and anything longer belongs to the page.
                val up = waitForUpOrCancellation() ?: return@awaitEachGesture
                val far = (up.position - middle).getDistance() / u
                when {
                    far > (if (lengths.isEmpty()) 80f else 100f) && far < 156f -> choose(ClockFace.tapped(angle(up.position), now, step, first, last))
                    lengths.isNotEmpty() && far > 60f && far <= 100f -> chooseLength(ClockFace.length((angle(up.position) - now % 60 * 6f + 360f) % 360f / 6f, lengths))
                }
                return@awaitEachGesture
            }
            down.consume()
            held = grip
            var at = angle(down.position)
            var raw = if (grip == Grip.Hand) now.toFloat() else long.toFloat()
            try {
                drag(down.id) { change ->
                    change.consume()
                    val next = angle(change.position)
                    val turned = ClockFace.turn(at, next)
                    at = next
                    if (grip == Grip.Hand) {
                        // The finger can go a little past the end and come straight back.
                        raw = (raw + turned * 2f).coerceIn(first - 60f, last + 60f)
                        val shown = raw.coerceIn(first.toFloat(), last.toFloat())
                        scope.launch { hour.snapTo(shown / 2f); minute.snapTo(shown * 6f) }
                        choose(ClockFace.snap(raw, step, first, last))
                    } else {
                        raw = (raw + turned / 6f).coerceIn(lengths.first() - 5f, lengths.last() + 5f)
                        val shown = raw.coerceIn(lengths.first().toFloat(), lengths.last().toFloat())
                        scope.launch { span.snapTo(shown) }
                        chooseLength(lengths.minBy { abs(it - raw) })
                    }
                }
            } finally {
                held = null
            }
        }
    }

    val measure = rememberTextMeasurer(cacheSize = 0)
    val density = LocalDensity.current
    val numeral = Ty.callout.copy(fontWeight = FontWeight.Medium)
    BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val side = minOf(maxWidth, 304.dp)
        val u = side / FACE
        val numbers = remember(side, numeral, density) {
            val style = numeral.copy(fontSize = with(density) { (u * 17f).toSp() }, lineHeight = with(density) { (u * 20f).toSp() })
            List(12) { measure.measure(if (it == 0) "12" else "$it", style) }
        }
        Box(
            Modifier.size(side).then(gestures).semantics {
                contentDescription = "Time"
                stateDescription = clockLabel(minutes)
                progressBarRangeInfo = ProgressBarRangeInfo(minutes.toFloat(), from.toFloat()..to.toFloat(), (to - from) / step - 1)
                setProgress { v -> ClockFace.snap(v, step, from, to).let { if (it != minutes) onChange(it) }; true }
            },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val s = size.width / FACE
                drawCircle(face, FACE / 2f * s)
                // The quarters, between the hours.
                for (i in 0 until 48) if (i % 4 != 0) drawCircle(Palette.Label4, 1.4f * s, center + direction(i * 7.5f) * (HOURS * s))
                val knob = center + direction(hour.value) * (HOURS * s)
                val inner = if (lengths.isEmpty()) 64f else MINUTES + 9f
                drawLine(light, center + direction(hour.value) * (inner * s), knob, 2.5f * s)
                drawCircle(light, KNOB * (1f + 0.16f * grab.value) * s, knob)
                numbers.forEachIndexed { h, t ->
                    val at = center + direction(h * 30f) * (HOURS * s)
                    val under = (at - knob).getDistance() < (KNOB - 3f) * s
                    val color = if (under) Palette.OnAccent else if (ClockFace.open(h, minutes, from, to)) Palette.Label else Palette.Label4
                    // The hours swell as the hand goes by.
                    val near = (1f - (at - knob).getDistance() / (46f * s)).coerceIn(0f, 1f)
                    scale(1f + 0.24f * near, at) { drawText(t, color, at - Offset(t.size.width / 2f, t.size.height / 2f)) }
                }
                if (lengths.isNotEmpty()) {
                    val r = MINUTES * s
                    val box = Offset(center.x - r, center.y - r)
                    drawCircle(track, r, style = Stroke(8f * s))
                    drawArc(light, minute.value % 360f - 90f, span.value * 6f, false, box, Size(r * 2, r * 2), style = Stroke(8f * s, cap = StrokeCap.Round))
                    val end = center + direction(minute.value + span.value * 6f) * r
                    drawCircle(face, (HANDLE + 3f) * s, end)
                    drawCircle(light, HANDLE * (1f + 0.25f * pinch.value) * s, end)
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    clockLabel(minutes).dropLast(3),
                    style = Ty.largeTitle.copy(fontFeatureSettings = "tnum", fontSize = with(density) { (u * (if (lengths.isEmpty()) 40f else 32f)).toSp() }, lineHeight = with(density) { (u * (if (lengths.isEmpty()) 44f else 34f)).toSp() }),
                    color = Palette.Label, maxLines = 1,
                )
                Row {
                    val other = ClockFace.otherHalf(minutes, from, to)
                    Half("am", minutes < 12 * 60, other != null, u) { other?.let(::choose) }
                    Half("pm", minutes >= 12 * 60, other != null, u) { other?.let(::choose) }
                }
                if (lengths.isNotEmpty()) Text(
                    if (length == 60) "1 hour" else "$length min",
                    style = Ty.footnote.copy(fontSize = with(density) { (u * 14f).toSp() }, lineHeight = with(density) { (u * 17f).toSp() }), color = light, maxLines = 1,
                    modifier = Modifier.semantics {
                        contentDescription = "How long"
                        stateDescription = if (length == 60) "An hour" else "$length minutes"
                        progressBarRangeInfo = ProgressBarRangeInfo(length.toFloat(), lengths.first().toFloat()..lengths.last().toFloat(), lengths.size - 2)
                        setProgress { v -> onLength(lengths.minBy { abs(it - v) }); true }
                    },
                )
            }
        }
    }
}

@Composable
private fun Half(text: String, on: Boolean, can: Boolean, u: Dp, onClick: () -> Unit) {
    val density = LocalDensity.current
    Text(
        text,
        style = Ty.headline.copy(fontSize = with(density) { (u * 15f).toSp() }, lineHeight = with(density) { (u * 19f).toSp() }),
        color = if (on) Palette.Label else if (can) Palette.Label3 else Palette.Label4,
        modifier = Modifier.chosen(on).tap(enabled = !on && can, role = Role.RadioButton, onClick = onClick).padding(horizontal = 7.dp, vertical = 5.dp),
    )
}

/** Which way [degrees] clockwise from twelve points. */
private fun direction(degrees: Float): Offset = (degrees * PI.toFloat() / 180f).let { Offset(sin(it), -cos(it)) }

/** "5:30 pm", of minutes from midnight. */
fun clockLabel(minutes: Int): String {
    val h = minutes / 60 % 24
    return "${(h + 11) % 12 + 1}:${(minutes % 60).toString().padStart(2, '0')} ${if (h < 12) "am" else "pm"}"
}

/** The coming days, as a calendar has them. */
@Composable
fun DayStrip(today: LocalDate, days: Int, selected: LocalDate, modifier: Modifier = Modifier, onSelect: (LocalDate) -> Unit) {
    val light = LocalLight.current
    val scroll = rememberScrollState()
    val density = LocalDensity.current
    val cell = 52.dp
    LaunchedEffect(Unit) { scroll.scrollTo(with(density) { (cell * (ChronoUnit.DAYS.between(today, selected).toInt() - 2).coerceAtLeast(0)).roundToPx() }) }
    Row(modifier.fillMaxWidth().horizontalScroll(scroll)) {
        repeat(days) { d ->
            val date = today.plusDays(d.toLong())
            val on = date == selected
            Column(
                Modifier.width(cell).chosen(on).tap(role = Role.RadioButton) { onSelect(date) }.clearAndSetSemantics {
                    this.selected = on
                    contentDescription = date.format(FULL_DAY)
                    onClick { onSelect(date); true }
                }.padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(if (d == 0) "Today" else date.format(SHORT_DAY), style = Ty.caption, color = if (on) Palette.Label else Palette.Label3, maxLines = 1)
                Gap(5.dp)
                Box(Modifier.size(40.dp).clip(CircleShape).background(if (on) light else Color.Transparent), contentAlignment = Alignment.Center) {
                    Text("${date.dayOfMonth}", style = Ty.headline, color = if (on) Palette.OnAccent else Palette.Label, maxLines = 1)
                }
            }
        }
    }
}

private val FULL_DAY = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ENGLISH)
private val SHORT_DAY = DateTimeFormatter.ofPattern("EEE", Locale.ENGLISH)
