package com.choicky.app.ui.screens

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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.choicky.app.net.SocialActions
import com.choicky.app.net.SocialState
import com.choicky.app.ui.components.BarButton
import com.choicky.app.ui.components.Button
import com.choicky.app.ui.components.ButtonStyle
import com.choicky.app.ui.components.Field
import com.choicky.app.ui.components.Gap
import com.choicky.app.ui.components.LocalInsets
import com.choicky.app.ui.components.NavBar
import com.choicky.app.ui.theme.Palette
import com.choicky.app.ui.theme.Ty
import com.choicky.core.social.Accounts
import com.choicky.core.social.SocialLimits

private const val CODE = 6

/** Six letters and digits, however they're typed or pasted. */
private fun cleanCode(s: String) = s.uppercase().filter { it.isLetterOrDigit() }.take(CODE)

@Composable
private fun CodeField(code: String, onCode: (String) -> Unit) {
    // Room for a pasted code with spaces round it; cleaned as it goes in.
    Field(
        code,
        { onCode(cleanCode(it)) },
        "6-character code",
        keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Next),
        style = Ty.title3.copy(letterSpacing = 0.2.em),
    )
}

/**
 * Forgotten passwords, in two steps: the email to send a code to, then the code and a new
 * password. It never says whether an address has an account.
 */
@Composable
fun ForgotScreen(social: SocialState, actions: SocialActions, startEmail: String, onBack: () -> Unit) {
    val insets = LocalInsets.current
    val sentTo = social.resetFor
    var email by rememberSaveable { mutableStateOf(startEmail) }
    var code by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var tried by remember(sentTo) { mutableStateOf(false) }
    val problem = if (sentTo == null) Accounts.emailProblem(email) else if (code.length < CODE) "Enter the code from the email." else Accounts.passwordProblem(password, sentTo)

    Column(Modifier.fillMaxSize().padding(top = insets.top, bottom = insets.ime)) {
        NavBar(onBack = onBack)
        Column(Modifier.widthIn(max = 520.dp).fillMaxWidth().align(Alignment.CenterHorizontally).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Gap(12.dp)
            Text(if (sentTo == null) "Forgot your password?" else "Check your email", style = Ty.largeTitle, color = Palette.Label, modifier = Modifier.semantics { heading() })
            Gap(6.dp)
            Text(
                if (sentTo == null) "We'll email you a code to set a new one."
                else "If $sentTo has an account, a code is on its way. It works for 30 minutes. Look in spam too.",
                style = Ty.subhead,
                color = Palette.Label2,
            )
            Gap(28.dp)
            if (sentTo == null) {
                Field(email, { email = it }, "Email", keyboard = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Done), maxLength = SocialLimits.EMAIL_MAX)
            } else {
                CodeField(code) { code = it }
                Gap(10.dp)
                Field(password, { password = it }, "New password (at least ${SocialLimits.PASSWORD_MIN} characters)", keyboard = KeyboardOptions(imeAction = ImeAction.Done), password = true, maxLength = SocialLimits.PASSWORD_MAX)
            }
            if (tried && problem != null) Text(problem, style = Ty.footnote, color = Palette.Red, modifier = Modifier.padding(top = 10.dp, start = 4.dp))
            Gap(24.dp)
            Button(if (sentTo == null) "Email me a code" else "Set password and sign in", Modifier.fillMaxWidth(), loading = social.busy) {
                tried = true
                if (problem == null) {
                    if (sentTo == null) actions.forgotPassword(email.trim()) else actions.resetPassword(sentTo, code, password)
                }
            }
            if (sentTo != null) {
                Gap(4.dp)
                Button("Send it again", Modifier.fillMaxWidth(), style = ButtonStyle.Plain, enabled = !social.busy) { actions.forgotPassword(sentTo) }
            }
        }
    }
}

/** Confirming your email, asked for the first time you host: people should be able to trust who invited them. */
@Composable
fun VerifyEmailView(email: String, social: SocialState, actions: SocialActions, onClose: () -> Unit) {
    var code by rememberSaveable { mutableStateOf("") }
    // A fresh one each time: the one from signing up has usually expired by now.
    LaunchedEffect(Unit) { actions.sendEmailCode() }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 20.dp)) {
        NavBar("Confirm your email", trailing = { BarButton("Close", onClick = onClose) })
        Text("Hosts confirm their email, so people know there's someone real behind a plan. Enter the code we're sending to $email.", style = Ty.subhead, color = Palette.Label2, modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp))
        Gap(8.dp)
        CodeField(code) { code = it }
        Gap(16.dp)
        Button("Confirm", Modifier.fillMaxWidth(), enabled = code.length == CODE, loading = social.busy) { actions.verifyEmail(code) }
        Button("Send a new code", Modifier.fillMaxWidth(), style = ButtonStyle.Plain, enabled = !social.busy, onClick = actions::sendEmailCode)
    }
}
