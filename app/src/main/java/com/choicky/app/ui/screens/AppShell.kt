package com.choicky.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.choicky.app.ui.BackSlot
import com.choicky.app.ui.ChoickyActions
import com.choicky.app.ui.UiEnv
import com.choicky.app.ui.components.Atmosphere
import com.choicky.app.ui.components.Backdrop
import com.choicky.app.ui.components.CelebrationOverlay
import com.choicky.app.ui.components.Glass
import com.choicky.app.ui.components.Glyph
import com.choicky.app.ui.components.GlyphIcon
import com.choicky.app.ui.components.Hairline
import com.choicky.app.ui.components.LocalGlassBackdrop
import com.choicky.app.ui.components.Material
import com.choicky.app.ui.components.NoBlur
import com.choicky.app.ui.components.RewardToast
import com.choicky.app.ui.components.Shapes
import com.choicky.app.ui.components.StoryScene
import com.choicky.app.ui.components.glassLayer
import com.choicky.app.ui.components.isBig
import com.choicky.app.ui.theme.LocalFonts
import com.choicky.app.ui.theme.Palette
import com.choicky.core.Chapter
import com.choicky.core.Clock
import com.choicky.core.GameEngine
import com.choicky.core.GameEvent
import com.choicky.core.GameState

enum class Tab(val glyph: Glyph, val label: String) {
    SANCTUARY(Glyph.Home, "Today"),
    DOJO(Glyph.Timer, "Focus"),
    QUESTS(Glyph.Target, "Quests"),
    PATHS(Glyph.Mountain, "Paths"),
    CHRONICLE(Glyph.Chart, "Insights"),
}

/** Root of the main app: onboarding or the tabbed shell, with the event layer on top. */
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
    Box(Modifier.fillMaxSize().background(Palette.Base)) {
        if (!state.onboarded) {
            Backdrop(Modifier.glassLayer(0f), atmosphere = Atmosphere.Calm, litFraction = 0.25f)
            Box(contentModifier.fillMaxSize()) { OnboardingFlow(env, actions) }
        } else {
            AppShell(state, clock, env, actions, contentModifier, back, initialTab)
        }
        val head = events.firstOrNull()
        if (head != null && head.isBig()) {
            CompositionLocalProvider(LocalGlassBackdrop provides NoBlur) {
                CelebrationOverlay(head, state.stage, actions::consumeEvent)
            }
        } else {
            RewardToast(head, onDone = actions::consumeEvent, modifier = contentModifier.align(Alignment.TopCenter).padding(top = 6.dp))
        }
    }
}

@Composable
fun AppShell(
    state: GameState,
    clock: Clock,
    env: UiEnv,
    actions: ChoickyActions,
    contentModifier: Modifier = Modifier,
    back: BackSlot,
    initialTab: Tab = Tab.SANCTUARY,
) {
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

    val atmosphere = when {
        state.focus != null || (tab == Tab.DOJO && !settingsOpen) -> Atmosphere.Focus
        GameEngine.isBedtime(state.settings, clock.hour) -> Atmosphere.Night
        else -> Atmosphere.Calm
    }

    Box(Modifier.fillMaxSize()) {
        // Layer 0: the sky. Layer 1: the scrolling screens. Glass inside the screens
        // blurs the sky; the tab bar, outside both, blurs everything under it.
        Backdrop(
            Modifier.glassLayer(0f),
            atmosphere = atmosphere,
            fog = state.today.hollowMinutes > state.settings.hollowBudgetMinutes,
            litFraction = 0.2f + 0.18f * state.stage.ordinal,
        )
        Box(Modifier.fillMaxSize().glassLayer(1f)) {
            AnimatedContent(
                targetState = settingsOpen,
                transitionSpec = {
                    if (targetState) {
                        (slideInHorizontally(tween(320)) { it } + fadeIn(tween(200))) togetherWith (slideOutHorizontally(tween(320)) { -it / 4 } + fadeOut(tween(200)))
                    } else {
                        (slideInHorizontally(tween(320)) { -it / 4 } + fadeIn(tween(200))) togetherWith (slideOutHorizontally(tween(320)) { it } + fadeOut(tween(200)))
                    }
                },
                label = "push",
            ) { pushed ->
                Box(contentModifier.fillMaxSize()) {
                    if (pushed) {
                        SettingsScreen(state, env, actions) { settingsOpen = false }
                    } else {
                        Crossfade(targetState = tab, animationSpec = tween(220), label = "tabs") { t ->
                            when (t) {
                                Tab.SANCTUARY -> SanctuaryScreen(state, clock, env, actions, { tab = it }, { settingsOpen = true }, { story = it })
                                Tab.DOJO -> DojoScreen(state, clock, actions)
                                Tab.QUESTS -> QuestsScreen(state, clock, actions)
                                Tab.PATHS -> PathsScreen(state, clock, actions)
                                Tab.CHRONICLE -> ChronicleScreen(state, clock, env) { story = it }
                            }
                        }
                    }
                }
            }
        }
        if (!settingsOpen) {
            TabBar(tab, focusActive = state.focus != null, modifier = contentModifier.align(Alignment.BottomCenter)) { tab = it }
        }

        story?.let { ch ->
            StoryScene(ch, state.stage, state.companionName) {
                actions.markChapterSeen(ch.id)
                story = null
            }
        }
    }
}

/**
 * Floating glass tab bar. The selected tab sits on a lighter lozenge, the way
 * newer iOS tab bars do; a dot on Focus shows a session is running.
 */
@Composable
private fun TabBar(current: Tab, focusActive: Boolean, modifier: Modifier = Modifier, onSelect: (Tab) -> Unit) {
    val haptics = LocalHapticFeedback.current
    // Scroll-edge fade: content dims as it slides under the bar instead of peeking out
    // below it. No pointer input here, so scrolling in the faded strip still works.
    val fade = Brush.verticalGradient(
        0f to Color.Transparent,
        0.45f to Palette.Base.copy(alpha = 0.78f),
        1f to Palette.Base.copy(alpha = 0.96f),
    )
    Box(
        modifier
            .fillMaxWidth()
            .background(fade)
            .padding(start = 18.dp, end = 18.dp, top = 26.dp, bottom = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Glass(Modifier.widthIn(max = 520.dp).fillMaxWidth().height(64.dp), shape = Shapes.Capsule, material = Material.Thick) {
            Row(Modifier.fillMaxSize().padding(4.dp)) {
                Tab.entries.forEach { t ->
                    val selected = t == current
                    val color = if (selected) Palette.Accent else Palette.Label2
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(Shapes.Capsule)
                            .then(
                                if (selected) {
                                    Modifier.background(Color.White.copy(alpha = 0.10f)).border(Hairline, Color.White.copy(alpha = 0.10f), Shapes.Capsule)
                                } else {
                                    Modifier
                                },
                            )
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                                if (!selected) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelect(t)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box {
                                GlyphIcon(t.glyph, color, size = 23.dp)
                                if (t == Tab.DOJO && focusActive) {
                                    Box(Modifier.size(8.dp).align(Alignment.TopEnd).offset(x = 3.dp, y = (-1).dp).clip(CircleShape).background(Palette.Green))
                                }
                            }
                            Text(
                                t.label,
                                style = TextStyle(fontFamily = LocalFonts.current.text, fontSize = 10.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium),
                                color = color,
                                modifier = Modifier.padding(top = 2.dp),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}
