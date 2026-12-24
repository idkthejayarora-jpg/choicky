package com.choicky.app.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector2D
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.choicky.app.net.SocialActions
import com.choicky.app.net.SocialState
import com.choicky.app.ui.components.BottomAction
import com.choicky.app.ui.components.Button
import com.choicky.app.ui.components.ButtonStyle
import com.choicky.app.ui.components.Cell
import com.choicky.app.ui.components.Check
import com.choicky.app.ui.components.Emphasized
import com.choicky.app.ui.components.Empty
import com.choicky.app.ui.components.Gap
import com.choicky.app.ui.components.Glyph
import com.choicky.app.ui.components.GlyphIcon
import com.choicky.app.ui.components.Group
import com.choicky.app.ui.components.HGap
import com.choicky.app.ui.components.LargeTitle
import com.choicky.app.ui.components.Page
import com.choicky.app.ui.components.Photo
import com.choicky.app.ui.components.Prefetch
import com.choicky.app.ui.components.RoundButton
import com.choicky.app.ui.components.Shapes
import com.choicky.app.ui.components.Spinner
import com.choicky.app.ui.components.tap
import com.choicky.app.ui.theme.Palette
import com.choicky.app.ui.theme.Ty
import com.choicky.core.social.Geo
import com.choicky.core.social.PublicProfile
import com.choicky.core.social.SocialLimits
import kotlin.math.abs
import kotlin.math.sign
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** How far, as a share of the card's width, a card must travel to count as a swipe. */
private const val THRESHOLD = 0.3f

/** Or how fast, in dp per second, whatever the distance. */
private const val FLING_DP = 900f

/** The most a card tilts, in degrees, at a full card's width. */
private const val TILT = 11f

private const val BEHIND = 0.94f

private class Leaving(val card: PublicProfile, val photo: Int, val offset: Animatable<Offset, AnimationVector2D>, val like: Boolean)

/** The deck's moving parts: cards still flying off, and the scale the next card starts from. */
@Stable
private class DeckState(val scope: CoroutineScope) {
    val leaving = mutableStateListOf<Leaving>()
    var handoff by mutableFloatStateOf(1f)

    /** How far the top card has been dragged, -1 (pass) to 1 (like); the buttons under it answer. */
    var pull by mutableStateOf<() -> Float>({ 0f })

    /** The card last passed: if it's on top again it was taken back, and comes in from where it left. */
    var lastPassed: String? = null
}

/**
 * Discover: one card at a time. Drag it right to like, left to pass, or use
 * the buttons. Tap the sides of the photo to page through photos, the bottom
 * to see the whole profile.
 */
@Composable
fun DiscoverScreen(
    social: SocialState,
    actions: SocialActions,
    onOpen: (PublicProfile) -> Unit,
    onFilters: () -> Unit,
    onSetUp: () -> Unit = {},
    onPlans: () -> Unit = {},
) {
    if (!social.discoverReady) return SetUpDiscover(social, onSetUp, onPlans)
    LaunchedEffect(Unit) { if (!social.deckLoaded) actions.refreshDeck() }
    val scope = rememberCoroutineScope()
    val deck = remember { DeckState(scope) }
    // Set by the deck; lets the buttons throw the top card the same way a drag does.
    var throwTop by remember { mutableStateOf<((Boolean) -> Unit)?>(null) }
    var liked by remember { mutableIntStateOf(0) }

    Column(Modifier.fillMaxSize()) {
        LargeTitle("Discover") { RoundButton(Glyph.Sliders, background = Color.Transparent, iconSize = 22.dp, description = "Filters", onClick = onFilters) }
        Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
            when {
                !social.deckLoaded -> Spinner()
                social.deck.isEmpty() && deck.leaving.isEmpty() -> Empty(
                    "You're all caught up",
                    "People you meet at a plan come first here, so go to one.",
                ) {
                    Button("Find a plan", onClick = onPlans)
                    Gap(6.dp)
                    Button("Adjust filters", style = ButtonStyle.Plain, onClick = onFilters)
                }
                else -> Deck(
                    cards = social.deck,
                    state = deck,
                    canLike = social.likesLeft > 0,
                    returned = social.deck.firstOrNull()?.id?.let { it == deck.lastPassed } == true,
                    onSwipe = { card, like ->
                        if (like) liked++
                        deck.lastPassed = if (like) null else card.id
                        actions.swipe(card.id, like)
                    },
                    onOpen = onOpen,
                    onThrower = { throwTop = it },
                )
            }
        }
        val top = social.deck.firstOrNull()
        // With nobody left there's nothing to press, except to bring back the last one passed.
        if (top == null) {
            if (social.passed != null) Button("Take back the last pass", Modifier.align(Alignment.CenterHorizontally).padding(bottom = 14.dp), style = ButtonStyle.Plain, onClick = actions::rewind)
            return@Column
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RoundButton(
                Glyph.Rewind, size = 44.dp, background = Color.Transparent, tint = Palette.Label, iconSize = 18.dp, enabled = social.passed != null, description = "Take back the last pass",
                onClick = actions::rewind,
            )
            HGap(18.dp)
            RoundButton(Glyph.Close, Modifier.graphicsLayer { val a = (-deck.pull()).coerceIn(0f, 1f); scaleX = 1f + 0.22f * a; scaleY = 1f + 0.22f * a }, size = 60.dp, tint = Palette.Label, iconSize = 22.dp, description = "Pass") { throwTop?.invoke(false) }
            HGap(30.dp)
            val canLike = social.likesLeft > 0
            RoundButton(Glyph.HeartFilled, Modifier.beat(liked).graphicsLayer { val a = deck.pull().coerceIn(0f, 1f); scaleX = 1f + 0.22f * a; scaleY = 1f + 0.22f * a }, size = 60.dp, background = if (canLike) Palette.Accent else Palette.Surface2, tint = Palette.OnAccent, iconSize = 26.dp, enabled = canLike, description = "Like") { throwTop?.invoke(true) }
            // As wide as the take-back button and its gap, so pass and like stay centred.
            HGap(56.dp)
        }
        Text(
            if (social.likesLeft > 0) "${social.likesLeft} likes left today" else "No likes left today. Passing still works.",
            style = Ty.caption,
            color = Palette.Label3,
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp, bottom = 10.dp),
        )
    }
}

@Composable
private fun Deck(
    cards: List<PublicProfile>,
    state: DeckState,
    canLike: Boolean,
    returned: Boolean,
    onSwipe: (PublicProfile, Boolean) -> Unit,
    onOpen: (PublicProfile) -> Unit,
    onThrower: (((Boolean) -> Unit)?) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.widthIn(max = 520.dp).fillMaxSize()) {
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }
        val threshold = widthPx * THRESHOLD
        val flingPx = with(density) { FLING_DP.dp.toPx() }
        val top = cards.firstOrNull()
        val next = cards.getOrNull(1)

        // Fresh per card: a new top card always starts centred, scaling up from where the card behind was.
        val offset = remember(top?.id) { Animatable(if (returned) Offset(-widthPx * 1.2f, 0f) else Offset.Zero, Offset.VectorConverter) }
        LaunchedEffect(top?.id) { if (returned) offset.animateTo(Offset.Zero, spring(dampingRatio = 0.8f, stiffness = 300f)) }
        val topScale = remember(top?.id) { Animatable(state.handoff) }
        var photo by remember(top?.id) { mutableIntStateOf(0) }
        LaunchedEffect(top?.id) { topScale.animateTo(1f, spring(dampingRatio = 0.8f, stiffness = 420f)) }

        Prefetch(cards.take(4).flatMap { it.photos.take(2) }, widthPx.toInt())

        val canLikeNow by rememberUpdatedState(canLike)
        SideEffect { state.pull = { (offset.value.x / threshold).coerceIn(-1f, 1f) } }

        fun fling(card: PublicProfile, like: Boolean, velocity: Offset) {
            val from = offset.value
            state.handoff = BEHIND + (1f - BEHIND) * (abs(from.x) / threshold).coerceIn(0f, 1f)
            val anim = Animatable(from, Offset.VectorConverter)
            val leaving = Leaving(card, if (card.id == top?.id) photo else 0, anim, like)
            state.leaving += leaving
            onSwipe(card, like)
            state.scope.launch {
                val dir = if (like) 1f else -1f
                val target = Offset(dir * widthPx * 1.6f, from.y + velocity.y * 0.12f + heightPx * 0.04f)
                val v = if (sign(velocity.x) == dir && abs(velocity.x) > flingPx) velocity else Offset(dir * flingPx * 2.2f, velocity.y)
                anim.animateTo(target, spring(dampingRatio = 1f, stiffness = Spring.StiffnessLow), initialVelocity = v)
                state.leaving.remove(leaving)
            }
        }

        val currentTop by rememberUpdatedState(top)
        val currentFling by rememberUpdatedState<(PublicProfile, Boolean) -> Unit> { card, like -> fling(card, like, Offset.Zero) }
        LaunchedEffect(Unit) {
            onThrower { like ->
                val card = currentTop ?: return@onThrower
                if (like && !canLikeNow) return@onThrower
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                currentFling(card, like)
            }
        }

        val gestures = Modifier
            .pointerInput(top?.id) {
                if (top == null) return@pointerInput
                val tracker = VelocityTracker()
                var crossed = false
                detectDragGestures(
                    onDragStart = {
                        tracker.resetTracking()
                        crossed = false
                    },
                    onDragEnd = {
                        val v = tracker.calculateVelocity().let { Offset(it.x, it.y) }
                        val x = offset.value.x
                        val decided = when {
                            x > threshold || (v.x > flingPx && x > 0) -> true
                            x < -threshold || (v.x < -flingPx && x < 0) -> false
                            else -> null
                        }
                        if (decided == null || (decided && !canLikeNow)) {
                            state.scope.launch { offset.animateTo(Offset.Zero, spring(dampingRatio = 0.62f, stiffness = 480f), initialVelocity = v) }
                        } else {
                            fling(top, decided, v)
                        }
                    },
                    onDragCancel = { state.scope.launch { offset.animateTo(Offset.Zero, spring(dampingRatio = 0.62f, stiffness = 480f)) } },
                ) { change, drag ->
                    change.consume()
                    tracker.addPosition(change.uptimeMillis, change.position)
                    val now = offset.value + drag
                    val past = abs(now.x) > threshold
                    if (past != crossed) {
                        crossed = past
                        if (past) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    state.scope.launch { offset.snapTo(now) }
                }
            }
            .pointerInput(top?.id) {
                if (top == null) return@pointerInput
                detectTapGestures { pos ->
                    when {
                        pos.y > size.height * 0.72f -> onOpen(top)
                        pos.x < size.width * 0.4f -> if (photo > 0) photo-- else haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        else -> if (photo < top.photos.lastIndex) photo++ else haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                }
            }

        // One thing to a screen reader, with everything a swipe or a tap does as named actions.
        val spoken = if (top == null) Modifier else Modifier.clearAndSetSemantics {
            contentDescription = cardSummary(top)
            onClick("Open profile") { onOpen(top); true }
            customActions = listOfNotNull(
                CustomAccessibilityAction("Like") { currentFling(top, true); true }.takeIf { canLike },
                CustomAccessibilityAction("Pass") { currentFling(top, false); true },
            )
        }
        Box(Modifier.fillMaxSize().then(spoken).then(gestures)) {
            if (next != null) {
                // Every one of these is read in the layer, not while composing: a drag moves pictures that are already drawn.
                Card(next, 0, Modifier.fillMaxSize().graphicsLayer {
                    val s = BEHIND + (1f - BEHIND) * (abs(offset.value.x) / threshold).coerceIn(0f, 1f)
                    scaleX = s
                    scaleY = s
                    transformOrigin = TransformOrigin(0.5f, 0.9f)
                })
            }
            if (top != null) {
                Card(
                    top,
                    photo,
                    Modifier.fillMaxSize().graphicsLayer {
                        translationX = offset.value.x
                        translationY = offset.value.y
                        rotationZ = offset.value.x / widthPx * TILT
                        scaleX = topScale.value
                        scaleY = topScale.value
                        transformOrigin = TransformOrigin(0.5f, 0.9f)
                    },
                    likeAmount = { (offset.value.x / threshold).coerceIn(-1f, 1f) },
                    onInfo = { onOpen(top) },
                )
            }
            state.leaving.forEach { l ->
                Card(
                    l.card,
                    l.photo,
                    Modifier.fillMaxSize().graphicsLayer {
                        translationX = l.offset.value.x
                        translationY = l.offset.value.y
                        rotationZ = l.offset.value.x / widthPx * TILT
                        transformOrigin = TransformOrigin(0.5f, 0.9f)
                    },
                    likeAmount = { if (l.like) 1f else -1f },
                )
            }
        }
    }
}

/** One card: full-bleed photo, photo dots, and the essentials over a soft shade at the bottom. */
@Composable
private fun Card(p: PublicProfile, photo: Int, modifier: Modifier, likeAmount: (() -> Float)? = null, onInfo: (() -> Unit)? = null) {
    Box(modifier.clip(Shapes.Card).background(Palette.Surface)) {
        Photo(p.photos.getOrNull(photo.coerceIn(0, (p.photos.size - 1).coerceAtLeast(0))), Modifier.fillMaxSize(), description = "${p.name}'s photo ${photo + 1}")
        if (p.photos.size > 1) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                p.photos.indices.forEach { i ->
                    Box(Modifier.weight(1f).height(3.dp).clip(Shapes.Capsule).background(Color.White.copy(alpha = if (i == photo) 0.95f else 0.32f)))
                }
            }
        }
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.45f)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xC00F0F0E), Color(0xF00F0F0E)))),
        )
        Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                p.metAt?.let {
                    Text(
                        "Met at $it",
                        style = Ty.caption.copy(fontWeight = FontWeight.SemiBold),
                        color = Palette.OnAccent,
                        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Palette.Accent).padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                    Gap(10.dp)
                }
                Text("${p.name}, ${p.age}", style = Ty.title1, color = Palette.Label)
                Gap(2.dp)
                Text(
                    listOfNotNull(p.lookingFor?.short, p.distanceKm?.let { Geo.label(it.toDouble()) }).joinToString(" · "),
                    style = Ty.subhead,
                    color = Palette.Label2,
                )
                p.why?.let {
                    Gap(6.dp)
                    Text(it, style = Ty.subhead.copy(fontWeight = FontWeight.Medium), color = Palette.Accent)
                }
                val shown = p.sharedHobbies.ifEmpty { p.hobbies }.take(3)
                if (shown.isNotEmpty()) {
                    Gap(6.dp)
                    Text((if (p.sharedHobbies.isEmpty()) "Into " else "You both like ") + hobbyList(shown), style = Ty.callout, color = Palette.Label, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            if (onInfo != null) {
                RoundButton(Glyph.Info, size = 40.dp, background = Color.Transparent, tint = Color.White, iconSize = 24.dp, description = "Profile", onClick = onInfo)
            }
        }
        // What letting go would do: a heart on the left as you drag right, a cross on the right as you drag left.
        if (likeAmount != null) {
            Badge(Glyph.HeartFilled, Palette.Accent, likeAmount, Modifier.align(Alignment.TopStart))
            Badge(Glyph.Close, Palette.Label, { -likeAmount() }, Modifier.align(Alignment.TopEnd))
        }
    }
}

/** A card in words: who, what for, how far, and what the two of you share. */
private fun cardSummary(p: PublicProfile): String = listOfNotNull(
    "${p.name}, ${p.age}",
    p.lookingFor?.label,
    p.distanceKm?.let { Geo.label(it.toDouble()) },
    p.metAt?.let { "Met at $it" },
    p.why,
    p.sharedHobbies.takeIf { it.isNotEmpty() }?.let { "You both like " + it.joinToString { h -> hobbyName(h) } },
    "${p.photos.size} photos",
).joinToString(". ")

/** What letting go would do, coming up as you drag. */
@Composable
private fun Badge(glyph: Glyph, color: Color, amount: () -> Float, modifier: Modifier) {
    Box(
        modifier.padding(18.dp).size(64.dp).graphicsLayer {
            val a = amount().coerceIn(0f, 1f)
            alpha = a
            val s = 0.8f + 0.2f * a
            scaleX = s
            scaleY = s
        }.clip(CircleShape).background(Palette.Bg),
        contentAlignment = Alignment.Center,
    ) { GlyphIcon(glyph, color, size = 28.dp) }
}

/**
 * The whole profile, Hinge-style: photos with the prompt answers and hobbies
 * between them. Shown in a sheet from the deck, a match, or a chat.
 */
@Composable
fun PersonView(
    p: PublicProfile,
    onLike: (() -> Unit)?,
    onPass: (() -> Unit)?,
    /** Null on your own profile. */
    onSafety: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Text("${p.name}, ${p.age}", style = Ty.title1, color = Palette.Label, modifier = Modifier.padding(start = 4.dp, top = 2.dp, bottom = 12.dp))
            val photos = p.photos
            val blocks = mutableListOf<@Composable () -> Unit>()
            val answers = p.answers
            // Photo, answer, photo, hobbies, photo, answer, photo, answer, then the rest.
            val extras = listOf<@Composable () -> Unit>(
                { AnswerBlock(answers.getOrNull(0)?.let { promptText(it.prompt) to it.text }) },
                { Facts(p) },
                { AnswerBlock(answers.getOrNull(1)?.let { promptText(it.prompt) to it.text }) },
                { HobbiesBlock(p) },
                { AnswerBlock(answers.getOrNull(2)?.let { promptText(it.prompt) to it.text }) },
            )
            photos.forEachIndexed { i, id ->
                blocks += { Photo(id, Modifier.fillMaxWidth().aspectRatio(0.8f).clip(Shapes.Card), description = "${p.name}'s photo ${i + 1}") }
                extras.getOrNull(i)?.let { blocks += it }
            }
            extras.drop(photos.size).forEach { blocks += it }
            blocks.forEach {
                it()
                Gap(12.dp)
            }
            if (onSafety != null) Text(
                "Report or block ${p.name}",
                style = Ty.subhead,
                color = Palette.Label2,
                modifier = Modifier.align(Alignment.CenterHorizontally).tap(onClick = onSafety).padding(16.dp),
            )
            Gap(8.dp)
        }
        if (onLike != null || onPass != null) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (onPass != null) Button("Pass", Modifier.weight(1f), style = ButtonStyle.Gray, onClick = onPass)
                if (onLike != null) Button("Like", Modifier.weight(1f), onClick = onLike)
            }
        }
    }
}

@Composable
private fun AnswerBlock(qa: Pair<String, String>?) {
    if (qa == null) return
    Column(Modifier.fillMaxWidth().clip(Shapes.Card).background(Palette.Surface2).padding(18.dp)) {
        Text(qa.first, style = Ty.subhead, color = Palette.Label2)
        Gap(8.dp)
        Text(qa.second, style = Ty.title3, color = Palette.Label)
    }
}

/**
 * Discover before it's set up: what's left (what you're looking for, photos, prompts) and a way to
 * do it. Everyone in the deck has a full profile, and so does anyone who browses it. Plans work
 * already, so there's a way there too.
 */
@Composable
private fun SetUpDiscover(social: SocialState, onSetUp: () -> Unit, onPlans: () -> Unit) {
    val input = social.me?.input
    val photos = social.photos.size
    val answers = input?.answers?.size ?: 0
    Column(Modifier.fillMaxSize()) {
        LargeTitle("Discover")
        Page(Modifier.weight(1f)) {
            Text("Everyone here shows their photos and prompts, so you do too.", style = Ty.callout, color = Palette.Label2, modifier = Modifier.padding(horizontal = 4.dp))
            Gap(16.dp)
            Group {
                Cell("What you're looking for", subtitle = input?.lookingFor?.label ?: "Friends, dating, or not sure yet", leading = { Check(input?.lookingFor != null) })
                Cell("Photos", subtitle = "$photos of ${SocialLimits.PHOTOS_MIN}", leading = { Check(photos >= SocialLimits.PHOTOS_MIN) })
                Cell("Prompts", subtitle = "$answers of ${SocialLimits.PROMPTS}", leading = { Check(answers >= SocialLimits.PROMPTS) }, divider = false)
            }
        }
        BottomAction {
            Button("Set up Discover", Modifier.fillMaxWidth(), onClick = onSetUp)
            Button("Browse plans", Modifier.fillMaxWidth(), style = ButtonStyle.Plain, onClick = onPlans)
        }
    }
}

@Composable
private fun Facts(p: PublicProfile) {
    val facts = listOfNotNull(
        p.lookingFor?.label,
        cityName(p.city),
        p.distanceKm?.let { Geo.label(it.toDouble()) },
        p.religion?.label,
        p.metAt?.let { "Met at $it" },
        p.goingTo?.let { "Also going to $it" },
        p.why,
    )
    Column(Modifier.fillMaxWidth().clip(Shapes.Card).background(Palette.Surface2).padding(vertical = 6.dp)) {
        facts.forEachIndexed { i, f ->
            Text(f, style = Ty.body, color = Palette.Label, modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp))
            if (i < facts.lastIndex) Box(Modifier.padding(start = 20.dp).fillMaxWidth().height(0.5.dp).background(Palette.Separator))
        }
    }
}

@Composable
private fun HobbiesBlock(p: PublicProfile) {
    Column(Modifier.fillMaxWidth().clip(Shapes.Card).background(Palette.Surface2).padding(18.dp)) {
        val both = p.sharedHobbies
        if (both.isNotEmpty()) {
            Text("You both like", style = Ty.subhead, color = Palette.Label2)
            Gap(4.dp)
            Text(both.joinToString(", ") { hobbyName(it) }, style = Ty.title3, color = Palette.Accent)
        }
        val rest = p.hobbies.filterNot { it in both }
        if (rest.isNotEmpty()) {
            if (both.isNotEmpty()) Gap(14.dp)
            Text(if (both.isEmpty()) "Hobbies" else "And", style = Ty.subhead, color = Palette.Label2)
            Gap(4.dp)
            Text(rest.joinToString(", ") { hobbyName(it) }, style = Ty.body, color = Palette.Label)
        }
    }
}

/** A like leaving the button: one ring, going out. */
@Composable
private fun Modifier.beat(likes: Int): Modifier {
    val p = remember { Animatable(1f) }
    LaunchedEffect(likes) {
        if (likes == 0) return@LaunchedEffect
        p.snapTo(0f)
        p.animateTo(1f, tween(480, easing = Emphasized))
    }
    return drawBehind { if (p.value < 1f) drawCircle(Palette.Accent.copy(alpha = 0.8f * (1f - p.value)), 30.dp.toPx() * (1f + 0.75f * p.value), style = Stroke(3.dp.toPx() * (1f - p.value) + 1f)) }
}
