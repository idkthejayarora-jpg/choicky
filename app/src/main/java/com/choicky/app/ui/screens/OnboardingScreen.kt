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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.choicky.app.ui.ChoickyActions
import com.choicky.app.ui.UiEnv
import com.choicky.app.ui.components.ActionButton
import com.choicky.app.ui.components.ButtonKind
import com.choicky.app.ui.components.CapsuleBar
import com.choicky.app.ui.components.CheckCircle
import com.choicky.app.ui.components.Companion
import com.choicky.app.ui.components.Gap
import com.choicky.app.ui.components.GlassCard
import com.choicky.app.ui.components.GlassField
import com.choicky.app.ui.components.Glyph
import com.choicky.app.ui.components.GroupFooter
import com.choicky.app.ui.components.GroupHeader
import com.choicky.app.ui.components.GroupedList
import com.choicky.app.ui.components.IconTile
import com.choicky.app.ui.components.LabeledSlider
import com.choicky.app.ui.components.ListRow
import com.choicky.app.ui.components.Metric
import com.choicky.app.ui.components.PrimaryButton
import com.choicky.app.ui.components.SpeechBubble
import com.choicky.app.ui.components.TypewriterText
import com.choicky.app.ui.components.formatMinutes
import com.choicky.app.ui.theme.Palette
import com.choicky.app.ui.theme.numberStyle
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
            title = "Your Hollow apps",
        )
        return
    }

    Box(Modifier.fillMaxSize().imePadding(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 600.dp).fillMaxSize().padding(horizontal = 22.dp)) {
            Gap(14.dp)
            CapsuleBar((step + 1) / STEPS.toFloat(), height = 4.dp, color = Palette.Label)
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
                if (step > 0) ActionButton("Back", Modifier.weight(1f), kind = ButtonKind.Glass) { step-- }
                val label = when (step) {
                    0 -> "Get Started"
                    2 -> if (env.permissions.guardianReady) "Continue" else "Skip for now"
                    5 -> "Begin"
                    else -> "Continue"
                }
                PrimaryButton(label, Modifier.weight(2f), enabled = step != 1 || stats.isNotEmpty()) {
                    if (step == 5) {
                        actions.completeOnboarding(hero.trim(), stats, hollow ?: env.suggestedHollow, budget, goal)
                    } else {
                        step++
                    }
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
private fun StepTitle(title: String, sub: String) {
    Gap(28.dp)
    Text(title, style = MaterialTheme.typography.displaySmall, color = Palette.Label)
    Gap(6.dp)
    Text(sub, style = MaterialTheme.typography.bodyLarge, color = Palette.Label2)
    Gap(18.dp)
}

@Composable
private fun IntroStep() {
    Gap(30.dp)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Choicky", style = numberStyle(52.sp), color = Palette.Label)
        Text("Every urge is a choice.", style = MaterialTheme.typography.titleMedium, color = Palette.Label2)
        Gap(18.dp)
        Companion(stage = CompanionStage.SPARK, mood = Mood.HAPPY, size = 220.dp)
        Gap(10.dp)
        val prologue = Content.chapters.first().lines
        var i by remember { mutableIntStateOf(0) }
        GlassCard(Modifier.fillMaxWidth(), onClick = { if (i < prologue.lastIndex) i++ }) {
            Text("Yori", style = MaterialTheme.typography.labelMedium, color = Palette.Cyan)
            Gap(4.dp)
            TypewriterText(prologue[i].text)
            Gap(6.dp)
            if (i < prologue.lastIndex) Text("Tap for more · ${i + 1}/${prologue.size}", style = MaterialTheme.typography.labelMedium, color = Palette.Label3)
        }
    }
}

@Composable
private fun NameStep(hero: String, onHero: (String) -> Unit, stats: Set<Stat>, onToggle: (Stat) -> Unit) {
    StepTitle("Who are you becoming?", "Less screen time is the means. These are the ends.")
    GlassField("Your name", hero, onHero, glyph = Glyph.Person)
    GroupHeader("Pick up to 3 stats to grow")
    GroupedList {
        Stat.entries.forEachIndexed { i, stat ->
            val on = stat in stats
            ListRow(
                stat.title,
                subtitle = stat.blurb,
                leading = { IconTile(statColor(stat), kanji = stat.kanji, dim = !on) },
                divider = i < Stat.entries.lastIndex,
                onClick = { onToggle(stat) },
            ) { CheckCircle(on, statColor(stat)) }
        }
    }
    GroupFooter("${stats.size} of 3 chosen. Quests and paths lean toward these.")
}

@Composable
private fun PermissionStep(env: UiEnv, actions: ChoickyActions) {
    StepTitle("Raise the Gate", "Two Android permissions let Yori stand between you and the scroll. Nothing leaves your phone.")
    GroupedList {
        PermissionRow(Glyph.Eye, Palette.Blue, "Usage Access", "See which app is open and measure real screen time.", env.permissions.usageAccess, actions::openUsageAccess)
        PermissionRow(Glyph.Grid, Palette.Indigo, "Display over other apps", "Show the Gate the moment a Hollow app opens.", env.permissions.overlay, actions::openOverlaySettings)
        PermissionRow(Glyph.Bell, Palette.Red, "Notifications", "Focus timer and Guardian status. Optional.", env.permissions.notifications, actions::requestNotifications, divider = false)
    }
    GroupFooter("In Usage Access, find Choicky in the list and switch it on. You can change these any time in Settings.")
}

@Composable
private fun PermissionRow(glyph: Glyph, color: androidx.compose.ui.graphics.Color, title: String, detail: String, granted: Boolean, onGrant: () -> Unit, divider: Boolean = true) {
    ListRow(title, subtitle = detail, leading = { IconTile(color, glyph = glyph) }, divider = divider, onClick = if (granted) null else onGrant) {
        if (granted) {
            CheckCircle(true, Palette.Green)
        } else {
            ActionButton("Allow", kind = ButtonKind.Tinted, compact = true, onClick = onGrant)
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
    StepTitle("The honest number", "Your starting point, as Android recorded it.")
    GlassCard(Modifier.fillMaxWidth()) {
        if (baselineScreen != null) {
            Row(Modifier.fillMaxWidth()) {
                Metric(formatMinutes(baselineScreen), "Screen a day", Modifier.weight(1f), size = 30)
                Metric(formatMinutes(baselineHollow ?: 0), "Hollow a day", Modifier.weight(1f), size = 30, color = Palette.Orange)
            }
            Gap(10.dp)
            Text(
                "That's about ${baselineScreen * 365 / 60 / 24} full days a year. Let's win some of them back, starting gently.",
                style = MaterialTheme.typography.bodySmall, color = Palette.Label2,
            )
        } else {
            Text("No usage history yet (Usage Access is off, or the phone is new). We'll start from sensible defaults.", style = MaterialTheme.typography.bodyMedium, color = Palette.Label2)
        }
    }
    GroupHeader("Daily limits")
    GroupedList {
        LabeledSlider("Hollow budget", budget, 15, 240, 15, formatMinutes(budget), Palette.Orange, onBudget)
        LabeledSlider("Screen-time goal", goal, 60, 600, 15, formatMinutes(goal), onChange = onGoal)
    }
    GroupFooter("Suggested: 75% of your current Hollow time. A cut you can keep beats a cut you can't.")
}

@Composable
private fun FinalStep(hero: String) {
    Gap(20.dp)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Companion(stage = CompanionStage.SPARK, mood = Mood.RADIANT, size = 190.dp)
        Gap(8.dp)
        SpeechBubble("$hero. Good name. The Gate is up; when a Hollow app calls, I'll be there. Choose well.")
    }
    GroupHeader("How it works")
    GroupedList {
        val rows = listOf(
            Triple(Glyph.Torii, Palette.Red, "Open a Hollow app and the Gate appears. Turning back earns XP; going in costs Ki."),
            Triple(Glyph.Timer, Palette.Blue, "Focus sessions earn the most XP, beat bosses and evolve Yori."),
            Triple(Glyph.Mountain, Palette.Green, "Log real-life training to level your six stats."),
            Triple(Glyph.Target, Palette.Orange, "Close three daily quests. Shields forgive the odd slip in your streak."),
        )
        rows.forEachIndexed { i, (g, c, t) -> ListRow(t, leading = { IconTile(c, glyph = g) }, divider = i < rows.lastIndex) }
    }
    Gap(14.dp)
    Text(
        "Success looks like needing this app less over time.",
        style = MaterialTheme.typography.bodySmall, color = Palette.Label3, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
    )
}

