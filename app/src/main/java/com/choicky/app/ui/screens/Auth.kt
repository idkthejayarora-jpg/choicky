package com.choicky.app.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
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
import com.choicky.app.ui.components.Wordmark
import com.choicky.app.ui.components.afterIntro
import com.choicky.app.ui.components.tap
import com.choicky.app.ui.theme.Palette
import com.choicky.app.ui.theme.Ty
import com.choicky.core.social.Accounts
import com.choicky.core.social.SocialLimits

/**
 * The first screen, and what shows when there's nothing else to show:
 * starting up, no server in this build, or the server unreachable.
 */
@Composable
fun WelcomeScreen(social: SocialState, actions: SocialActions, onCreate: () -> Unit, onSignIn: () -> Unit) {
    val insets = LocalInsets.current
    val intro = LocalIntro.current
    // Straight after the opening, its mark and name glide into place here: hidden until they land.
    val handedOver = remember { !intro.done }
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
            GlowMark(INTRO_MARK, Modifier.onGloballyPositioned { intro.markAt = it.boundsInRoot() }.graphicsLayer { alpha = shown })
            Gap(18.dp)
            Wordmark(Modifier.onGloballyPositioned { intro.nameAt = it.boundsInRoot() }.graphicsLayer { alpha = shown })
            Gap(8.dp)
            Text("Meet people through the things you love doing.", style = Ty.body.copy(lineBreak = LineBreak.Heading), color = Palette.Label2, textAlign = TextAlign.Center, modifier = Modifier.afterIntro())
        }
        // Nothing to tap until the opening has handed over
        if (intro.open) Column(
            Modifier.align(Alignment.BottomCenter).widthIn(max = 480.dp).fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp).afterIntro(),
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
            Text(if (creating) "Create your account" else "Welcome back", style = Ty.title1, color = Palette.Label)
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
