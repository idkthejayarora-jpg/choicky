package com.choicky.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.choicky.app.ui.theme.LocalDisplayFont
import com.choicky.app.ui.theme.Palette
import kotlinx.coroutines.launch

/** Frosted glass panel with a light top-edge stroke: the base surface of the whole UI. */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    accent: Color? = null,
    shape: Shape = RoundedCornerShape(24.dp),
    padding: Dp = 18.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val border = Brush.verticalGradient(
        listOf((accent ?: Color.White).copy(alpha = if (accent != null) 0.55f else 0.22f), Color.White.copy(alpha = 0.04f)),
    )
    Column(
        modifier
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Palette.GlassTop, Palette.GlassBottom)))
            .background(Palette.Night1.copy(alpha = 0.35f))
            .border(1.dp, border, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(padding),
        content = content,
    )
}

/** Primary call to action: gradient fill with a soft neon bloom. */
@Composable
fun NeonButton(
    text: String,
    modifier: Modifier = Modifier,
    brush: Brush = Palette.heroGradient,
    glow: Color = Palette.Sakura,
    enabled: Boolean = true,
    sub: String? = null,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier
            .drawBehind {
                if (enabled) {
                    for (i in 1..3) {
                        val spread = i * 5.dp.toPx()
                        drawRoundRect(
                            glow.copy(alpha = 0.12f / i),
                            topLeft = Offset(-spread, -spread + 4.dp.toPx()),
                            size = Size(size.width + spread * 2, size.height + spread * 2),
                            cornerRadius = CornerRadius(18.dp.toPx() + spread),
                        )
                    }
                }
            }
            .clip(shape)
            .background(if (enabled) brush else Brush.linearGradient(listOf(Color(0xFF3A3358), Color(0xFF2C2646))))
            .border(1.dp, Color.White.copy(alpha = if (enabled) 0.35f else 0.08f), shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = if (sub != null) 10.dp else 15.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text.uppercase(),
                style = MaterialTheme.typography.labelLarge,
                color = if (enabled) Palette.Night0 else Palette.TextMuted,
                textAlign = TextAlign.Center,
            )
            if (sub != null) {
                Text(sub, style = MaterialTheme.typography.bodySmall, color = if (enabled) Palette.Night0.copy(alpha = 0.75f) else Palette.TextMuted)
            }
        }
    }
}

/** Secondary action: outlined glass. */
@Composable
fun GhostButton(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Palette.Text,
    enabled: Boolean = true,
    sub: String? = null,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier
            .clip(shape)
            .background(Color.White.copy(alpha = if (enabled) 0.06f else 0.02f))
            .border(1.dp, color.copy(alpha = if (enabled) 0.45f else 0.12f), shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = if (sub != null) 9.dp else 13.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(text, style = MaterialTheme.typography.titleSmall, color = if (enabled) color else Palette.TextMuted, textAlign = TextAlign.Center)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = Palette.TextMuted, textAlign = TextAlign.Center)
        }
    }
}

/** Press-and-hold to confirm. Used for anything you might regret (abandoning a session). */
@Composable
fun HoldButton(text: String, modifier: Modifier = Modifier, color: Color = Palette.Danger, holdMillis: Int = 1800, onConfirm: () -> Unit) {
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier
            .clip(shape)
            .border(1.dp, color.copy(alpha = 0.5f), shape)
            .drawWithContent {
                drawRect(color.copy(alpha = 0.25f), size = Size(size.width * progress.value, size.height))
                drawContent()
            }
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    val job = scope.launch {
                        progress.animateTo(1f, tween(holdMillis, easing = LinearEasing))
                        onConfirm()
                    }
                    tryAwaitRelease()
                    job.cancel()
                    scope.launch { progress.animateTo(0f, tween(200)) }
                })
            }
            .padding(horizontal = 16.dp, vertical = 13.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.titleSmall, color = color)
    }
}

/** A kanji seal in a glowing ring: the visual signature for stats, tabs and districts. */
@Composable
fun KanjiSeal(kanji: String, color: Color, modifier: Modifier = Modifier, size: Dp = 44.dp, filled: Boolean = false) {
    Box(
        modifier
            .size(size)
            .drawBehind {
                drawCircle(Brush.radialGradient(listOf(color.copy(alpha = if (filled) 0.55f else 0.28f), Color.Transparent)), radius = this.size.minDimension * 0.75f)
            }
            .clip(CircleShape)
            .background(if (filled) color.copy(alpha = 0.22f) else Palette.Night0.copy(alpha = 0.5f))
            .border(1.5.dp, Brush.sweepGradient(listOf(color, color.copy(alpha = 0.2f), color)), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(kanji, color = color, fontSize = (size.value * 0.46f).sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun Pill(text: String, color: Color, modifier: Modifier = Modifier, filled: Boolean = false) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier
            .clip(shape)
            .background(color.copy(alpha = if (filled) 0.9f else 0.14f))
            .border(1.dp, color.copy(alpha = 0.5f), shape)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(text, style = MaterialTheme.typography.labelMedium, color = if (filled) Palette.Night0 else color)
    }
}

/** Ki currency chip with a spinning diamond glint. */
@Composable
fun KiChip(ki: Int, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "ki")
    val glint by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(2600, easing = LinearEasing)), label = "glint")
    val shape = RoundedCornerShape(50)
    Row(
        modifier
            .clip(shape)
            .background(Palette.Night0.copy(alpha = 0.6f))
            .border(1.dp, Brush.horizontalGradient(listOf(Palette.Cyan, Palette.Violet)), shape)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(14.dp).drawBehind {
                val w = size.width
                val squash = 0.55f + 0.45f * kotlin.math.abs(kotlin.math.cos(glint * Math.PI.toFloat()))
                val path = androidx.compose.ui.graphics.Path().apply {
                    moveTo(w / 2, 0f)
                    lineTo(w / 2 + w / 2 * squash, size.height / 2)
                    lineTo(w / 2, size.height)
                    lineTo(w / 2 - w / 2 * squash, size.height / 2)
                    close()
                }
                drawPath(path, Brush.linearGradient(listOf(Color.White, Palette.Cyan, Palette.Violet)))
            },
        )
        Spacer(Modifier.width(6.dp))
        Text("$ki", style = MaterialTheme.typography.labelLarge, color = Palette.Text)
        Spacer(Modifier.width(3.dp))
        Text("KI", style = MaterialTheme.typography.labelSmall, color = Palette.Cyan)
    }
}

@Composable
fun SectionHeader(kanji: String, title: String, color: Color = Palette.Sakura, modifier: Modifier = Modifier, trailing: @Composable (() -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(top = 8.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(kanji, color = color, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(10.dp))
        Text(title.uppercase(), style = MaterialTheme.typography.labelLarge, color = Palette.Text)
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f).height(1.dp).background(Brush.horizontalGradient(listOf(color.copy(alpha = 0.6f), Color.Transparent))))
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
}

@Composable
fun BigNumber(value: String, label: String, modifier: Modifier = Modifier, color: Color = Palette.Text, align: Alignment.Horizontal = Alignment.Start) {
    Column(modifier, horizontalAlignment = align) {
        Text(value, color = color, fontFamily = LocalDisplayFont.current, fontWeight = FontWeight.Bold, fontSize = 28.sp)
        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = Palette.TextMuted)
    }
}

@Composable
fun CenteredBox(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(modifier, contentAlignment = Alignment.Center, content = content)
}

@Composable
fun Gap(h: Dp) = Spacer(Modifier.height(h))

@Composable
fun RowGap(w: Dp) = Spacer(Modifier.width(w))

val SpacedRow = Arrangement.spacedBy(10.dp)

fun formatMinutes(minutes: Int): String = when {
    minutes < 60 -> "${minutes}m"
    minutes % 60 == 0 -> "${minutes / 60}h"
    else -> "${minutes / 60}h ${minutes % 60}m"
}

fun formatClock(totalSeconds: Long): String {
    val s = totalSeconds.coerceAtLeast(0)
    val m = s / 60
    val sec = s % 60
    return if (m >= 60) "${m / 60}:${(m % 60).toString().padStart(2, '0')}:${sec.toString().padStart(2, '0')}"
    else "${m.toString().padStart(2, '0')}:${sec.toString().padStart(2, '0')}"
}
