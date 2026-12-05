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
import com.choicky.app.net.NoSocial
import com.choicky.app.net.SocialActions
import com.choicky.app.net.SocialState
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
    TODAY(Glyph.Home, "Today"),
    FOCUS(Glyph.Timer, "Focus"),
    PLANS(Glyph.Calendar, "Plans"),
    PEOPLE(Glyph.People, "People"),
    CHATS(Glyph.Chat, "Chats"),
}

/** Screens pushed over the tabs, iOS-style: they slide in from the right and hide the tab bar. */
sealed interface Page {
    data object Settings : Page
    data object Quests : Page
    data object Paths : Page
    data object Insights : Page
    data object You : Page
    data object SignIn : Page
    data object EditProfile : Page
    data object HostPlan : Page
    data class Plan(val id: String) : Page
    data class Thread(val matchId: String) : Page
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
    initialTab: Tab = Tab.TODAY,
    social: SocialState = SocialState(),
    socialActions: SocialActions = NoSocial,
    initialPages: List<Page> = emptyList(),
) {
    Box(Modifier.fillMaxSize().background(Palette.Base)) {
        if (!state.onboarded) {
            Backdrop(Modifier.glassLayer(0f), atmosphere = Atmosphere.Calm, litFraction = 0.25f)
            Box(contentModifier.fillMaxSize()) { OnboardingFlow(env, actions) }
        } else {
            AppShell(state, clock, env, actions, contentModifier, back, initialTab, social, socialActions, initialPages)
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
    initialTab: Tab = Tab.TODAY,
    social: SocialState = SocialState(),
    socialActions: SocialActions = NoSocial,
    initialPages: List<Page> = emptyList(),
) {
    var tab by remember { mutableStateOf(initialTab) }
    var pages by remember { mutableStateOf(initialPages) }
    var story by remember { mutableStateOf<Chapter?>(null) }
    val push: (Page) -> Unit = { p -> if (pages.lastOrNull() != p) pages = pages + p }
    val pop: () -> Unit = { pages = pages.dropLast(1) }
    /** Leaves every pushed page and shows [t]: used when a page links to a tab. */
    val goTab: (Tab) -> Unit = { t ->
        pages = emptyList()
        tab = t
    }

    back(story != null || pages.isNotEmpty() || tab != Tab.TODAY) {
        when {
            story != null -> story = null
            pages.isNotEmpty() -> pop()
            else -> tab = Tab.TODAY
        }
    }

    val top = pages.lastOrNull()
    val atmosphere = when {
        state.focus != null || (tab == Tab.FOCUS && top == null) -> Atmosphere.Focus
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
                targetState = pages,
                transitionSpec = {
                    if (targetState.size >= initialState.size) {
                        (slideInHorizontally(tween(320)) { it } + fadeIn(tween(200))) togetherWith (slideOutHorizontally(tween(320)) { -it / 4 } + fadeOut(tween(200)))
                    } else {
                        (slideInHorizontally(tween(320)) { -it / 4 } + fadeIn(tween(200))) togetherWith (slideOutHorizontally(tween(320)) { it } + fadeOut(tween(200)))
                    }
                },
                contentKey = { it.lastOrNull() },
                label = "push",
            ) { stack ->
                Box(contentModifier.fillMaxSize()) {
                    when (val page = stack.lastOrNull()) {
                        null -> Crossfade(targetState = tab, animationSpec = tween(220), label = "tabs") { t ->
                            when (t) {
                                Tab.TODAY -> SanctuaryScreen(state, clock, env, actions, social, goTab, push) { story = it }
                                Tab.FOCUS -> DojoScreen(state, clock, actions)
                                Tab.PLANS -> if (social.ready) {
                                    PlansScreen(social, socialActions, { push(Page.Plan(it)) }, { push(Page.HostPlan) }, { push(Page.You) })
                                } else {
                                    SocialIntro(
                                        social, "Plans", Glyph.Calendar,
                                        "Small plans around the things you like doing: a Thursday climb, a Sunday chess table. Join one, or host your own.",
                                        { push(Page.SignIn) }, { push(Page.Settings) }, { push(Page.You) },
                                    )
                                }
                                Tab.PEOPLE -> if (social.ready) {
                                    PeopleScreen(social, socialActions, { goTab(Tab.PLANS) }, { push(Page.You) })
                                } else {
                                    SocialIntro(
                                        social, "People", Glyph.People,
                                        "Six people a day who share your hobbies. Like one hobby or one answer, with a line of comment.",
                                        { push(Page.SignIn) }, { push(Page.Settings) }, { push(Page.You) },
                                    )
                                }
                                Tab.CHATS -> if (social.ready) {
                                    ChatsScreen(social, socialActions, clock.nowMillis, { push(Page.Thread(it)) }, { goTab(Tab.PEOPLE) }, { push(Page.You) })
                                } else {
                                    SocialIntro(
                                        social, "Chats", Glyph.Chat,
                                        "When a like goes both ways, you can talk. No read receipts and no typing dots, so there's nothing to keep checking.",
                                        { push(Page.SignIn) }, { push(Page.Settings) }, { push(Page.You) },
                                    )
                                }
                            }
                        }
                        Page.Settings -> SettingsScreen(state, env, actions, social, socialActions, onClose = pop)
                        Page.Quests -> QuestsScreen(state, clock, actions, onBack = pop)
                        Page.Paths -> PathsScreen(state, clock, actions, onBack = pop)
                        Page.Insights -> ChronicleScreen(state, clock, env, onBack = pop) { story = it }
                        Page.You -> YouScreen(state, social, socialActions, pop, { push(Page.EditProfile) }, { push(Page.SignIn) }, { push(Page.Settings) })
                        Page.SignIn -> SignInScreen(state, social, socialActions, clock, onDone = pop, onOpenSettings = { push(Page.Settings) })
                        Page.EditProfile -> EditProfileScreen(state, social, socialActions, clock, pop)
                        Page.HostPlan -> HostPlanScreen(social, socialActions, clock, pop) { id -> pages = pages.dropLast(1) + Page.Plan(id) }
                        is Page.Plan -> PlanDetailScreen(page.id, social, socialActions) {
                            socialActions.closePlan()
                            pop()
                        }
                        is Page.Thread -> ThreadScreen(page.matchId, social, socialActions, clock.nowMillis, pop) { goTab(Tab.PLANS) }
                    }
                }
            }
        }
        if (top == null) {
            TabBar(
                tab,
                focusActive = state.focus != null,
                badges = mapOf(Tab.PEOPLE to social.incoming.isNotEmpty()),
                modifier = contentModifier.align(Alignment.BottomCenter),
            ) { tab = it }
        }
        NoticeBanner(social.notice, socialActions::dismissNotice, contentModifier)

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
private fun TabBar(current: Tab, focusActive: Boolean, badges: Map<Tab, Boolean>, modifier: Modifier = Modifier, onSelect: (Tab) -> Unit) {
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
                                if (t == Tab.FOCUS && focusActive) {
                                    Box(Modifier.size(8.dp).align(Alignment.TopEnd).offset(x = 3.dp, y = (-1).dp).clip(CircleShape).background(Palette.Green))
                                }
                                if (badges[t] == true) {
                                    Box(Modifier.size(8.dp).align(Alignment.TopEnd).offset(x = 3.dp, y = (-1).dp).clip(CircleShape).background(Palette.Red))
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
