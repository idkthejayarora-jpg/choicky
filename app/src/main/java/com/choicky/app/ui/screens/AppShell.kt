package com.choicky.app.ui.screens

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.choicky.app.ui.BackSlot
import com.choicky.app.ui.ChoickyActions
import com.choicky.app.ui.UiEnv
import com.choicky.app.ui.components.CelebrationOverlay
import com.choicky.app.ui.components.KanjiSeal
import com.choicky.app.ui.components.NightSky
import com.choicky.app.ui.components.RewardToast
import com.choicky.app.ui.components.StoryScene
import com.choicky.app.ui.components.isBig
import com.choicky.app.ui.theme.Palette
import com.choicky.core.Chapter
import com.choicky.core.Clock
import com.choicky.core.GameEvent
import com.choicky.core.GameState

enum class Tab(val kanji: String, val label: String) {
    SANCTUARY("灯", "Home"),
    DOJO("道", "Dojo"),
    QUESTS("任", "Quests"),
    PATHS("技", "Paths"),
    CHRONICLE("録", "Chronicle"),
}

/** Root of the main app: sky, onboarding or shell, and the event layer on top. */
@Composable
fun ChoickyRoot(
    state: GameState,
    clock: Clock,
    env: UiEnv,
    events: List<GameEvent>,
    actions: ChoickyActions,
    contentModifier: Modifier,
    back: BackSlot,
    initialTab: Tab = Tab.SANCTUARY,
) {
    Box(Modifier.fillMaxSize().background(Palette.Night0)) {
        NightSky(petals = 14, skyline = true, litFraction = 0.2f + 0.18f * state.stage.ordinal)
        Box(contentModifier.fillMaxSize()) {
            if (!state.onboarded) OnboardingFlow(env, actions) else AppShell(state, clock, env, actions, back, initialTab)
        }
        val head = events.firstOrNull()
        if (head != null && head.isBig()) {
            CelebrationOverlay(head, state.stage, actions::consumeEvent)
        } else {
            RewardToast(head, onDone = actions::consumeEvent, modifier = contentModifier.align(Alignment.BottomCenter).padding(bottom = 104.dp))
        }
    }
}

@Composable
fun AppShell(state: GameState, clock: Clock, env: UiEnv, actions: ChoickyActions, back: BackSlot, initialTab: Tab = Tab.SANCTUARY) {
    var tab by remember { mutableStateOf(initialTab) }
    var settingsOpen by remember { mutableStateOf(false) }
    var story by remember { mutableStateOf<Chapter?>(null) }

    back(story != null || settingsOpen || tab != Tab.SANCTUARY) {
        when {
            story != null -> story = null
            settingsOpen -> settingsOpen = false
            else -> tab = Tab.SANCTUARY
        }
    }

    Box(Modifier.fillMaxSize()) {
        Crossfade(targetState = tab, animationSpec = tween(250), label = "tabs") { t ->
            when (t) {
                Tab.SANCTUARY -> SanctuaryScreen(state, clock, env, actions, { tab = it }, { settingsOpen = true }, { story = it })
                Tab.DOJO -> DojoScreen(state, clock, actions)
                Tab.QUESTS -> QuestsScreen(state, clock, actions)
                Tab.PATHS -> PathsScreen(state, clock, actions)
                Tab.CHRONICLE -> ChronicleScreen(state, clock, env) { story = it }
            }
        }
        BottomBar(tab, focusActive = state.focus != null, modifier = Modifier.align(Alignment.BottomCenter)) { tab = it }

        if (settingsOpen) {
            Box(Modifier.fillMaxSize().background(Palette.Night0.copy(alpha = 0.97f))) {
                SettingsScreen(state, env, actions) { settingsOpen = false }
            }
        }
        story?.let { ch ->
            StoryScene(ch, state.stage, state.companionName) {
                actions.markChapterSeen(ch.id)
                story = null
            }
        }
    }
}

@Composable
private fun BottomBar(current: Tab, focusActive: Boolean, modifier: Modifier = Modifier, onSelect: (Tab) -> Unit) {
    val shape = RoundedCornerShape(28.dp)
    Row(
        modifier
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Palette.Night2.copy(alpha = 0.92f), Palette.Night0.copy(alpha = 0.96f))))
            .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.03f))), shape)
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        Tab.entries.forEach { t ->
            val selected = t == current
            val color = if (selected) Palette.Sakura else Palette.TextMuted
            Column(
                Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onSelect(t) }
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box {
                    KanjiSeal(t.kanji, color, size = 38.dp, filled = selected)
                    if (t == Tab.DOJO && focusActive) {
                        Box(Modifier.size(10.dp).align(Alignment.TopEnd).clip(CircleShape).background(Palette.Cyan))
                    }
                }
                Text(t.label, style = MaterialTheme.typography.labelSmall, color = color, modifier = Modifier.padding(top = 3.dp))
            }
        }
    }
}
