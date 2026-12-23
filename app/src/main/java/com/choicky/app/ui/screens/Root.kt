package com.choicky.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import com.choicky.app.net.SocialActions
import com.choicky.app.net.SocialPhase
import com.choicky.app.net.SocialState
import com.choicky.app.ui.BackSlot
import com.choicky.app.ui.Device
import com.choicky.app.ui.ScreenTime
import com.choicky.app.ui.ScreenTimeActions
import com.choicky.app.ui.components.Arrival
import com.choicky.app.ui.components.Emphasized
import com.choicky.app.ui.components.Glide
import com.choicky.app.ui.components.Glyph
import com.choicky.app.ui.components.GlyphIcon
import com.choicky.app.ui.components.LocalInsets
import com.choicky.app.ui.components.LocalIntro
import com.choicky.app.ui.components.Shapes
import com.choicky.app.ui.components.Sheet
import com.choicky.app.ui.components.Toast
import com.choicky.app.ui.components.afterIntro
import com.choicky.app.ui.components.backdrop
import com.choicky.app.ui.components.barGlass
import com.choicky.app.ui.components.chosen
import com.choicky.app.ui.components.daylight
import com.choicky.app.ui.components.rim
import com.choicky.app.ui.components.tap
import com.choicky.app.ui.theme.Day
import com.choicky.app.ui.theme.Palette
import com.choicky.app.ui.theme.Ty
import com.choicky.core.Clock
import com.choicky.core.social.Chore
import com.choicky.core.social.ChoreKind
import com.choicky.core.social.Chores
import com.choicky.core.social.Commute
import com.choicky.core.social.PublicProfile
import com.choicky.core.social.Worlds
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull

enum class Tab(val label: String, val glyph: Glyph) {
    Discover("Discover", Glyph.Cards),
    Plans("Plans", Glyph.Calendar),
    /** In the middle: it's the one about right now. */
    Chores("Chores", Glyph.Gap),
    Matches("Matches", Glyph.Chat),
    Profile("Profile", Glyph.Person),
}

/** The app's big steps, in order: what the root shows. */
private enum class Stage { Welcome, Account, Onboarding, App }

/** Screens pushed over the tabs. */
sealed interface Route {
    data class Thread(val matchId: String) : Route
    data class Plan(val id: String) : Route
    data class PlanChat(val id: String) : Route
    /** Hosting a plan; [hobby] starts it on a hobby, e.g. one you share with a match. */
    data class Host(val hobby: String? = null, /** An idea to start from, by id. */ val idea: String? = null, val area: String? = null) : Route
    /** The city's map, on one [area] or all of it. */
    data class Atlas(val area: String? = null) : Route
    /** The trains you take. */
    data object Trains : Route
    data class Chore(val id: String) : Route
    /** Posting a chore; [kind] starts it on what you tapped. */
    data class PostChore(val kind: ChoreKind? = null, val area: String? = null, val train: Commute? = null) : Route
    data object EditProfile : Route
    data object ScreenTime : Route
    /** Setting up Discover: photos, prompts and the questions sign-up skipped. */
    data object DiscoverSetup : Route
}

/** The pushed screens as strings, so turning the phone comes back to the same place. */
private val RouteSaver = listSaver<SnapshotStateList<Route>, String>(
    save = { stack ->
        stack.map { r ->
            when (r) {
                is Route.Thread -> "thread:${r.matchId}"
                is Route.Plan -> "plan:${r.id}"
                is Route.PlanChat -> "chat:${r.id}"
                is Route.Host -> "host:${r.hobby.orEmpty()}|${r.idea.orEmpty()}|${r.area.orEmpty()}"
                is Route.Atlas -> "atlas:${r.area.orEmpty()}"
                Route.Trains -> "trains:"
                is Route.Chore -> "chore:${r.id}"
                is Route.PostChore -> "post:${r.kind?.name.orEmpty()}|${r.area.orEmpty()}|${r.train?.let { "${it.line},${it.towards},${it.slot}" }.orEmpty()}"
                Route.EditProfile -> "edit:"
                Route.ScreenTime -> "time:"
                Route.DiscoverSetup -> "setup:"
            }
        }
    },
    restore = { saved ->
        saved.mapNotNull<String, Route> { s ->
            val id = s.substringAfter(':')
            when (s.substringBefore(':')) {
                "thread" -> Route.Thread(id)
                "plan" -> Route.Plan(id)
                "chat" -> Route.PlanChat(id)
                "host" -> id.split('|').map { it.ifEmpty { null } }.let { Route.Host(it.getOrNull(0), it.getOrNull(1), it.getOrNull(2)) }
                "atlas" -> Route.Atlas(id.ifEmpty { null })
                "trains" -> Route.Trains
                "chore" -> Route.Chore(id)
                "post" -> id.split('|').map { it.ifEmpty { null } }.let { p ->
                    val t = p.getOrNull(2)?.split(',')
                    Route.PostChore(ChoreKind.entries.firstOrNull { it.name == p.getOrNull(0) }, p.getOrNull(1), if (t?.size == 3) Commute(t[0], t[1].toIntOrNull() ?: 0, t[2].toIntOrNull() ?: 17, 0, true) else null)
                }
                "edit" -> Route.EditProfile
                "time" -> Route.ScreenTime
                "setup" -> Route.DiscoverSetup
                else -> null
            }
        }.toMutableStateList()
    },
)

/** Where to start; previews use it to open a particular screen. */
data class Start(
    /** Null: Discover once it's set up, and Plans until then. */
    val tab: Tab? = null,
    val routes: List<Route> = emptyList(),
    val filters: Boolean = false,
    val viewing: PublicProfile? = null,
    val creating: Boolean? = null,
    val step: Int = 0,
    val draft: Draft = Draft(),
)

/** The whole app: welcome and sign-in, the profile builder, or the five tabs. */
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
    /** A plan to open, from a shared link or a reminder; waits until there's an account to open it in. */
    openPlan: String? = null,
    onPlanOpened: () -> Unit = {},
    /** A chat to open, from a match or message notification. */
    openChat: String? = null,
    onChatOpened: () -> Unit = {},
    /** A plan's group chat to open, from its notification. */
    openPlanChat: String? = null,
    onPlanChatOpened: () -> Unit = {},
    /** A chore, its chat or the board, from a notification or a reminder. */
    openChore: ChoreLink? = null,
    onChoreOpened: () -> Unit = {},
) {
    // Signing up or in, and which: null on the welcome screen.
    var creating by remember { mutableStateOf(start.creating) }
    val stage = when (social.phase) {
        SocialPhase.NeedsProfile -> Stage.Onboarding
        SocialPhase.Ready -> Stage.App
        SocialPhase.SignedOut -> if (creating != null) Stage.Account else Stage.Welcome
        else -> Stage.Welcome
    }
    // Setting a new password, and the email it was opened with.
    var forgot by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(stage) {
        if (stage == Stage.Onboarding || stage == Stage.App) {
            creating = null
            forgot = null
        }
    }
    fun leaveForgot() {
        if (social.resetFor != null) actions.cancelReset() else forgot = null
    }
    back(stage == Stage.Account) { if (forgot != null) leaveForgot() else creating = null }

    val intro = LocalIntro.current
    // The opening animation waits for the session, then hands over to the right first screen.
    SideEffect {
        intro.ready = social.phase != SocialPhase.Loading
        intro.toWelcome = stage == Stage.Welcome
    }
    // Under the opening animation, nothing is there yet: not for screen readers, and nothing to
    // find and tap through it.
    Box(Modifier.fillMaxSize().backdrop().then(if (intro.open) Modifier else Modifier.clearAndSetSemantics { })) {
        AnimatedContent(
            stage,
            transitionSpec = {
                // Further in comes up from slightly smaller; back out settles from slightly larger
                val on = targetState.ordinal > initialState.ordinal
                (fadeIn(tween(420, 90, Emphasized)) + scaleIn(tween(560, 60, Emphasized), initialScale = if (on) 0.95f else 1.04f)) togetherWith
                    (fadeOut(tween(220)) + scaleOut(tween(320, easing = Glide), targetScale = if (on) 1.04f else 0.96f))
            },
            label = "stage",
        ) { s ->
            Box(Modifier.fillMaxSize().backdrop()) {
                when (s) {
                    Stage.Onboarding -> OnboardingScreen(social, actions, device, clock, back, start.step, start.draft)
                    Stage.App -> Shell(social, actions, device, clock, back, screenTime, screenTimeActions, openPlans, start, openPlan, onPlanOpened, openChat, onChatOpened, openPlanChat, onPlanChatOpened, openChore, onChoreOpened)
                    Stage.Account -> {
                        val mode = creating ?: true
                        val email = forgot
                        if (email != null) ForgotScreen(social, actions, email, onBack = ::leaveForgot)
                        else AccountScreen(mode, social, actions, onBack = { creating = null }, onSwitch = { creating = !mode }, onForgot = { forgot = it })
                    }
                    Stage.Welcome -> WelcomeScreen(social, actions, onCreate = { creating = true }, onSignIn = { creating = false })
                }
            }
        }
        Toast(social.notice, actions::dismissNotice)
        UpdateCard(device)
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
    openPlan: String?,
    onPlanOpened: () -> Unit,
    openChat: String?,
    onChatOpened: () -> Unit,
    openPlanChat: String?,
    onPlanChatOpened: () -> Unit,
    openChore: ChoreLink?,
    onChoreOpened: () -> Unit,
) {
    val insets = LocalInsets.current
    // Plans works from the first minute; Discover needs photos and prompts first. So that's where
    // someone new lands, rather than on a list of things still to do.
    val home = if (social.discoverReady) Tab.Discover else Tab.Plans
    var tab by rememberSaveable { mutableStateOf(start.tab ?: home) }
    val stack = rememberSaveable(saver = RouteSaver) { start.routes.toMutableStateList() }
    var pushing by remember { mutableStateOf(true) }
    var filters by remember { mutableStateOf(start.filters) }
    // The profile in the sheet, and whether it came from the deck (so it can be liked or passed).
    var viewing by remember { mutableStateOf(start.viewing) }
    var viewingFromDeck by remember { mutableStateOf(start.viewing != null) }
    var safety by remember { mutableStateOf<PublicProfile?>(null) }
    // What Chores is: the first time you go there, and whenever you ask.
    var explaining by rememberSaveable { mutableStateOf(false) }
    var verifying by remember { mutableStateOf(false) }
    val verify = (verifying || social.askVerify) && social.me?.emailVerified == false
    fun closeVerify() {
        verifying = false
        actions.dismissVerify()
    }

    // Someone from a guest list or a group chat, once their profile has loaded.
    LaunchedEffect(social.person) {
        social.person?.let {
            viewing = it
            viewingFromDeck = false
            actions.closePerson()
        }
    }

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

    LaunchedEffect(openPlan) {
        if (openPlan != null) {
            stack.clear()
            tab = Tab.Plans
            push(Route.Plan(openPlan))
            onPlanOpened()
        }
    }

    LaunchedEffect(openChat) {
        if (openChat != null) {
            stack.clear()
            tab = Tab.Matches
            push(Route.Thread(openChat))
            onChatOpened()
        }
    }

    LaunchedEffect(openPlanChat) {
        if (openPlanChat != null) {
            stack.clear()
            tab = Tab.Plans
            push(Route.Plan(openPlanChat))
            push(Route.PlanChat(openPlanChat))
            onPlanChatOpened()
        }
    }

    LaunchedEffect(openChore) {
        if (openChore != null) {
            stack.clear()
            tab = Tab.Chores
            openChore.id?.let { id ->
                push(Route.Chore(id))
                if (openChore.chat) push(Route.PlanChat(id))
            }
            if (openChore.trains) push(Route.Trains)
            onChoreOpened()
        }
    }

    // Not over a chore someone opened from a notification: they've come for that.
    LaunchedEffect(tab, stack.isEmpty(), social.choresSeen) {
        if (tab == Tab.Chores && stack.isEmpty() && !social.choresSeen) explaining = true
    }
    fun explained() {
        explaining = false
        if (!social.choresSeen) actions.sawChores()
    }

    val sheetOpen = filters || viewing != null || safety != null || verify
    back(explaining || sheetOpen || stack.isNotEmpty() || tab != home) {
        when {
            explaining -> explained()
            verify -> closeVerify()
            safety != null -> safety = null
            viewing != null -> viewing = null
            filters -> filters = false
            stack.isNotEmpty() -> pop()
            else -> tab = home
        }
    }

    val day by animateFloatAsState(if (tab == Tab.Chores) 1f else 0f, tween(620), label = "day")
    Box(Modifier.fillMaxSize()) {
        AnimatedContent(
            stack.lastOrNull(),
            transitionSpec = {
                // Going in: the new screen glides over from the right while the one behind sinks
                // back and dims. Coming out: the reverse, with the leaving screen kept on top.
                if (pushing) {
                    (slideInHorizontally(tween(460, easing = Glide)) { it * 2 / 5 } + fadeIn(tween(260, 40))) togetherWith
                        (scaleOut(tween(460, easing = Glide), targetScale = 0.93f) + fadeOut(tween(420), 0.15f))
                } else {
                    ((scaleIn(tween(460, easing = Glide), initialScale = 0.93f) + fadeIn(tween(360), 0.15f)) togetherWith
                        (slideOutHorizontally(tween(420, easing = Glide)) { it * 2 / 5 } + fadeOut(tween(300, 60)))).apply { targetContentZIndex = -1f }
                }
            },
            label = "nav",
        ) { route ->
            Box(Modifier.fillMaxSize().backdrop()) {
                when (route) {
                    // Daylight comes up as you go into Chores, behind the status bar too.
                    null -> Column(Modifier.fillMaxSize().daylight(day)) {
                        Box(Modifier.weight(1f).fillMaxWidth().padding(top = insets.top)) {
                            // Changing tabs: the old one goes quickly, the new one rises into place
                            AnimatedContent(
                                tab,
                                transitionSpec = {
                                    (fadeIn(tween(320, 80, Emphasized)) + scaleIn(tween(420, 80, Emphasized), initialScale = 0.965f)) togetherWith fadeOut(tween(110))
                                },
                                label = "tab",
                            ) { shown ->
                                Arrival {
                                    when (shown) {
                                        Tab.Discover -> DiscoverScreen(
                                            social, actions,
                                            onOpen = { viewing = it; viewingFromDeck = true },
                                            onFilters = { filters = true },
                                            onSetUp = { push(Route.DiscoverSetup) },
                                            onPlans = { tab = Tab.Plans },
                                        )
                                        Tab.Plans -> PlansScreen(social, actions, clock, onOpen = { push(Route.Plan(it)) }, onHost = { push(Route.Host(it)) }, onAtlas = { push(Route.Atlas()) }, onIdea = { push(Route.Host(idea = it.id)) })
                                        Tab.Chores -> ChoresScreen(social, actions, clock, onOpen = { push(Route.Chore(it)) }, onPost = { push(Route.PostChore(it)) }, onHow = { explaining = true }, onTrains = { push(Route.Trains) })
                                        Tab.Matches -> MatchesScreen(social, actions, clock, onPlans = { tab = Tab.Plans }) { push(Route.Thread(it)) }
                                        Tab.Profile -> ProfileScreen(
                                            social, actions, device, screenTime,
                                            onEdit = { push(Route.EditProfile) },
                                            onPreview = { social.me?.profile?.let { viewing = it; viewingFromDeck = false } },
                                            onFilters = { filters = true },
                                            onScreenTime = { push(Route.ScreenTime) },
                                            onPlans = { tab = Tab.Plans },
                                            onVerify = { verifying = true },
                                        )
                                    }
                                }
                            }
                        }
                        TabBar(
                            tab,
                            waiting = buildMap {
                                if (social.newMatches.isNotEmpty()) put(Tab.Matches, "new match")
                                if (social.myPlans.any { it.checkInOpen && it.going > 1 }) put(Tab.Plans, "say who came")
                                val asking = social.chores.mine.sumOf { it.asking }
                                when {
                                    asking > 0 -> put(Tab.Chores, "$asking asking to come")
                                    social.chores.mine.any { it.afterOpen && !it.answered } -> put(Tab.Chores, "say how it went")
                                    !social.choresSeen -> put(Tab.Chores, "new")
                                }
                            },
                        ) { tab = it }
                    }
                    is Route.Thread -> ThreadScreen(
                        route.matchId, social, actions, clock, onBack = ::pop,
                        onProfile = { viewing = it.other; viewingFromDeck = false },
                        onPlan = { push(Route.Plan(it)) },
                        onHost = { hobby -> push(Route.Host(hobby)) },
                    )
                    is Route.Plan -> PlanDetailScreen(route.id, social, actions, device, clock, onBack = ::pop, onChat = { push(Route.PlanChat(route.id)) }, onPerson = actions::openPerson)
                    is Route.PlanChat -> PlanChatScreen(route.id, social, actions, clock, onBack = ::pop, onPerson = actions::openPerson)
                    is Route.Host -> HostPlanScreen(social, actions, clock, onBack = ::pop, onPosted = { id -> pop(); push(Route.Plan(id)) }, startHobby = route.hobby, idea = Worlds[social.me?.profile?.city]?.ideas?.firstOrNull { it.id == route.idea }, startArea = route.area)
                    is Route.Atlas -> AtlasScreen(
                        social, actions, clock, route.area, onBack = ::pop, onPlan = { push(Route.Plan(it)) }, onChore = { push(Route.Chore(it)) },
                        onIdea = { push(Route.Host(idea = it.id)) }, onHost = { push(Route.Host(area = it)) }, onPostChore = { push(Route.PostChore(area = it)) },
                    )
                    Route.Trains -> TrainsScreen(social, actions, onBack = ::pop, onRide = { push(Route.PostChore(ChoreKind.RIDE, train = it)) })
                    is Route.Chore -> ChoreScreen(route.id, social, actions, device, clock, onBack = ::pop, onChat = { push(Route.PlanChat(route.id)) }, onPerson = actions::openPerson)
                    is Route.PostChore -> PostChoreScreen(social, actions, device, clock, onBack = ::pop, onPosted = { id -> pop(); push(Route.Chore(id)) }, startKind = route.kind, startArea = route.area, train = route.train)
                    Route.EditProfile -> EditProfileScreen(social, actions, clock, onBack = ::pop)
                    Route.ScreenTime -> ScreenTimeScreen(screenTime, screenTimeActions, onBack = ::pop)
                    Route.DiscoverSetup -> DiscoverSetupScreen(social, actions, device, clock, back, onClose = ::pop)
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
                    onSafety = if (isMe) null else ({ safety = p; viewing = null }),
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
                talked = match?.lastMessage != null,
                onUnmatch = { match?.let { actions.unmatch(it.id) }; done() },
                onBlock = { actions.block(p.id); done() },
                onReport = { kind, reason, share -> actions.report(p.id, kind, reason, share); done() },
                onClose = { safety = null },
            )
        }
        Sheet(verify, onDismiss = ::closeVerify) {
            VerifyEmailView(social.me?.email.orEmpty(), social, actions, onClose = ::closeVerify)
        }

        AnimatedVisibility(explaining, enter = fadeIn(tween(260)), exit = fadeOut(tween(260)) + scaleOut(tween(320, easing = Glide), targetScale = 1.04f)) {
            ChoresIntro(onSee = ::explained, onPost = {
                explained()
                push(Route.PostChore())
            })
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

/**
 * The tabs: a floating capsule dock. The current tab is a sand pill with its name (sky in Chores); the others
 * are just their icons (each still carries its name for screen readers). A dot marks a tab with
 * something [waiting], and says what.
 */
@Composable
private fun TabBar(current: Tab, waiting: Map<Tab, String>, onSelect: (Tab) -> Unit) {
    val insets = LocalInsets.current
    Box(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = insets.bottom + 10.dp).afterIntro(), contentAlignment = Alignment.Center) {
        Row(
            Modifier.widthIn(max = 440.dp).fillMaxWidth().height(62.dp).clip(Shapes.Capsule).barGlass()
                .rim(Shapes.Capsule, strong = true).padding(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Tab.entries.forEach { t ->
                val on = t == current
                // Room for the name at the text size they've chosen.
                val w by animateFloatAsState(if (on) (1.9f * LocalDensity.current.fontScale).coerceIn(1.9f, 3.1f) else 1f, spring(dampingRatio = 0.7f, stiffness = 420f), label = "tab")
                val light = if (t == Tab.Chores) Day.Sky else Palette.Accent
                val fill by animateFloatAsState(if (on) 1f else 0f, tween(260, easing = Glide), label = "pill")
                Row(
                    Modifier.weight(w).fillMaxHeight().clip(Shapes.Capsule)
                        .background(light.copy(alpha = fill))
                        .chosen(on)
                        .semantics { waiting[t]?.let { stateDescription = it } }
                        .tap(role = Role.Tab) { onSelect(t) },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box {
                        GlyphIcon(t.glyph, if (on) Palette.OnAccent else Palette.Label2, size = 21.dp, description = if (on) null else t.label)
                        if (t in waiting) {
                            Box(Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = (-2).dp).size(9.dp).clip(CircleShape).background(if (on) Palette.OnAccent else if (t == Tab.Chores) Day.Sky else Palette.Glow))
                        }
                    }
                    AnimatedVisibility(on, enter = fadeIn(tween(220)) + expandHorizontally(), exit = fadeOut(tween(120)) + shrinkHorizontally()) {
                        Text(
                            t.label,
                            style = Ty.subhead.copy(fontWeight = FontWeight.SemiBold),
                            color = Palette.OnAccent,
                            maxLines = 1,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }
            }
        }
    }
}
