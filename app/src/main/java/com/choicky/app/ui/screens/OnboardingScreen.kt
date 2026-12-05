package com.choicky.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.choicky.app.ui.ChoickyActions
import com.choicky.app.ui.UiEnv
import com.choicky.app.ui.components.Companion
import com.choicky.app.ui.components.Gap
import com.choicky.app.ui.components.GhostButton
import com.choicky.app.ui.components.GlassCard
import com.choicky.app.ui.components.GlowBar
import com.choicky.app.ui.components.KanjiSeal
import com.choicky.app.ui.components.NeonButton
import com.choicky.app.ui.components.Pill
import com.choicky.app.ui.components.RowGap
import com.choicky.app.ui.components.SpeechBubble
import com.choicky.app.ui.components.formatMinutes
import com.choicky.app.ui.theme.LocalDisplayFont
import com.choicky.app.ui.theme.Palette
import com.choicky.app.ui.theme.statColor
import com.choicky.core.CompanionStage
import com.choicky.core.Content
import com.choicky.core.Mood
import com.choicky.core.Stat
import kotlin.math.roundToInt

private const val STEPS = 6

@Composable
fun OnboardingFlow(env: UiEnv, actions: ChoickyActions) {
    var step by remember { mutableIntStateOf(0) }
    var hero by remember { mutableStateOf("") }
    var stats by remember { mutableStateOf(setOf(Stat.FOCUS, Stat.INTELLECT, Stat.VITALITY)) }
    var hollow by remember { mutableStateOf<Set<String>?>(null) }
    val baselineHollow = env.baselineHollow(hollow ?: env.suggestedHollow)
    val baselineScreen = env.baselineScreenMinutes
    var budget by remember(baselineHollow) { mutableIntStateOf(suggestBudget(baselineHollow)) }
    var goal by remember(baselineScreen) { mutableIntStateOf(suggestGoal(baselineScreen)) }

    if (step == 3) {
        val installed = env.apps.map { it.pkg }.toSet()
        AppPicker(
            apps = env.apps,
            usage = env.usage,
            initial = hollow ?: (env.suggestedHollow intersect installed),
            suggested = env.suggestedHollow,
            onDone = {
                hollow = it
                step = 4
            },
            onCancel = { step = 2 },
            title = "Mark your Hollow apps",
        )
        return
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 22.dp)) {
        Gap(16.dp)
        GlowBar((step + 1) / STEPS.toFloat(), height = 4.dp)
        AnimatedContent(
            targetState = step,
            transitionSpec = { (slideInHorizontally { it / 3 } + fadeIn()) togetherWith fadeOut() },
            modifier = Modifier.weight(1f),
            label = "onboarding",
        ) { s ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                when (s) {
                    0 -> IntroStep()
                    1 -> NameStep(hero, { hero = it.take(20) }, stats) { stat ->
                        stats = if (stat in stats) stats - stat else if (stats.size < 3) stats + stat else stats
                    }
                    2 -> PermissionStep(env, actions)
                    4 -> BudgetStep(baselineScreen, baselineHollow, budget, { budget = it }, goal, { goal = it })
                    5 -> FinalStep(hero.ifBlank { "Wanderer" })
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(vertical = 16.dp)) {
            if (step > 0) GhostButton("Back", Modifier.weight(1f)) { step-- }
            val label = when (step) {
                0 -> "I'll help"
                2 -> if (env.permissions.guardianReady) "Continue" else "Skip for now"
                5 -> "Begin"
                else -> "Continue"
            }
            NeonButton(label, Modifier.weight(2f), enabled = step != 1 || stats.isNotEmpty()) {
                if (step == 5) {
                    actions.completeOnboarding(hero, stats, hollow ?: env.suggestedHollow, budget, goal)
                } else {
                    step++
                }
            }
        }
    }
}

private fun suggestBudget(baselineHollow: Int?): Int =
    if (baselineHollow == null) 60 else ((baselineHollow * 0.75f / 15f).roundToInt() * 15).coerceIn(15, 180)

private fun suggestGoal(baselineScreen: Int?): Int =
    if (baselineScreen == null) 180 else ((baselineScreen * 0.8f / 15f).roundToInt() * 15).coerceIn(60, 480)

@Composable
private fun IntroStep() {
    Gap(24.dp)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("CHOICKY", style = MaterialTheme.typography.displayMedium, color = Palette.Text, letterSpacing = 8.sp)
        Text("every urge is a choice", style = MaterialTheme.typography.labelMedium, color = Palette.Sakura)
        Gap(20.dp)
        Companion(stage = CompanionStage.SPARK, mood = Mood.HAPPY, size = 230.dp)
        Gap(8.dp)
        val prologue = Content.chapters.first().lines
        var i by remember { mutableIntStateOf(0) }
        GlassCard(Modifier.fillMaxWidth(), accent = Palette.Sakura, onClick = { if (i < prologue.lastIndex) i++ }) {
            Text("YORI", style = MaterialTheme.typography.labelLarge, color = Palette.Sakura)
            Gap(4.dp)
            com.choicky.app.ui.components.TypewriterText(prologue[i].text)
            Gap(6.dp)
            if (i < prologue.lastIndex) Text("tap ▼", style = MaterialTheme.typography.labelSmall, color = Palette.TextMuted)
        }
    }
}

@Composable
private fun NameStep(hero: String, onHero: (String) -> Unit, stats: Set<Stat>, onToggle: (Stat) -> Unit) {
    Gap(24.dp)
    Text("WHO ARE YOU BECOMING?", style = MaterialTheme.typography.headlineSmall, color = Palette.Text)
    Text("Less screen time is the means. These are the ends.", style = MaterialTheme.typography.bodyMedium, color = Palette.TextDim)
    Gap(16.dp)
    ChoickyField("Your name", hero, onHero)
    Gap(18.dp)
    Text("PICK UP TO 3 STATS TO GROW", style = MaterialTheme.typography.labelMedium, color = Palette.Gold)
    Gap(8.dp)
    Stat.entries.chunked(2).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(bottom = 10.dp)) {
            row.forEach { stat ->
                val on = stat in stats
                GlassCard(Modifier.weight(1f), accent = if (on) statColor(stat) else null, padding = 12.dp, onClick = { onToggle(stat) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        KanjiSeal(stat.kanji, statColor(stat), size = 38.dp, filled = on)
                        RowGap(10.dp)
                        Column {
                            Text(stat.title, style = MaterialTheme.typography.titleSmall, color = Palette.Text)
                            Text(stat.blurb, style = MaterialTheme.typography.bodySmall, color = Palette.TextMuted)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionStep(env: UiEnv, actions: ChoickyActions) {
    Gap(24.dp)
    Text("RAISE THE GATE", style = MaterialTheme.typography.headlineSmall, color = Palette.Text)
    Text(
        "To stand between you and the scroll, Yori needs two Android permissions. Nothing leaves your phone: no account, no servers.",
        style = MaterialTheme.typography.bodyMedium, color = Palette.TextDim,
    )
    Gap(16.dp)
    PermissionCard("1", "Usage Access", "See which app is open and measure your real screen time. Find Choicky in the list and switch it on.", env.permissions.usageAccess, actions::openUsageAccess)
    PermissionCard("2", "Display over other apps", "Lets the Gate appear the moment a Hollow app opens.", env.permissions.overlay, actions::openOverlaySettings)
    PermissionCard("3", "Notifications", "For the focus timer and quiet Guardian status. Optional.", env.permissions.notifications, actions::requestNotifications)
    Gap(8.dp)
    Text("You can change these any time in Settings.", style = MaterialTheme.typography.bodySmall, color = Palette.TextMuted)
}

@Composable
private fun PermissionCard(n: String, title: String, detail: String, granted: Boolean, onGrant: () -> Unit) {
    GlassCard(Modifier.fillMaxWidth().padding(bottom = 10.dp), accent = if (granted) Palette.Jade else Palette.Sakura) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(n, fontFamily = LocalDisplayFont.current, fontWeight = FontWeight.Bold, fontSize = 30.sp, color = if (granted) Palette.Jade else Palette.Sakura)
            RowGap(14.dp)
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = Palette.Text)
                Text(detail, style = MaterialTheme.typography.bodySmall, color = Palette.TextDim)
            }
            RowGap(8.dp)
            if (granted) Pill("ON ✓", Palette.Jade) else NeonButton("Grant", onClick = onGrant)
        }
    }
}

@Composable
private fun BudgetStep(
    baselineScreen: Int?,
    baselineHollow: Int?,
    budget: Int,
    onBudget: (Int) -> Unit,
    goal: Int,
    onGoal: (Int) -> Unit,
) {
    Gap(24.dp)
    Text("THE HONEST NUMBER", style = MaterialTheme.typography.headlineSmall, color = Palette.Text)
    Gap(8.dp)
    GlassCard(Modifier.fillMaxWidth(), accent = Palette.Cyan) {
        if (baselineScreen != null) {
            Text("YOUR LAST 7 DAYS, AS ANDROID RECORDED THEM", style = MaterialTheme.typography.labelSmall, color = Palette.Cyan)
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                com.choicky.app.ui.components.BigNumber(formatMinutes(baselineScreen), "Screen / day")
                com.choicky.app.ui.components.BigNumber(formatMinutes(baselineHollow ?: 0), "Hollow / day", color = Palette.Sakura)
            }
            Gap(6.dp)
            Text(
                "That's about ${(baselineScreen * 365 / 60 / 24)} full days a year. Let's win some of them back, starting gently.",
                style = MaterialTheme.typography.bodySmall, color = Palette.TextDim,
            )
        } else {
            Text("No usage history yet (Usage Access is off, or the phone is new). We'll start from sensible defaults.", style = MaterialTheme.typography.bodyMedium, color = Palette.TextDim)
        }
    }
    Gap(16.dp)
    GlassCard(Modifier.fillMaxWidth()) {
        LabeledSlider("Daily Hollow budget: ${formatMinutes(budget)}", budget, 15, 240, 15, onBudget)
        Text("Suggested: 75% of your current Hollow time. A cut you can keep beats a cut you can't.", style = MaterialTheme.typography.bodySmall, color = Palette.TextMuted)
        Gap(8.dp)
        LabeledSlider("Total screen-time goal: ${formatMinutes(goal)}", goal, 60, 600, 15, onGoal)
    }
    Gap(12.dp)
    Box(Modifier.height(1.dp))
}

@Composable
private fun FinalStep(hero: String) {
    Gap(24.dp)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Companion(stage = CompanionStage.SPARK, mood = Mood.RADIANT, size = 220.dp)
        Gap(8.dp)
        SpeechBubble("$hero... I like that name. The Gate is up. When a Hollow app calls, I'll be there. Choose well!")
        Gap(16.dp)
        GlassCard(Modifier.fillMaxWidth()) {
            Text("HOW IT WORKS", style = MaterialTheme.typography.labelMedium, color = Palette.Gold)
            listOf(
                "門  Open a Hollow app and the Gate appears. Turning back earns XP; going in costs Ki.",
                "道  Focus in the Dojo to earn the most XP, beat bosses, and evolve Yori.",
                "技  Log real-life training to level your six stats.",
                "任  Clear 3 daily trials. Keep a clean-day streak; Shields forgive slips.",
            ).forEach { Text(it, style = MaterialTheme.typography.bodyMedium, color = Palette.TextDim, modifier = Modifier.padding(top = 6.dp)) }
        }
        Gap(8.dp)
        Text(
            "Success looks like needing this app less over time.",
            style = MaterialTheme.typography.bodySmall, color = Palette.TextMuted, textAlign = TextAlign.Center,
        )
    }
}
