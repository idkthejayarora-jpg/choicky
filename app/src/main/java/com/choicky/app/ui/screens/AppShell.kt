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
import androidx.compose.runtime.LaunchedEffect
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
import com.choicky.app.ui.NoScreenTime
import com.choicky.app.ui.ScreenTime
import com.choicky.app.ui.ScreenTimeActions
import com.choicky.app.ui.components.Atmosphere
import com.choicky.app.ui.components.Backdrop
import com.choicky.app.ui.components.Glass
import com.choicky.app.ui.components.Glyph
import com.choicky.app.ui.components.GlyphIcon
import com.choicky.app.ui.components.Hairline
import com.choicky.app.ui.components.Material
import com.choicky.app.ui.components.Shapes
import com.choicky.app.ui.components.glassLayer
import com.choicky.app.ui.theme.LocalFonts
import com.choicky.app.ui.theme.Palette
import com.choicky.core.Clock

/** Plans is home: the app is for getting out and doing things with people. */
enum class Tab(val glyph: Glyph, val label: String) {
    PLANS(Glyph.Calendar, "Plans"),
    PEOPLE(Glyph.People, "People"),
    CHATS(Glyph.Chat, "Chats"),
    YOU(Glyph.Person, "You"),
}

/** Screens pushed over the tabs, iOS-style: they slide in from the right and hide the tab bar. */
sealed interface Page {
    data object Settings : Page
    data object ScreenTime : Page
    data object EditProfile : Page
    data object HostPlan : Page
    data class Plan(val id: String) : Page
    data class Thread(val matchId: String) : Page
}

/**
 * Root of the app. Until the person is signed in with a profile, the whole
 * screen is the welcome flow; after that, the tabbed shell.
 *
 * [homeRequest] goes up by one each time something outside the UI (the
 * screen-time notification) asks to show Plans.
 */
@Composable
fun ChoickyRoot(
    social: SocialState,
    socialActions: SocialActions,
    clock: Clock,
    contentModifier: Modifier,
    back: BackSlot,
    screenTime: ScreenTime = ScreenTime(),
    screenTimeActions: ScreenTimeActions = NoScreenTime,
    initialTab: Tab = Tab.PLANS,
    initialPages: List<Page> = emptyList(),
    homeRequest: Int = 0,
) {
    val night = clock.hour >= 22 || clock.hour < 6
    Box(Modifier.fillMaxSize().background(Palette.Base)) {
        Backdrop(Modifier.glassLayer(0f), atmosphere = if (night) Atmosphere.Night else Atmosphere.Calm, litFraction = if (night) 0.55f else 0.3f)
        if (social.ready) {
            AppShell(social, socialActions, screenTime, screenTimeActions, clock, contentModifier, back, initialTab, initialPages, homeRequest)
        } else {
            Box(Modifier.fillMaxSize().glassLayer(1f)) {
                Box(contentModifier.fillMaxSize()) { WelcomeFlow(social, socialActions, clock, back) }
            }
            NoticeBanner(social.notice, socialActions::dismissNotice, contentModifier)
        }
    }
}

@Composable
fun AppShell(
    social: SocialState,
    socialActions: SocialActions = NoSocial,
    screenTime: ScreenTime,
    screenTimeActions: ScreenTimeActions,
    clock: Clock,
    contentModifier: Modifier = Modifier,
    back: BackSlot,
    initialTab: Tab = Tab.PLANS,
    initialPages: List<Page> = emptyList(),
    homeRequest: Int = 0,
) {
    var tab by remember { mutableStateOf(initialTab) }
    var pages by remember { mutableStateOf(initialPages) }
    val push: (Page) -> Unit = { p -> if (pages.lastOrNull() != p) pages = pages + p }
    val pop: () -> Unit = { pages = pages.dropLast(1) }
    /** Leaves every pushed page and shows [t]: used when a page links to a tab. */
    val goTab: (Tab) -> Unit = { t ->
        pages = emptyList()
        tab = t
    }
    LaunchedEffect(homeRequest) { if (homeRequest > 0) goTab(Tab.PLANS) }

    back(pages.isNotEmpty() || tab != Tab.PLANS) {
        if (pages.isNotEmpty()) pop() else tab = Tab.PLANS
    }

    val top = pages.lastOrNull()
    Box(Modifier.fillMaxSize()) {
        // Layer 0 (the sky) is drawn by ChoickyRoot. Layer 1: the scrolling screens. Glass
        // inside the screens blurs the sky; the tab bar, outside both, blurs everything under it.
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
                                Tab.PLANS -> PlansScreen(social, socialActions, { push(Page.Plan(it)) }, { push(Page.HostPlan) })
                                Tab.PEOPLE -> PeopleScreen(social, socialActions) { goTab(Tab.PLANS) }
                                Tab.CHATS -> ChatsScreen(social, socialActions, clock.nowMillis, { push(Page.Thread(it)) }) { goTab(Tab.PEOPLE) }
                                Tab.YOU -> YouScreen(
                                    social, socialActions, screenTime,
                                    onEditProfile = { push(Page.EditProfile) },
                                    onOpenScreenTime = { push(Page.ScreenTime) },
                                    onOpenSettings = { push(Page.Settings) },
                                )
                            }
                        }
                        Page.Settings -> SettingsScreen(social, socialActions, screenTime, onOpenScreenTime = { push(Page.ScreenTime) }, onClose = pop)
                        Page.ScreenTime -> ScreenTimeScreen(screenTime, screenTimeActions, onBack = pop)
                        Page.EditProfile -> EditProfileScreen(social, socialActions, clock, pop)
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
                badges = mapOf(Tab.PEOPLE to social.incoming.isNotEmpty()),
                modifier = contentModifier.align(Alignment.BottomCenter),
            ) { tab = it }
        }
        NoticeBanner(social.notice, socialActions::dismissNotice, contentModifier)
    }
}

/** Floating glass tab bar. The selected tab sits on a lighter lozenge, the way newer iOS tab bars do. */
@Composable
private fun TabBar(current: Tab, badges: Map<Tab, Boolean>, modifier: Modifier = Modifier, onSelect: (Tab) -> Unit) {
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
