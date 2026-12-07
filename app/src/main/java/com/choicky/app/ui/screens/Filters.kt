package com.choicky.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.choicky.app.net.SocialActions
import com.choicky.app.net.SocialState
import com.choicky.app.ui.Device
import com.choicky.app.ui.components.BarButton
import com.choicky.app.ui.components.Cell
import com.choicky.app.ui.components.Chip
import com.choicky.app.ui.components.ChipFlow
import com.choicky.app.ui.components.Footer
import com.choicky.app.ui.components.Gap
import com.choicky.app.ui.components.Group
import com.choicky.app.ui.components.Header
import com.choicky.app.ui.components.NavBar
import com.choicky.app.ui.components.Shapes
import com.choicky.app.ui.theme.Palette
import com.choicky.app.ui.theme.Ty
import com.choicky.core.social.Gender
import com.choicky.core.social.LookingFor
import com.choicky.core.social.Religion
import com.choicky.core.social.SocialLimits
import kotlin.math.abs
import kotlin.math.roundToInt

private const val AGE_TOP = 80

/** Who shows up in Discover. Saved when you tap Done; every filter applies both ways. */
@Composable
fun FiltersView(social: SocialState, actions: SocialActions, device: Device, onDone: () -> Unit) {
    var f by remember(social.filters) { mutableStateOf(social.filters) }
    val city = social.me?.profile?.city?.let(::cityName) ?: "Your city"
    Column(Modifier.fillMaxWidth()) {
        NavBar("Filters", trailing = {
            BarButton("Done", bold = true, enabled = f.genders.isNotEmpty()) {
                if (f != social.filters) actions.saveFilters(f)
                onDone()
            }
        })
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
            Header("Location")
            Group {
                Cell("City", value = city, subtitle = "Change it in your profile")
                Cell(
                    "Distance from",
                    value = if (social.me?.located == true) "My location" else "City centre",
                    divider = false,
                    onClick = { device.locate { loc -> if (loc != null) actions.setLocation(loc) } },
                )
            }
            Footer(if (social.me?.located == true) "Tap to update your location. It's rounded to about 1 km." else "Tap to use your location instead. It's rounded to about 1 km.")

            Header("Show me")
            ChipFlow {
                Gender.entries.forEach { g ->
                    val on = g in f.genders
                    Chip(g.plural, on) { f = f.copy(genders = if (on) f.genders - g else f.genders + g) }
                }
            }

            Header("Age")
            Row(Modifier.padding(horizontal = 4.dp)) {
                Text("Between", style = Ty.body, color = Palette.Label2, modifier = Modifier.weight(1f))
                Text("${f.ageMin} and ${if (f.ageMax >= AGE_TOP) "$AGE_TOP+" else f.ageMax}", style = Ty.headline, color = Palette.Label)
            }
            Gap(8.dp)
            AgeRange(f.ageMin, f.ageMax.coerceAtMost(AGE_TOP)) { lo, hi -> f = f.copy(ageMin = lo, ageMax = if (hi >= AGE_TOP) SocialLimits.MAX_AGE else hi) }

            Header("Distance")
            ChipFlow {
                Chip("Anywhere in $city", f.maxKm == null) { f = f.copy(maxKm = null) }
                SocialLimits.DISTANCES.forEach { km -> Chip("$km km", f.maxKm == km) { f = f.copy(maxKm = km) } }
            }

            Header("Looking for")
            ChipFlow {
                Chip("Anyone", f.lookingFor.isEmpty()) { f = f.copy(lookingFor = emptyList()) }
                LookingFor.entries.forEach { l ->
                    val on = l in f.lookingFor
                    Chip(l.short, on) { f = f.copy(lookingFor = if (on) f.lookingFor - l else f.lookingFor + l) }
                }
            }

            Header("Religion")
            ChipFlow {
                Chip("Any", f.religions.isEmpty()) { f = f.copy(religions = emptyList()) }
                Religion.entries.forEach { r ->
                    val on = r in f.religions
                    Chip(r.label, on) { f = f.copy(religions = if (on) f.religions - r else f.religions + r) }
                }
            }
            Footer("Filters work both ways: you only see people whose own filters include you. Picking a religion hides people who didn't share theirs.")
        }
    }
}

/** Two thumbs on one track. Touch anywhere: the nearer thumb jumps there and follows. Ticks on each year. */
@Composable
fun AgeRange(low: Int, high: Int, modifier: Modifier = Modifier, onChange: (Int, Int) -> Unit) {
    val min = SocialLimits.MIN_AGE
    val max = AGE_TOP
    val haptics = LocalHapticFeedback.current
    val current by rememberUpdatedState(low to high)
    val change by rememberUpdatedState(onChange)
    BoxWithConstraints(modifier.fillMaxWidth().height(32.dp)) {
        val density = LocalDensity.current
        val thumb = 28.dp
        val half = with(density) { thumb.toPx() / 2f }
        val trackPx = with(density) { (maxWidth - thumb).toPx() }
        fun xOf(v: Int) = (v - min) / (max - min).toFloat() * trackPx
        fun valueAt(x: Float) = (min + ((x - half) / trackPx).coerceIn(0f, 1f) * (max - min)).roundToInt()

        val input = Modifier.pointerInput(trackPx) {
            awaitEachGesture {
                val down = awaitFirstDown()
                val (lo0, hi0) = current
                val x0 = down.position.x - half
                // The nearer thumb; when they touch, the direction of the touch decides.
                val lowThumb = if (lo0 == hi0) x0 < xOf(lo0) else abs(x0 - xOf(lo0)) <= abs(x0 - xOf(hi0))
                fun move(x: Float) {
                    val (lo, hi) = current
                    val v = valueAt(x)
                    val next = if (lowThumb) v.coerceAtMost(hi) to hi else lo to v.coerceAtLeast(lo)
                    if (next != current) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        change(next.first, next.second)
                    }
                }
                move(down.position.x)
                drag(down.id) { c ->
                    c.consume()
                    move(c.position.x)
                }
            }
        }
        Box(input.fillMaxWidth().height(32.dp), contentAlignment = Alignment.CenterStart) {
            Box(Modifier.padding(horizontal = thumb / 2).fillMaxWidth().height(4.dp).clip(Shapes.Capsule).background(Palette.Surface3))
            val loX = with(density) { xOf(low).toDp() }
            val hiX = with(density) { xOf(high).toDp() }
            Box(Modifier.offset(x = loX + thumb / 2).width(hiX - loX).height(4.dp).clip(Shapes.Capsule).background(Palette.Accent))
            Box(Modifier.offset(x = loX).size(thumb).clip(CircleShape).background(Color.White))
            Box(Modifier.offset(x = hiX).size(thumb).clip(CircleShape).background(Color.White))
        }
    }
}
