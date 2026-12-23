package com.choicky.app.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector2D
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.choicky.app.net.SocialActions
import com.choicky.app.net.SocialState
import com.choicky.app.ui.components.Button
import com.choicky.app.ui.components.ButtonStyle
import com.choicky.app.ui.components.Check
import com.choicky.app.ui.components.Chip
import com.choicky.app.ui.components.ChipFlow
import com.choicky.app.ui.components.Empty
import com.choicky.app.ui.components.Gap
import com.choicky.app.ui.components.Glyph
import com.choicky.app.ui.components.GlyphIcon
import com.choicky.app.ui.components.HGap
import com.choicky.app.ui.components.Mark
import com.choicky.app.ui.components.Photo
import com.choicky.app.ui.components.Prefetch
import com.choicky.app.ui.components.RoundButton
import com.choicky.app.ui.components.Shapes
import com.choicky.app.ui.components.Spinner
import com.choicky.app.ui.components.arrive
import com.choicky.app.ui.components.groupFill
import com.choicky.app.ui.components.pressable
import com.choicky.app.ui.components.rim
import com.choicky.app.ui.components.tap
import com.choicky.app.ui.theme.Palette
import com.choicky.app.ui.theme.Ty
import com.choicky.core.social.Geo
import com.choicky.core.social.PublicProfile
import com.choicky.core.social.SocialLimits
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sign
import kotlin.math.sin
import kotlinx.coroutines.CoroutineScope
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
    var handoff by mutableFloatStateOf(BEHIND)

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
    // Every like, by swipe or by button, sets off the burst over the deck.
    var likes by remember { mutableIntStateOf(0) }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 6.dp, bottom = 6.dp).arrive(0), verticalAlignment = Alignment.CenterVertically) {
            Text("Discover", style = Ty.title1, color = Palette.Label, modifier = Modifier.weight(1f))
            RoundButton(Glyph.Sliders, size = 40.dp, background = Color.Transparent, tint = Palette.Label, iconSize = 22.dp, description = "Filters", onClick = onFilters)
        }
        Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 10.dp).arrive(1, distance = 36.dp), contentAlignment = Alignment.Center) {
            when {
                !social.deckLoaded -> Spinner()
                social.deck.isEmpty() && deck.leaving.isEmpty() -> Empty(
                    "You're all caught up",
                    "You've seen everyone who fits both ways for now. A plan is another way to meet people, and people you meet at one come first here.",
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
                        if (like) likes++
                        deck.lastPassed = if (like) null else card.id
                        actions.swipe(card.id, like)
                    },
                    onOpen = onOpen,
                    onThrower = { throwTop = it },
                )
            }
            LikeBurst(likes)
        }
        val top = social.deck.firstOrNull()
        // With nobody left there's nothing to press, except to bring back the last one passed.
        if (top == null) {
            if (social.passed != null) Button("Take back the last pass", Modifier.align(Alignment.CenterHorizontally).padding(bottom = 14.dp), style = ButtonStyle.Plain, onClick = actions::rewind)
            return@Column
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 4.dp).arrive(3),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RoundButton(
                Glyph.Rewind, size = 44.dp, background = Color.Transparent, tint = Palette.Label, iconSize = 18.dp, enabled = social.passed != null, description = "Take back the last pass",
                onClick = actions::rewind,
            )
            HGap(18.dp)
            RoundButton(Glyph.Close, size = 58.dp, background = Color.Transparent, tint = Palette.Label, iconSize = 22.dp, description = "Pass") { throwTop?.invoke(false) }
            HGap(30.dp)
            val canLike = social.likesLeft > 0
            Box(contentAlignment = Alignment.Center) {
                if (canLike) Box(Modifier.size(88.dp).background(Brush.radialGradient(listOf(Palette.Glow.copy(alpha = 0.28f), Color.Transparent)), CircleShape))
                Box(
                    Modifier.size(68.dp).clip(CircleShape)
                        .background(if (canLike) Brush.verticalGradient(listOf(Palette.Glow, Palette.Accent, Color(0xFFB89A78))) else Brush.verticalGradient(listOf(Palette.Surface2, Palette.Surface2)))
                        .pressable(enabled = canLike, haptic = true) { throwTop?.invoke(true) },
                    contentAlignment = Alignment.Center,
                ) {
                    GlyphIcon(Glyph.HeartFilled, if (canLike) Palette.OnAccent else Palette.Label3, size = 28.dp, description = "Like")
                }
            }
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

        val progress = (abs(offset.value.x) / threshold).coerceIn(0f, 1f)
        val canLikeNow by rememberUpdatedState(canLike)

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
                val s = BEHIND + (1f - BEHIND) * progress
                Card(next, 0, Modifier.fillMaxSize().graphicsLayer { scaleX = s; scaleY = s })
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
                    likeAmount = (offset.value.x / threshold).coerceIn(-1f, 1f),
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
                    likeAmount = if (l.like) 1f else -1f,
                )
            }
        }
    }
}

/** One card: full-bleed photo, photo dots, and the essentials over a soft shade at the bottom. */
@Composable
private fun Card(p: PublicProfile, photo: Int, modifier: Modifier, likeAmount: Float = 0f, onInfo: (() -> Unit)? = null) {
    Box(modifier.clip(Shapes.Card).background(Palette.Surface).rim(Shapes.Card, strong = true)) {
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
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC0C0B0A), Color(0xF20C0B0A)))),
        )
        Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                p.metAt?.let {
                    Text(
                        "Met at $it",
                        style = Ty.caption.copy(fontWeight = FontWeight.SemiBold),
                        color = Palette.OnAccent,
                        modifier = Modifier.clip(Shapes.Capsule).background(Palette.Glow).padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                    Gap(10.dp)
                }
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(p.name, style = Ty.largeTitle, color = Palette.Label)
                    HGap(10.dp)
                    Text("${p.age}", style = Ty.title1.copy(fontStyle = FontStyle.Italic), color = Palette.Glow, modifier = Modifier.padding(bottom = 2.dp))
                }
                Gap(2.dp)
                Text(
                    listOfNotNull(p.lookingFor?.short, p.distanceKm?.let { Geo.label(it.toDouble()) }).joinToString(" · "),
                    style = Ty.subhead,
                    color = Palette.Label2,
                )
                p.why?.let {
                    Gap(6.dp)
                    Text(it, style = Ty.subhead.copy(fontWeight = FontWeight.Medium), color = Palette.Glow)
                }
                val shown = p.sharedHobbies.ifEmpty { p.hobbies }.take(3)
                if (shown.isNotEmpty()) {
                    Gap(10.dp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        shown.forEach { h ->
                            val both = h in p.sharedHobbies
                            Text(
                                hobbyName(h),
                                style = Ty.footnote.copy(fontWeight = if (both) FontWeight.SemiBold else FontWeight.Medium),
                                color = if (both) Palette.OnAccent else Palette.Label,
                                maxLines = 1,
                                modifier = Modifier.clip(Shapes.Capsule)
                                    .background(if (both) Palette.Accent else Color.White.copy(alpha = 0.08f))
                                    .border(1.dp, if (both) Color.Transparent else Palette.EdgeStrong, Shapes.Capsule)
                                    .padding(horizontal = 11.dp, vertical = 5.dp),
                            )
                        }
                    }
                }
            }
            if (onInfo != null) {
                RoundButton(Glyph.Info, size = 36.dp, background = Color.White.copy(alpha = 0.2f), tint = Color.White, iconSize = 20.dp, description = "Profile", onClick = onInfo)
            }
        }
        // What letting go would do: a heart on the left as you drag right, a cross on the right as you drag left.
        if (likeAmount > 0.02f) {
            Badge(Glyph.HeartFilled, Palette.Glow, likeAmount, Modifier.align(Alignment.TopStart))
        } else if (likeAmount < -0.02f) {
            Badge(Glyph.Close, Palette.Label2, -likeAmount, Modifier.align(Alignment.TopEnd))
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

/** What letting go would do: a ring with a heart or a cross, brightening as you drag. */
@Composable
private fun Badge(glyph: Glyph, color: Color, amount: Float, modifier: Modifier) {
    Box(
        modifier.padding(22.dp).size(70.dp).graphicsLayer {
            alpha = amount
            val s = 0.6f + 0.4f * amount
            scaleX = s
            scaleY = s
            rotationZ = if (glyph == Glyph.HeartFilled) -12f * (1f - amount) else 12f * (1f - amount)
        }.clip(CircleShape).background(Color.Black.copy(alpha = 0.35f)).border(2.5.dp, color, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        GlyphIcon(glyph, color, size = 30.dp)
    }
}

/**
 * The like: a heart pops over the deck while two rings spread from it, the lit one and its
 * shadow (the logo, thrown outward), with a scatter of sparks. Plays each time [likes] goes up.
 */
@Composable
private fun LikeBurst(likes: Int) {
    if (likes == 0) return
    val p = remember(likes) { Animatable(0f) }
    LaunchedEffect(likes) { p.animateTo(1f, tween(900, easing = LinearOutSlowInEasing)) }
    val t = p.value
    if (t >= 1f) return
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val base = 34.dp.toPx()
            val grow = 1f - (1f - t) * (1f - t)
            val r = base + grow * size.minDimension * 0.34f
            val fade = (1f - t)
            val w = 3.dp.toPx() * (1f - t * 0.6f)
            // the shadow ring, a beat behind and off to the left
            val lag = ((t - 0.08f) / 0.92f).coerceIn(0f, 1f)
            val rs = base + (1f - (1f - lag) * (1f - lag)) * size.minDimension * 0.3f
            drawCircle(Palette.Clay.copy(alpha = 0.7f * (1f - lag)), rs, Offset(center.x - rs * 0.5f, center.y), style = Stroke(w * 0.85f))
            repeat(2) { k -> drawCircle(Palette.Glow.copy(alpha = 0.12f * fade), r, center, style = Stroke(w * (3.5f + k * 3f))) }
            drawCircle(Palette.Glow.copy(alpha = 0.95f * fade), r, center, style = Stroke(w))
            BURST.forEach { (a, sp) ->
                val d = base + grow * size.minDimension * (0.22f + 0.24f * sp)
                drawCircle(Palette.Glow.copy(alpha = 0.9f * fade), 2.4.dp.toPx() * fade + 1f, Offset(center.x + cos(a) * d, center.y + sin(a) * d))
            }
        }
        val pop = when {
            t < 0.25f -> 0.4f + (t / 0.25f) * 0.95f
            t < 0.45f -> 1.35f - ((t - 0.25f) / 0.2f) * 0.25f
            else -> 1.1f
        }
        Box(
            Modifier.size(84.dp).graphicsLayer { scaleX = pop; scaleY = pop; alpha = if (t < 0.6f) 1f else (1f - (t - 0.6f) / 0.4f) }
                .clip(CircleShape).background(Brush.verticalGradient(listOf(Palette.Glow, Palette.Accent))),
            contentAlignment = Alignment.Center,
        ) {
            GlyphIcon(Glyph.HeartFilled, Palette.OnAccent, size = 38.dp)
        }
    }
}

private val BURST = List(14) { i -> (i * 2.39996f) to (((i * 7) % 5) / 5f) }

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
            Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 6.dp, bottom = 12.dp)) {
                Text(p.name, style = Ty.title1, color = Palette.Label)
                HGap(8.dp)
                Text("${p.age}", style = Ty.title2.copy(fontWeight = FontWeight.Normal), color = Palette.Label2)
            }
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
    Column(Modifier.fillMaxWidth().clip(Shapes.Card).background(Palette.Surface2).padding(horizontal = 20.dp, vertical = 22.dp)) {
        Text(qa.first, style = Ty.subhead, color = Palette.Label2)
        Gap(8.dp)
        Text(qa.second, style = Ty.title2, color = Palette.Label)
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
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 6.dp, bottom = 6.dp).arrive(0), verticalAlignment = Alignment.CenterVertically) {
            Text("Discover", style = Ty.title1, color = Palette.Label, modifier = Modifier.weight(1f))
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Column(
                Modifier.widthIn(max = 440.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Mark(76.dp, Modifier.arrive(1))
                Gap(18.dp)
                Text("Set up Discover", style = Ty.title1, color = Palette.Label, textAlign = TextAlign.Center, modifier = Modifier.arrive(1))
                Gap(8.dp)
                Text(
                    "Everyone here shows their photos and prompts, and so do you. A few more things and you're in. Plans work already.",
                    style = Ty.subhead,
                    color = Palette.Label2,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.arrive(2),
                )
                Gap(22.dp)
                Column(Modifier.fillMaxWidth().arrive(3).clip(Shapes.Card).background(groupFill).rim(Shapes.Card).padding(vertical = 6.dp)) {
                    ToDo("What you're looking for", input?.lookingFor?.label ?: "Friends, dating, or not sure yet", input?.lookingFor != null)
                    ToDo("Photos", "$photos of ${SocialLimits.PHOTOS_MIN}", photos >= SocialLimits.PHOTOS_MIN)
                    ToDo("Prompts", "$answers of ${SocialLimits.PROMPTS}", answers >= SocialLimits.PROMPTS)
                }
                Gap(22.dp)
                Button("Set up Discover", Modifier.fillMaxWidth().arrive(4), onClick = onSetUp)
                Gap(4.dp)
                Button("Browse plans", Modifier.fillMaxWidth().arrive(4), style = ButtonStyle.Plain, onClick = onPlans)
            }
        }
    }
}

@Composable
private fun ToDo(title: String, detail: String, done: Boolean) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Check(done)
        HGap(14.dp)
        Column(Modifier.weight(1f)) {
            Text(title, style = Ty.body.copy(fontWeight = FontWeight.Medium), color = if (done) Palette.Label2 else Palette.Label)
            Text(detail, style = Ty.footnote, color = Palette.Label3)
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
    Column(Modifier.fillMaxWidth().clip(Shapes.Card).background(Palette.Surface2).padding(20.dp)) {
        Text(if (p.sharedHobbies.isNotEmpty()) "You both like" else "Hobbies", style = Ty.subhead, color = Palette.Label2)
        Gap(12.dp)
        ChipFlow {
            val ordered = p.sharedHobbies + p.hobbies.filterNot { it in p.sharedHobbies }
            ordered.forEach { h -> Chip(hobbyName(h), selected = h in p.sharedHobbies) }
        }
    }
}
