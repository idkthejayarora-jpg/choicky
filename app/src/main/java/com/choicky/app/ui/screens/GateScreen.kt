package com.choicky.app.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.choicky.app.ui.AppInfo
import com.choicky.app.ui.components.ActionButton
import com.choicky.app.ui.components.Atmosphere
import com.choicky.app.ui.components.Backdrop
import com.choicky.app.ui.components.ButtonKind
import com.choicky.app.ui.components.Companion
import com.choicky.app.ui.components.Gap
import com.choicky.app.ui.components.GlassCard
import com.choicky.app.ui.components.Glyph
import com.choicky.app.ui.components.HoldButton
import com.choicky.app.ui.components.KiChip
import com.choicky.app.ui.components.Material
import com.choicky.app.ui.components.MicroQuestRunner
import com.choicky.app.ui.components.PrimaryButton
import com.choicky.app.ui.components.RowGap
import com.choicky.app.ui.components.SecondaryButton
import com.choicky.app.ui.components.SpeechBubble
import com.choicky.app.ui.components.formatClock
import com.choicky.app.ui.components.formatMinutes
import com.choicky.app.ui.components.glassLayer
import com.choicky.app.ui.theme.Palette
import com.choicky.app.ui.theme.numberStyle
import com.choicky.core.Balance
import com.choicky.core.Clock
import com.choicky.core.Content
import com.choicky.core.GameEngine
import com.choicky.core.GameState
import com.choicky.core.MicroQuest
import com.choicky.core.Mood
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin

@Composable
fun GateScreen(
    state: GameState,
    clock: Clock,
    app: AppInfo?,
    appMinutesToday: Int,
    opensBefore: Int,
    onResist: () -> Unit,
    onMicroDone: (String) -> Unit,
    onBuy: (Int) -> Unit,
    onOverride: () -> Unit,
    onAbandonFocus: () -> Unit,
) {
    val focus = state.focus
    val delaySec = Balance.gateDelaySec(state.settings.gateBaseDelaySec, opensBefore)
    var remaining by remember(app?.pkg) { mutableIntStateOf(delaySec) }
    var micro by remember { mutableStateOf<MicroQuest?>(null) }
    var overrideLeft by remember { mutableIntStateOf(-1) }
    LaunchedEffect(app?.pkg) {
        while (remaining > 0) {
            delay(1000)
            remaining--
        }
    }
    LaunchedEffect(overrideLeft >= 0) {
        while (overrideLeft > 0) {
            delay(1000)
            overrideLeft--
        }
    }
    val overBudget = state.today.hollowMinutes >= state.settings.hollowBudgetMinutes
    val bedtime = GameEngine.isBedtime(state.settings, clock.hour)
    val label = app?.label ?: "this app"

    Box(Modifier.fillMaxSize()) {
        Backdrop(
            Modifier.glassLayer(0f),
            atmosphere = if (focus != null) Atmosphere.Focus else if (bedtime) Atmosphere.Night else Atmosphere.Alert,
            skyline = false,
            fog = true,
        )
        val running = micro
        if (running != null) {
            Box(Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                GlassCard(Modifier.widthIn(max = 460.dp).fillMaxWidth(), material = Material.Thick, padding = 22.dp) {
                    MicroQuestRunner(running, onDone = { onMicroDone(running.id) }, onCancel = { micro = null })
                }
            }
            return@Box
        }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 560.dp).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Gap(20.dp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (app != null) AppIcon(app, 42.dp)
                    RowGap(12.dp)
                    Column(Modifier.weight(1f)) {
                        Text(label, style = MaterialTheme.typography.titleLarge, color = Palette.Label, maxLines = 1)
                        Text("${formatMinutes(appMinutesToday)} today · visit ${opensBefore + 1}", style = MaterialTheme.typography.bodySmall, color = Palette.Label2)
                    }
                    KiChip(state.ki)
                }
                Gap(14.dp)
                Companion(stage = state.stage, mood = if (focus != null) Mood.FIRED_UP else Mood.WORRIED, size = 150.dp)
                SpeechBubble(Content.gateLine(opensBefore, focus != null, overBudget))
                Gap(16.dp)

                if (focus != null) {
                    val left = ((focus.endsAt - clock.nowMillis) / 1000).coerceAtLeast(0)
                    GlassCard(Modifier.fillMaxWidth(), accent = Palette.Blue) {
                        Text("Focus session · sealed", style = MaterialTheme.typography.labelMedium, color = Palette.Blue)
                        Text(formatClock(left), style = numberStyle(46.sp), color = Palette.Label)
                        Text("left against ${focus.bossName}. No Ki opens this Gate during a session.", style = MaterialTheme.typography.bodySmall, color = Palette.Label2)
                    }
                    Gap(14.dp)
                    PrimaryButton("Back to focus", Modifier.fillMaxWidth(), glyph = Glyph.Timer, sub = "+XP for turning back") { onResist() }
                    Gap(10.dp)
                    HoldButton("Hold to end the session early", Modifier.fillMaxWidth()) { onAbandonFocus() }
                    Gap(24.dp)
                    return@Column
                }

                PrimaryButton(
                    "Turn back",
                    Modifier.fillMaxWidth(),
                    color = Palette.Label,
                    glyph = Glyph.Back,
                    sub = Balance.resistXp(state.today.resists).let { if (it > 0) "+$it XP · +${Balance.resistKi(state.today.resists)} Ki" else "Still a win" },
                ) { onResist() }
                Gap(10.dp)
                val suggestion = Content.microQuests[Math.floorMod(opensBefore + clock.date.dayOfYear, Content.microQuests.size)]
                SecondaryButton(suggestion.text, Modifier.fillMaxWidth(), color = Palette.Mint, sub = "${suggestion.seconds}s micro-quest · +${Balance.MICRO_XP} XP") {
                    micro = suggestion
                }
                Gap(20.dp)

                if (remaining > 0) {
                    BreathRing(remaining, delaySec)
                } else {
                    Text("Still want in?", style = MaterialTheme.typography.titleSmall, color = Palette.Label2)
                    Gap(10.dp)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        for (m in listOf(5, 15)) {
                            val cost = GameEngine.allowanceCost(state, m, clock)
                            ActionButton(
                                "$m min",
                                Modifier.weight(1f),
                                kind = ButtonKind.Glass,
                                enabled = state.ki >= cost,
                                sub = if (state.ki >= cost) "$cost Ki" else "Need $cost Ki",
                            ) { onBuy(m) }
                        }
                    }
                    if (overBudget || bedtime) {
                        Text(
                            if (overBudget) "Over budget: prices doubled." else "Downtime: prices doubled.",
                            style = MaterialTheme.typography.bodySmall, color = Palette.Orange, modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                    Gap(14.dp)
                    when {
                        overrideLeft < 0 -> ActionButton("Emergency override", Modifier.fillMaxWidth(), kind = ButtonKind.Plain, color = Palette.Label3, sub = "Free, but you'll wait ${Balance.OVERRIDE_WAIT_SEC}s") {
                            overrideLeft = Balance.OVERRIDE_WAIT_SEC
                        }
                        overrideLeft > 0 -> Text(
                            "Override in ${overrideLeft}s… still sure?",
                            style = MaterialTheme.typography.bodyMedium, color = Palette.Label2, textAlign = TextAlign.Center,
                        )
                        else -> ActionButton("Break the seal (${Balance.OVERRIDE_MINUTES} min)", Modifier.fillMaxWidth(), kind = ButtonKind.Tinted, color = Palette.Red) { onOverride() }
                    }
                }
                Gap(28.dp)
            }
        }
    }
}

/** One slow breath: a soft disc that swells and settles while a hairline ring counts down. */
@Composable
private fun BreathRing(remaining: Int, total: Int) {
    val transition = rememberInfiniteTransition(label = "breath")
    val phase by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(8000, easing = LinearEasing)), label = "p")
    val inhale = phase < 0.4f
    val scale = if (inhale) 0.55f + 0.45f * sin((phase / 0.4f) * PI.toFloat() / 2) else 0.55f + 0.45f * sin(((1f - phase) / 0.6f) * PI.toFloat() / 2)
    Box(Modifier.size(200.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(200.dp)) {
            val c = Offset(size.width / 2, size.height / 2)
            val r = size.minDimension / 2 * scale
            drawCircle(Brush.radialGradient(listOf(Palette.Cyan.copy(alpha = 0.32f), Palette.Blue.copy(alpha = 0.10f), Color.Transparent), center = c, radius = r), radius = r, center = c)
            drawCircle(Color.White.copy(alpha = 0.55f), radius = r * 0.92f, center = c, style = Stroke(1.5.dp.toPx()))
            val stroke = 3.dp.toPx()
            val box = size.minDimension - stroke * 2
            drawCircle(Color.White.copy(alpha = 0.10f), radius = box / 2, center = c, style = Stroke(stroke))
            drawArc(
                Color.White, -90f, 360f * (1f - remaining / total.toFloat()), false,
                topLeft = Offset(c.x - box / 2, c.y - box / 2), size = Size(box, box),
                style = Stroke(stroke, cap = StrokeCap.Round),
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(if (inhale) "Breathe in" else "Breathe out", style = MaterialTheme.typography.titleSmall, color = Palette.Label2)
            Text("$remaining", style = numberStyle(44.sp, FontWeight.SemiBold), color = Palette.Label)
        }
    }
    Text("Options to enter unlock after one slow breath.", style = MaterialTheme.typography.bodySmall, color = Palette.Label3)
}
