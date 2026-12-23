package com.choicky.app.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.choicky.app.ui.components.Chip
import com.choicky.app.ui.components.Gap
import com.choicky.app.ui.components.Group
import com.choicky.app.ui.components.HGap
import com.choicky.app.ui.components.Shapes
import com.choicky.app.ui.components.arrive
import com.choicky.app.ui.components.groupFill
import com.choicky.app.ui.components.rim
import com.choicky.app.ui.theme.Palette
import com.choicky.app.ui.theme.Ty
import com.choicky.core.social.Passport
import com.choicky.core.social.Spark
import com.choicky.core.social.Sparks
import com.choicky.core.social.Stamp

/** What a spark needs next, in a line. */
fun sparkLine(s: Spark): String {
    val more = Sparks.NEEDED - s.interested
    val need = if (more == 1) "One more makes a group." else "$more more make a group."
    return when {
        s.ready && s.mine -> "${s.interested} of you are in. Pick a time and it's a plan."
        s.ready -> "${s.interested} people are in. Join them, or host it."
        s.mine && s.interested <= 1 -> "You're in. $need"
        s.interested == 0 -> "${s.people} people here are into it. Nobody's hosting."
        else -> "${s.interested} in. $need"
    }
}

/**
 * Plans that could happen: hobbies people here share and nobody is hosting. Saying "I'm in" costs
 * nothing and shows nobody's name; at three there's a group, and hosting is only picking a time.
 */
@Composable
fun SparkList(sparks: List<Spark>, onSet: (String, Boolean) -> Unit, onHost: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        sparks.forEachIndexed { i, s -> SparkCard(s, Modifier.arrive(i, distance = 12.dp), { onSet(s.hobby, it) }, { onHost(s.hobby) }) }
    }
}

@Composable
private fun SparkCard(s: Spark, modifier: Modifier, onSet: (Boolean) -> Unit, onHost: () -> Unit) {
    val glow by animateFloatAsState(if (s.ready) 1f else 0f, tween(500), label = "ready")
    Column(
        modifier.fillMaxWidth().clip(Shapes.Group).background(groupFill).background(Palette.Accent.copy(alpha = 0.10f * glow))
            .rim(Shapes.Group, strong = s.ready).padding(start = 18.dp, end = 14.dp, top = 14.dp, bottom = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(hobbyName(s.hobby), style = Ty.title2, color = Palette.Label)
                Text(sparkLine(s), style = Ty.footnote, color = Palette.Label2)
            }
            HGap(12.dp)
            Seats(s.interested, s.mine)
        }
        Gap(12.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Chip(if (s.mine) "You're in" else "I'm in", selected = s.mine) { onSet(!s.mine) }
            Chip("Host it", selected = false, onClick = onHost)
        }
    }
}

/** The group so far: a ring for each of the three places, filled as people come in. Yours is lit. */
@Composable
private fun Seats(interested: Int, mine: Boolean) {
    val filled = interested.coerceAtMost(Sparks.NEEDED)
    Row(Modifier.clearAndSetSemantics { }, horizontalArrangement = Arrangement.spacedBy((-7).dp)) {
        repeat(Sparks.NEEDED) { i ->
            val on by animateFloatAsState(if (i < filled) 1f else 0f, spring(dampingRatio = 0.5f, stiffness = 300f), label = "seat")
            val color = if (mine && i == 0) Palette.Glow else Palette.Accent
            Canvas(Modifier.size(26.dp)) {
                val r = size.minDimension / 2f - 1.5.dp.toPx()
                drawCircle(color.copy(alpha = 0.55f * on.coerceIn(0f, 1f)), r * (0.6f + 0.4f * on))
                drawCircle(color.copy(alpha = 0.35f + 0.65f * on.coerceIn(0f, 1f)), r, style = Stroke(1.5.dp.toPx()))
            }
        }
    }
}

/**
 * What you've done off the phone: a stamp for each hobby you turned up for, from plans other
 * people saw you at. No points and no streak: it only ever grows, and nobody else sees it.
 */
@Composable
fun PassportCard(p: Passport?, onPlans: () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(Shapes.Group).background(groupFill).rim(Shapes.Group).padding(18.dp)) {
        if (p == null || p.plans == 0) {
            Text("No stamps yet", style = Ty.title2, color = Palette.Label)
            Gap(4.dp)
            Text("Go to a plan and say who came. Once others say they saw you, its hobby is stamped here.", style = Ty.footnote, color = Palette.Label2)
            Gap(12.dp)
            Chip("Find a plan", selected = false, onClick = onPlans)
            return@Column
        }
        Row(Modifier.fillMaxWidth()) {
            Figure(p.plans, if (p.plans == 1) "plan" else "plans", Modifier.weight(1f))
            Figure(p.people, if (p.people == 1) "person met" else "people met", Modifier.weight(1f))
            Figure(p.hosted, "hosted", Modifier.weight(1f))
        }
        Gap(16.dp)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            p.stamps.forEachIndexed { i, s -> StampMark(s, i) }
        }
    }
}

@Composable
private fun Figure(n: Int, label: String, modifier: Modifier) {
    Column(modifier.semantics(mergeDescendants = true) { }) {
        Text("$n", style = Ty.title1, color = Palette.Label)
        Text(label, style = Ty.footnote, color = Palette.Label2)
    }
}

/** A hobby's stamp: the logo's two rings pressed a little crooked, with how many times inside. */
@Composable
private fun StampMark(s: Stamp, index: Int) {
    val name = hobbyName(s.hobby)
    Column(
        Modifier.width(84.dp).clearAndSetSemantics { contentDescription = "$name, ${s.times} ${if (s.times == 1) "time" else "times"}" },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(72.dp).graphicsLayer { rotationZ = ((index * 37) % 23 - 11).toFloat() }, contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val r = size.minDimension / 2f - 2.dp.toPx()
                drawCircle(Palette.Accent.copy(alpha = 0.10f), r)
                drawCircle(Palette.Accent.copy(alpha = 0.9f), r, style = Stroke(2.dp.toPx()))
                drawCircle(Palette.Clay.copy(alpha = 0.8f), r * 0.82f, style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))))
            }
            Text(if (s.times > 1) "×${s.times}" else name.take(1), style = Ty.title2.copy(fontStyle = FontStyle.Italic), color = Palette.Glow)
        }
        Gap(6.dp)
        Text(name, style = Ty.caption, color = Palette.Label2, textAlign = TextAlign.Center, maxLines = 2)
    }
}
