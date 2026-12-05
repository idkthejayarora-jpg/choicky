package com.choicky.app.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.choicky.app.ui.AppInfo
import com.choicky.app.ui.components.Companion
import com.choicky.app.ui.components.Gap
import com.choicky.app.ui.components.GhostButton
import com.choicky.app.ui.components.GlassCard
import com.choicky.app.ui.components.HoldButton
import com.choicky.app.ui.components.KiChip
import com.choicky.app.ui.components.MicroQuestRunner
import com.choicky.app.ui.components.NeonButton
import com.choicky.app.ui.components.NightSky
import com.choicky.app.ui.components.RowGap
import com.choicky.app.ui.components.SpeechBubble
import com.choicky.app.ui.components.formatClock
import com.choicky.app.ui.components.formatMinutes
import com.choicky.app.ui.theme.LocalDisplayFont
import com.choicky.app.ui.theme.Palette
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

/**
 * The Gate: what you see when a Hollow app opens. The design rule is
 * asymmetric friction: turning back is instant and rewarded; going in
 * requires a breath, costs Ki, and gets slower with every repeat visit.
 */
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
    val label = app?.label ?: "this app"

    Box(Modifier.fillMaxSize()) {
        NightSky(petals = 6, skyline = false, fog = true)
        val running = micro
        if (running != null) {
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                MicroQuestRunner(running, onDone = { onMicroDone(running.id) }, onCancel = { micro = null })
            }
            return@Box
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Gap(28.dp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                val icon = app?.icon
                if (icon != null) Image(icon, null, Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)))
                RowGap(10.dp)
                Column(Modifier.weight(1f)) {
                    Text(label, style = MaterialTheme.typography.titleLarge, color = Palette.Text)
                    Text(
                        "${formatMinutes(appMinutesToday)} today · visit #${opensBefore + 1}",
                        style = MaterialTheme.typography.bodySmall, color = Palette.TextDim,
                    )
                }
                KiChip(state.ki)
            }
            Gap(6.dp)
            Text("門", fontSize = 64.sp, color = Palette.Sakura.copy(alpha = 0.85f), fontWeight = FontWeight.Bold)
            Text("THE GATE", style = MaterialTheme.typography.labelLarge, color = Palette.TextDim, letterSpacing = 6.sp)
            Gap(8.dp)
            SpeechBubble(Content.gateLine(opensBefore, focus != null, overBudget))
            Companion(stage = state.stage, mood = if (focus != null) Mood.FIRED_UP else Mood.WORRIED, size = 170.dp)

            if (focus != null) {
                val left = ((focus.endsAt - clock.nowMillis) / 1000).coerceAtLeast(0)
                GlassCard(Modifier.fillMaxWidth(), accent = Palette.Cyan) {
                    Text("DOJO SEALED", style = MaterialTheme.typography.labelLarge, color = Palette.Cyan)
                    Text(formatClock(left), fontFamily = LocalDisplayFont.current, fontWeight = FontWeight.Bold, fontSize = 44.sp, color = Palette.Text)
                    Text("left against ${focus.bossName}. No Ki can open this Gate during training.", style = MaterialTheme.typography.bodySmall, color = Palette.TextDim)
                }
                Gap(14.dp)
                NeonButton("Back to training", Modifier.fillMaxWidth(), brush = Palette.focusGradient, glow = Palette.Cyan, sub = "+XP for turning back") { onResist() }
                Gap(10.dp)
                HoldButton("Hold to abandon the round", Modifier.fillMaxWidth()) { onAbandonFocus() }
                Gap(24.dp)
                return@Column
            }

            NeonButton(
                "Turn back",
                Modifier.fillMaxWidth(),
                sub = Balance.resistXp(state.today.resists).let { if (it > 0) "+$it XP  +${Balance.resistKi(state.today.resists)} Ki" else "Still a win" },
            ) { onResist() }
            Gap(10.dp)
            val suggestion = Content.microQuests[Math.floorMod(opensBefore + clock.date.dayOfYear, Content.microQuests.size)]
            GhostButton("Swap the urge: ${suggestion.text}", Modifier.fillMaxWidth(), color = Palette.Jade, sub = "${suggestion.seconds}s micro-quest, +${Balance.MICRO_XP} XP") {
                micro = suggestion
            }
            Gap(16.dp)

            if (remaining > 0) {
                BreathRing(remaining, delaySec)
            } else {
                Text("STILL WANT IN?", style = MaterialTheme.typography.labelMedium, color = Palette.TextMuted)
                Gap(8.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (m in listOf(5, 15)) {
                        val cost = GameEngine.allowanceCost(state, m, clock)
                        GhostButton(
                            "Enter $m min",
                            Modifier.weight(1f),
                            color = Palette.Gold,
                            enabled = state.ki >= cost,
                            sub = if (state.ki >= cost) "$cost Ki" else "Need $cost Ki",
                        ) { onBuy(m) }
                    }
                }
                if (overBudget || GameEngine.isBedtime(state.settings, clock.hour)) {
                    Text(
                        if (overBudget) "Over budget: prices doubled." else "Moon Shrine hours: prices doubled.",
                        style = MaterialTheme.typography.bodySmall, color = Palette.Ember, modifier = Modifier.padding(top = 6.dp),
                    )
                }
                Gap(14.dp)
                when {
                    overrideLeft < 0 -> GhostButton("Emergency override", Modifier.fillMaxWidth(), color = Palette.TextMuted, sub = "Free, but you'll wait ${Balance.OVERRIDE_WAIT_SEC}s") {
                        overrideLeft = Balance.OVERRIDE_WAIT_SEC
                    }
                    overrideLeft > 0 -> Text(
                        "Override in ${overrideLeft}s… still sure?",
                        style = MaterialTheme.typography.bodyMedium, color = Palette.TextDim, textAlign = TextAlign.Center,
                    )
                    else -> GhostButton("Break the seal (${Balance.OVERRIDE_MINUTES} min)", Modifier.fillMaxWidth(), color = Palette.Danger) { onOverride() }
                }
            }
            Gap(28.dp)
        }
    }
}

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
            drawCircle(Brush.radialGradient(listOf(Palette.Sakura.copy(alpha = 0.45f), Palette.Violet.copy(alpha = 0.1f), Color.Transparent), center = c, radius = r), radius = r, center = c)
            drawCircle(Palette.Sakura.copy(alpha = 0.7f), radius = r * 0.92f, center = c, style = Stroke(3.dp.toPx()))
            val progress = 1f - remaining / total.toFloat()
            drawArc(
                Palette.Gold, -90f, 360f * progress, false,
                topLeft = Offset(c.x - size.minDimension / 2 + 4, c.y - size.minDimension / 2 + 4),
                size = androidx.compose.ui.geometry.Size(size.minDimension - 8, size.minDimension - 8),
                style = Stroke(2.dp.toPx()),
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(if (inhale) "BREATHE IN" else "BREATHE OUT", style = MaterialTheme.typography.labelLarge, color = Palette.Text)
            Text("$remaining", fontFamily = LocalDisplayFont.current, fontWeight = FontWeight.Bold, fontSize = 40.sp, color = Palette.Text)
        }
    }
    Text("Options to enter unlock after one slow breath.", style = MaterialTheme.typography.bodySmall, color = Palette.TextMuted)
}
