package com.choicky.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.choicky.app.net.SocialActions
import com.choicky.app.net.SocialPhase
import com.choicky.app.net.SocialState
import com.choicky.app.ui.BackSlot
import com.choicky.app.ui.Device
import com.choicky.app.ui.ScreenTime
import com.choicky.app.ui.ScreenTimeActions
import com.choicky.app.ui.components.Divider
import com.choicky.app.ui.components.Glyph
import com.choicky.app.ui.components.GlyphIcon
import com.choicky.app.ui.components.LocalInsets
import com.choicky.app.ui.components.Sheet
import com.choicky.app.ui.components.Toast
import com.choicky.app.ui.components.barGlass
import com.choicky.app.ui.components.tap
import com.choicky.app.ui.theme.Palette
import com.choicky.app.ui.theme.Ty
import com.choicky.core.Clock
import com.choicky.core.social.PublicProfile

enum class Tab(val label: String, val glyph: Glyph) {
    Discover("Discover", Glyph.Cards),
    Plans("Plans", Glyph.Calendar),
    Matches("Matches", Glyph.Chat),
    Profile("Profile", Glyph.Person),
}

/** Screens pushed over the tabs, iOS navigation-stack style. */
sealed interface Route {
    data class Thread(val matchId: String) : Route
    data class Plan(val id: String) : Route
    data object Host : Route
    data object EditProfile : Route
    data object ScreenTime : Route
}

/** Where to start; previews use it to open a particular screen. */
data class Start(
    val tab: Tab = Tab.Discover,
    val routes: List<Route> = emptyList(),
    val filters: Boolean = false,
    val viewing: PublicProfile? = null,
    val creating: Boolean? = null,
    val step: Int = 0,
    val draft: Draft = Draft(),
)

/** The whole app: welcome and sign-in, the profile builder, or the four tabs. */
@Composable
fun ChoickyRoot(
    social: SocialState,
    actions: SocialActions,
    device: Device,
    clock: Clock,
    back: BackSlot,
    screenTime: ScreenTime,
    screenTimeActions: ScreenTimeActions,
    openPlans: Int = 0,
    start: Start = Start(),
) {
    Box(Modifier.fillMaxSize().background(Palette.Bg)) {
        when (social.phase) {
            SocialPhase.NeedsProfile -> OnboardingScreen(social, actions, device, clock, back, start.step, start.draft)
            SocialPhase.Ready -> Shell(social, actions, device, clock, back, screenTime, screenTimeActions, openPlans, start)
            else -> {
                var creating by remember { mutableStateOf(start.creating) }
                val mode = creating
                back(mode != null) { creating = null }
                if (mode != null && social.phase == SocialPhase.SignedOut) {
                    AccountScreen(mode, social, actions, onBack = { creating = null }, onSwitch = { creating = !mode })
                } else {
                    WelcomeScreen(social, actions, onCreate = { creating = true }, onSignIn = { creating = false })
                }
            }
        }
        Toast(social.notice, actions::dismissNotice)
    }
}

@Composable
private fun Shell(
    social: SocialState,
    actions: SocialActions,
    device: Device,
    clock: Clock,
    back: BackSlot,
    screenTime: ScreenTime,
    screenTimeActions: ScreenTimeActions,
    openPlans: Int,
    start: Start,
) {
    val insets = LocalInsets.current
    var tab by rememberSaveable { mutableStateOf(start.tab) }
    val stack = remember { mutableStateListOf<Route>().also { it.addAll(start.routes) } }
    var pushing by remember { mutableStateOf(true) }
    var filters by remember { mutableStateOf(start.filters) }
    // The profile in the sheet, and whether it came from the deck (so it can be liked or passed).
    var viewing by remember { mutableStateOf(start.viewing) }
    var viewingFromDeck by remember { mutableStateOf(start.viewing != null) }
    var safety by remember { mutableStateOf<PublicProfile?>(null) }

    fun push(r: Route) {
        pushing = true
        stack += r
    }

    fun pop() {
        pushing = false
        if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex)
    }

    LaunchedEffect(openPlans) {
        if (openPlans > 0) {
            stack.clear()
            tab = Tab.Plans
        }
    }

    val sheetOpen = filters || viewing != null || safety != null
    back(sheetOpen || stack.isNotEmpty() || tab != Tab.Discover) {
        when {
            safety != null -> safety = null
            viewing != null -> viewing = null
            filters -> filters = false
            stack.isNotEmpty() -> pop()
            else -> tab = Tab.Discover
        }
    }

    Box(Modifier.fillMaxSize()) {
        AnimatedContent(
            stack.lastOrNull(),
            transitionSpec = {
                if (pushing) {
                    slideInHorizontally(tween(320)) { it } togetherWith slideOutHorizontally(tween(320)) { -it / 3 } + fadeOut(tween(320), 0.6f)
                } else {
                    slideInHorizontally(tween(300)) { -it / 3 } + fadeIn(tween(300), 0.6f) togetherWith slideOutHorizontally(tween(300)) { it }
                }
            },
            label = "nav",
        ) { route ->
            Box(Modifier.fillMaxSize().background(Palette.Bg)) {
                when (route) {
                    null -> Column(Modifier.fillMaxSize()) {
                        Box(Modifier.weight(1f).fillMaxWidth().padding(top = insets.top)) {
                            when (tab) {
                                Tab.Discover -> DiscoverScreen(social, actions, onOpen = { viewing = it; viewingFromDeck = true }, onFilters = { filters = true })
                                Tab.Plans -> PlansScreen(social, actions, onOpen = { push(Route.Plan(it)) }, onHost = { push(Route.Host) })
                                Tab.Matches -> MatchesScreen(social, actions, clock) { push(Route.Thread(it)) }
                                Tab.Profile -> ProfileScreen(
                                    social, actions, device, screenTime,
                                    onEdit = { push(Route.EditProfile) },
                                    onPreview = { social.me?.profile?.let { viewing = it; viewingFromDeck = false } },
                                    onFilters = { filters = true },
                                    onScreenTime = { push(Route.ScreenTime) },
                                )
                            }
                        }
                        TabBar(tab, dot = social.newMatches.isNotEmpty()) { tab = it }
                    }
                    is Route.Thread -> ThreadScreen(route.matchId, social, actions, onBack = ::pop, onProfile = { viewing = it.other; viewingFromDeck = false })
                    is Route.Plan -> PlanDetailScreen(route.id, social, actions, onBack = ::pop)
                    Route.Host -> HostPlanScreen(social, actions, clock, onBack = ::pop, onPosted = { id -> pop(); push(Route.Plan(id)) })
                    Route.EditProfile -> EditProfileScreen(social, actions, clock, onBack = ::pop)
                    Route.ScreenTime -> ScreenTimeScreen(screenTime, screenTimeActions, onBack = ::pop)
                }
            }
        }

        Sheet(filters, onDismiss = { filters = false }) {
            FiltersView(social, actions, device, onDone = { filters = false })
        }
        Sheet(viewing != null, onDismiss = { viewing = null }) {
            val p = viewing ?: social.me?.profile
            if (p != null) {
                val isMe = p.id == social.me?.userId
                PersonView(
                    p,
                    onLike = if (viewingFromDeck && !isMe && social.likesLeft > 0) ({ actions.swipe(p.id, true); viewing = null }) else null,
                    onPass = if (viewingFromDeck && !isMe) ({ actions.swipe(p.id, false); viewing = null }) else null,
                    onSafety = { if (!isMe) { safety = p; viewing = null } },
                )
            }
        }
        Sheet(safety != null, onDismiss = { safety = null }) {
            val p = safety ?: return@Sheet
            val match = social.matches.firstOrNull { it.other.id == p.id }
            fun done() {
                safety = null
                if (match != null && (stack.lastOrNull() as? Route.Thread)?.matchId == match.id) pop()
            }
            SafetyView(
                p.name,
                matched = match != null,
                onUnmatch = { match?.let { actions.unmatch(it.id) }; done() },
                onBlock = { actions.block(p.id); done() },
                onReport = { reason -> actions.report(p.id, reason); done() },
                onClose = { safety = null },
            )
        }

        val match = social.newMatch
        AnimatedVisibility(match != null, enter = fadeIn(tween(1)), exit = fadeOut(tween(220))) {
            var last by remember { mutableStateOf(match) }
            if (match != null) last = match
            val m = last ?: return@AnimatedVisibility
            MatchCelebration(
                m,
                myPhoto = social.photos.firstOrNull(),
                onMessage = {
                    actions.dismissMatch()
                    stack.clear()
                    tab = Tab.Matches
                    push(Route.Thread(m.id))
                },
                onDismiss = actions::dismissMatch,
            )
        }
    }
}

@Composable
private fun TabBar(current: Tab, dot: Boolean, onSelect: (Tab) -> Unit) {
    val insets = LocalInsets.current
    Column(Modifier.fillMaxWidth().barGlass()) {
        Divider()
        Row(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 8.dp)) {
            Tab.entries.forEach { t ->
                val on = t == current
                Column(
                    Modifier.weight(1f).fillMaxSize().tap { onSelect(t) }.padding(top = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box {
                        GlyphIcon(t.glyph, if (on) Palette.Accent else Palette.Label2, size = 25.dp)
                        if (dot && t == Tab.Matches) {
                            Box(Modifier.align(Alignment.TopEnd).offset(x = 3.dp, y = (-1).dp).size(9.dp).clip(CircleShape).background(Palette.Red))
                        }
                    }
                    Text(
                        t.label,
                        style = Ty.caption.copy(fontSize = 10.sp, fontWeight = FontWeight.Medium),
                        color = if (on) Palette.Accent else Palette.Label2,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
        }
        Box(Modifier.height(insets.bottom))
    }
}
