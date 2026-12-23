package com.choicky.app.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.choicky.app.net.SocialActions
import com.choicky.app.net.SocialPhase
import com.choicky.app.net.SocialState
import com.choicky.app.ui.components.Button
import com.choicky.app.ui.components.ButtonStyle
import com.choicky.app.ui.components.Field
import com.choicky.app.ui.components.Gap
import com.choicky.app.ui.components.GlowMark
import com.choicky.app.ui.components.INTRO_MARK
import com.choicky.app.ui.components.LocalInsets
import com.choicky.app.ui.components.LocalIntro
import com.choicky.app.ui.components.LocalSite
import com.choicky.app.ui.components.NavBar
import com.choicky.app.ui.components.Spinner
import com.choicky.app.ui.components.arrive
import com.choicky.app.ui.components.tap
import com.choicky.app.ui.theme.Palette
import com.choicky.app.ui.theme.Ty
import com.choicky.core.social.Accounts
import com.choicky.core.social.SocialLimits
import kotlinx.coroutines.delay

/**
 * The first screen, and what shows when there's nothing else to show:
 * starting up, no server in this build, or the server unreachable.
 */
@Composable
fun WelcomeScreen(social: SocialState, actions: SocialActions, onCreate: () -> Unit, onSignIn: () -> Unit) {
    val insets = LocalInsets.current
    val intro = LocalIntro.current
    // Straight after the opening, its mark and name glide into place here: start where they land.
    val handedOver = remember { !intro.done }
    val rise = remember { Animatable(if (handedOver) 0f else 24f) }
    val cast = remember { Animatable(if (handedOver) 1f else 0f) }
    LaunchedEffect(Unit) { rise.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = 120f)) }
    LaunchedEffect(Unit) {
        delay(280)
        cast.animateTo(1f, tween(1100, easing = FastOutSlowInEasing))
    }
    DisposableEffect(Unit) {
        onDispose {
            intro.markAt = null
            intro.nameAt = null
        }
    }
    val shown = if (handedOver && !intro.done) 0f else 1f
    Box(Modifier.fillMaxSize().padding(top = insets.top, bottom = insets.bottom)) {
        Column(
            Modifier.align(Alignment.Center).padding(horizontal = 32.dp).padding(bottom = 120.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.onGloballyPositioned { intro.markAt = it.boundsInRoot() }, contentAlignment = Alignment.Center) {
                // The mark's own light, warming the dark behind it as the shadow ring slides out
                Box(
                    Modifier.size(260.dp).graphicsLayer { alpha = 0.35f + 0.65f * cast.value }
                        .background(Brush.radialGradient(listOf(Palette.Glow.copy(alpha = 0.22f), Palette.Clay.copy(alpha = 0.06f), Color.Transparent))),
                )
                GlowMark(
                    INTRO_MARK,
                    Modifier.graphicsLayer {
                        alpha = shown
                        translationY = rise.value.dp.toPx()
                    },
                    cast = cast.value,
                )
            }
            Gap(18.dp)
            Text(
                "Choicky",
                style = Ty.largeTitle.copy(fontSize = 58.sp, lineHeight = 60.sp),
                color = Palette.Label,
                modifier = Modifier.onGloballyPositioned { intro.nameAt = it.boundsInRoot() }.graphicsLayer { alpha = shown },
            )
            Gap(8.dp)
            Text(
                "Meet people through the things you love doing.",
                style = Ty.body,
                color = Palette.Label2,
                textAlign = TextAlign.Center,
                modifier = Modifier.arrive(0, distance = 10.dp),
            )
        }
        // Nothing to tap until the opening has handed over
        if (intro.open) Column(
            Modifier.align(Alignment.BottomCenter).widthIn(max = 480.dp).fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp).arrive(2),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            when (val phase = social.phase) {
                SocialPhase.Loading -> Spinner(Modifier.padding(bottom = 40.dp))
                SocialPhase.Unavailable -> Text(
                    "This build isn't connected to a Choicky server.",
                    style = Ty.footnote,
                    color = Palette.Label2,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(bottom = 40.dp),
                )
                is SocialPhase.Offline -> {
                    Text(phase.message, style = Ty.subhead, color = Palette.Label2, textAlign = TextAlign.Center)
                    Gap(16.dp)
                    Button("Try again", Modifier.fillMaxWidth(), loading = social.busy, onClick = actions::reconnect)
                }
                else -> {
                    Button("Create account", Modifier.fillMaxWidth(), onClick = onCreate)
                    Gap(4.dp)
                    Button("I have an account", Modifier.fillMaxWidth(), style = ButtonStyle.Plain, onClick = onSignIn)
                    Gap(10.dp)
                    Text("For people ${SocialLimits.MIN_AGE} and over.", style = Ty.caption, color = Palette.Label3)
                }
            }
        }
    }
}

/** Email and password, for a new account or an existing one. */
@Composable
fun AccountScreen(creating: Boolean, social: SocialState, actions: SocialActions, onBack: () -> Unit, onSwitch: () -> Unit, onForgot: (String) -> Unit = {}) {
    val insets = LocalInsets.current
    var email by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var tried by remember { mutableStateOf(false) }
    val problem = Accounts.emailProblem(email)
        ?: if (creating) Accounts.passwordProblem(password, email) else if (password.isEmpty()) "Enter your password." else null

    fun submit() {
        tried = true
        if (problem != null) return
        if (creating) actions.signUp(email.trim(), password) else actions.signIn(email.trim(), password)
    }

    Column(Modifier.fillMaxSize().padding(top = insets.top, bottom = insets.ime)) {
        NavBar(onBack = onBack)
        // Scrolls, so the button is still reachable with the keyboard up or large text.
        Column(Modifier.widthIn(max = 520.dp).fillMaxWidth().align(Alignment.CenterHorizontally).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Gap(12.dp)
            Text(if (creating) "Create your account" else "Welcome back", style = Ty.largeTitle, color = Palette.Label)
            Gap(6.dp)
            Text(
                if (creating) "You'll use these to sign in. Your email is never shown to anyone." else "Sign in with your email and password.",
                style = Ty.subhead,
                color = Palette.Label2,
            )
            Gap(28.dp)
            Field(
                email,
                { email = it },
                "Email",
                keyboard = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                maxLength = SocialLimits.EMAIL_MAX,
            )
            Gap(10.dp)
            Field(
                password,
                { password = it },
                if (creating) "Password (at least ${SocialLimits.PASSWORD_MIN} characters)" else "Password",
                keyboard = KeyboardOptions(imeAction = ImeAction.Done),
                password = true,
                maxLength = SocialLimits.PASSWORD_MAX,
            )
            if (tried && problem != null) {
                Text(problem, style = Ty.footnote, color = Palette.Red, modifier = Modifier.padding(top = 10.dp, start = 4.dp))
            }
            Gap(24.dp)
            if (creating) {
                Consent()
                Gap(16.dp)
            }
            Button(if (creating) "Create account" else "Sign in", Modifier.fillMaxWidth(), loading = social.busy, onClick = ::submit)
            Gap(8.dp)
            Text(
                if (creating) "I already have an account" else "Create a new account",
                style = Ty.subhead,
                color = Palette.Accent,
                modifier = Modifier.align(Alignment.CenterHorizontally).tap(role = Role.Button, onClick = onSwitch).padding(14.dp),
            )
            if (!creating) Text(
                "Forgot your password?",
                style = Ty.subhead,
                color = Palette.Label2,
                modifier = Modifier.align(Alignment.CenterHorizontally).tap(role = Role.Button) { onForgot(email.trim()) }.padding(14.dp),
            )
        }
    }
}

/** What creating an account means, said before the button: age, and the terms and privacy policy, linked. */
@Composable
private fun Consent() {
    val site = LocalSite.current
    val link = TextLinkStyles(SpanStyle(color = Palette.Accent))
    val text = buildAnnotatedString {
        append("By creating an account, you confirm you're 18 or older and agree to our ")
        if (site.isEmpty()) append("Terms of Use") else withLink(LinkAnnotation.Url("$site/terms.html", link)) { append("Terms of Use") }
        append(" and ")
        if (site.isEmpty()) append("Privacy Policy") else withLink(LinkAnnotation.Url("$site/privacy.html", link)) { append("Privacy Policy") }
        append(".")
    }
    Text(text, style = Ty.footnote, color = Palette.Label2, modifier = Modifier.padding(horizontal = 4.dp))
}
