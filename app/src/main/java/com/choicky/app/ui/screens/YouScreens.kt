package com.choicky.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.choicky.app.net.SocialActions
import com.choicky.app.net.SocialPhase
import com.choicky.app.net.SocialState
import com.choicky.app.ui.BackSlot
import com.choicky.app.ui.ScreenTime
import com.choicky.app.ui.components.ActionButton
import com.choicky.app.ui.components.ButtonKind
import com.choicky.app.ui.components.CircleGlyphButton
import com.choicky.app.ui.components.Gap
import com.choicky.app.ui.components.GlassCard
import com.choicky.app.ui.components.GlassField
import com.choicky.app.ui.components.Glyph
import com.choicky.app.ui.components.GlyphIcon
import com.choicky.app.ui.components.GroupFooter
import com.choicky.app.ui.components.GroupHeader
import com.choicky.app.ui.components.GroupedList
import com.choicky.app.ui.components.HoldButton
import com.choicky.app.ui.components.IconTile
import com.choicky.app.ui.components.ListRow
import com.choicky.app.ui.components.PrimaryButton
import com.choicky.app.ui.components.RowGap
import com.choicky.app.ui.components.ScreenHeader
import com.choicky.app.ui.components.SectionTitle
import com.choicky.app.ui.components.Segmented
import com.choicky.app.ui.components.ValueChevron
import com.choicky.app.ui.theme.Palette
import com.choicky.app.ui.theme.statColor
import com.choicky.core.Clock
import com.choicky.core.Stat
import com.choicky.core.social.Answer
import com.choicky.core.social.Cities
import com.choicky.core.social.Gender
import com.choicky.core.social.Hobbies
import com.choicky.core.social.Intent
import com.choicky.core.social.ProfileInput
import com.choicky.core.social.Prompts
import com.choicky.core.social.SocialLimits
import com.choicky.core.social.problems
import java.time.LocalDate

// ---------------------------------------------------------------- welcome

/** Hobbies shown on the welcome screen: a spread of colours and kinds of plan. */
private val WelcomeHobbies = listOf(
    "bouldering", "chess", "live_music", "pottery", "running", "books",
    "cafe_hopping", "photography", "board_games", "trekking", "stand_up", "cooking",
)

/**
 * Everything before the tabs: the welcome, then phone, code and profile. It
 * follows the account's phase, so it hands over to the tabs by itself once
 * the profile is saved.
 */
@Composable
fun WelcomeFlow(social: SocialState, actions: SocialActions, clock: Clock, back: BackSlot) {
    var started by remember { mutableStateOf(false) }
    var changingServer by remember { mutableStateOf(false) }
    val phase = social.phase
    val canGoBack = phase is SocialPhase.CodeSent || (phase == SocialPhase.SignedOut && started) || changingServer
    back(canGoBack) {
        when {
            phase is SocialPhase.CodeSent -> actions.cancelSignIn()
            changingServer -> changingServer = false
            else -> started = false
        }
    }

    ScreenColumn(bottomSpace = 40.dp) {
        when (phase) {
            SocialPhase.Unavailable -> {
                Hero()
                GlassCard(Modifier.fillMaxWidth(), padding = 20.dp) {
                    Text("Connect to a server", style = MaterialTheme.typography.titleMedium, color = Palette.Label)
                    Text(
                        "This copy of Choicky has no server address built in. Paste your server's address to continue.",
                        style = MaterialTheme.typography.bodyMedium, color = Palette.Label2, modifier = Modifier.padding(top = 4.dp, bottom = 14.dp),
                    )
                    ServerField(social, actions, "Connect")
                }
            }
            SocialPhase.Loading, SocialPhase.Ready -> {
                Hero()
                Text("Connecting…", style = MaterialTheme.typography.bodyLarge, color = Palette.Label2, modifier = Modifier.padding(start = 4.dp))
            }
            is SocialPhase.Offline -> {
                Hero()
                GlassCard(Modifier.fillMaxWidth(), padding = 20.dp, accent = Palette.Orange) {
                    Text("Can't connect", style = MaterialTheme.typography.titleMedium, color = Palette.Label)
                    Text(phase.message, style = MaterialTheme.typography.bodyMedium, color = Palette.Label2, modifier = Modifier.padding(top = 4.dp, bottom = 14.dp))
                    PrimaryButton("Try again", Modifier.fillMaxWidth(), onClick = actions::reconnect)
                    Gap(8.dp)
                    if (changingServer) {
                        Gap(6.dp)
                        ServerField(social, actions, "Use this server")
                    } else {
                        ActionButton("Change server", Modifier.fillMaxWidth(), kind = ButtonKind.Plain) { changingServer = true }
                    }
                }
            }
            SocialPhase.SignedOut -> if (!started) {
                Hero()
                PrimaryButton("Get started", Modifier.fillMaxWidth(), sub = "18+ · phone number, no password") { started = true }
                Gap(18.dp)
                PrinciplesCard()
            } else {
                PageTop({ started = false })
                PhoneStep(social, actions)
            }
            is SocialPhase.CodeSent -> {
                PageTop(actions::cancelSignIn)
                CodeStep(phase, social, actions)
            }
            SocialPhase.NeedsProfile -> {
                Title("Your profile", "Hobbies and a few answers. No photos and no bio: people respond to something specific.")
                ProfileEditor(null, clock, "Join", social.busy) { actions.saveProfile(it) }
                Gap(10.dp)
                ActionButton("Sign out", Modifier.fillMaxWidth(), kind = ButtonKind.Plain, onClick = actions::signOut)
            }
        }
    }
}

@Composable
private fun Hero() {
    Gap(44.dp)
    Text("Choicky", style = MaterialTheme.typography.displayMedium, color = Palette.Label)
    Text(
        "Plans and people around the things you like doing.",
        style = MaterialTheme.typography.titleMedium.copy(lineHeight = 24.sp),
        color = Palette.Label2,
        modifier = Modifier.padding(top = 6.dp),
    )
    Gap(24.dp)
    ChipFlow { WelcomeHobbies.forEach { HobbyChip(it, selected = true) } }
    Gap(28.dp)
}

/** The server address, with a button to switch to it. Switching signs you out. */
@Composable
fun ServerField(social: SocialState, actions: SocialActions, buttonLabel: String = "Use this server") {
    var server by remember(social.server) { mutableStateOf(social.server.orEmpty()) }
    GlassField("https://your-app.up.railway.app", server, { server = it.trim() }, glyph = Glyph.Grid, keyboard = KeyboardType.Uri)
    Gap(10.dp)
    ActionButton(
        buttonLabel,
        Modifier.fillMaxWidth(),
        kind = ButtonKind.Tinted,
        enabled = server != social.server.orEmpty() && (server.isEmpty() || server.startsWith("https://") || server.startsWith("http://")),
    ) { actions.setServer(server.ifEmpty { null }) }
}

@Composable
private fun Title(title: String, body: String) {
    Text(title, style = MaterialTheme.typography.displaySmall, color = Palette.Label, modifier = Modifier.padding(top = 10.dp))
    Text(body, style = MaterialTheme.typography.bodyMedium, color = Palette.Label2, modifier = Modifier.padding(top = 4.dp, bottom = 18.dp))
}

/** Adds India's +91 to a bare 10-digit number; anything starting with + is sent as typed. */
fun toE164(raw: String): String {
    val t = raw.trim()
    if (t.startsWith("+")) return t
    val digits = t.filter { it.isDigit() }
    return if (digits.length == 10) "+91$digits" else t
}

@Composable
private fun PhoneStep(social: SocialState, actions: SocialActions) {
    var phone by remember { mutableStateOf("") }
    Title("Your number", "We text you a code to sign in. There's no password.")
    GlassField("+91 98765 43210", phone, { phone = it }, glyph = Glyph.Phone, keyboard = KeyboardType.Phone, maxLength = 20)
    Gap(16.dp)
    PrimaryButton("Send code", Modifier.fillMaxWidth(), enabled = phone.count { it.isDigit() } >= 8 && !social.busy) { actions.startSignIn(toE164(phone)) }
    Gap(14.dp)
    GroupFooter("For people 18 and over. Your number is used to sign you in and is never shown to anyone. By continuing you agree to treat people the way you'd want at a plan: no harassment, no spam, no fake profiles.")
}

@Composable
private fun CodeStep(phase: SocialPhase.CodeSent, social: SocialState, actions: SocialActions) {
    var code by remember(phase.phone) { mutableStateOf("") }
    Title("Enter the code", "We sent a 6-digit code to ${phase.phone}.")
    if (phase.devCode != null) {
        GlassCard(Modifier.fillMaxWidth().padding(bottom = 12.dp), accent = Palette.Orange, onClick = { code = phase.devCode }) {
            Text("Test server: your code is ${phase.devCode}. Tap to fill it in.", style = MaterialTheme.typography.bodyMedium, color = Palette.Label)
        }
    }
    GlassField("123456", code, { code = it.filter(Char::isDigit) }, glyph = Glyph.Lock, keyboard = KeyboardType.NumberPassword, maxLength = 8)
    Gap(16.dp)
    PrimaryButton("Verify", Modifier.fillMaxWidth(), enabled = code.length >= 4 && !social.busy) { actions.verifyCode(code) }
    Gap(10.dp)
    ActionButton("Use another number", Modifier.fillMaxWidth(), kind = ButtonKind.Plain, onClick = actions::cancelSignIn)
}

// -------------------------------------------------------------------- you

/** The You tab: your profile as others see it, the screen-time nudge, and your account. */
@Composable
fun YouScreen(
    social: SocialState,
    actions: SocialActions,
    screenTime: ScreenTime,
    onEditProfile: () -> Unit,
    onOpenScreenTime: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    ScreenColumn {
        ScreenHeader("You") {
            CircleGlyphButton(Glyph.Gear, onClick = onOpenSettings)
        }
        social.me?.profile?.let { profile ->
            ProfileCard(profile) {
                ActionButton("Edit profile", Modifier.fillMaxWidth(), kind = ButtonKind.Tinted, onClick = onEditProfile)
            }
            Text(
                "This is how other people see your profile.",
                style = MaterialTheme.typography.bodySmall,
                color = Palette.Label3,
                modifier = Modifier.padding(start = 4.dp, top = 8.dp),
            )
        }

        SectionTitle("Screen time")
        ScreenTimeCard(screenTime, onOpenScreenTime)

        social.me?.let { me ->
            GroupHeader("Account")
            GroupedList {
                ListRow("Phone", leading = { IconTile(Palette.Green, glyph = Glyph.Phone) }) {
                    Text(me.phone, style = MaterialTheme.typography.bodyLarge, color = Palette.Label2)
                }
                ListRow("Settings", leading = { IconTile(Palette.Graphite, glyph = Glyph.Gear) }, onClick = onOpenSettings) { ValueChevron() }
                ListRow("Sign out", titleColor = Palette.Accent, divider = false, onClick = actions::signOut)
            }
            Gap(16.dp)
            HoldButton("Hold to delete your account", Modifier.fillMaxWidth()) { actions.deleteAccount() }
            GroupFooter("Deletes your profile, likes, matches, messages and plans from the server. This can't be undone.")
        }
    }
}

/** Edit an existing profile. */
@Composable
fun EditProfileScreen(social: SocialState, actions: SocialActions, clock: Clock, onBack: () -> Unit) {
    ScreenColumn(bottomSpace = 40.dp) {
        PageTop(onBack)
        Title("Edit profile", "Changes show in other people's picks from tomorrow.")
        ProfileEditor(social.me?.input, clock, "Save", social.busy) {
            actions.saveProfile(it)
            onBack()
        }
    }
}

/**
 * The profile form: name, date of birth, city, what you're here for, hobbies
 * by category, and up to three prompts. Validation is the same code the server runs.
 */
@Composable
fun ProfileEditor(initial: ProfileInput?, clock: Clock, saveLabel: String, busy: Boolean, onSave: (ProfileInput) -> Unit) {
    val born = initial?.birthDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var day by remember { mutableStateOf(born?.dayOfMonth?.toString().orEmpty()) }
    var month by remember { mutableStateOf(born?.monthValue?.toString().orEmpty()) }
    var year by remember { mutableStateOf(born?.year?.toString().orEmpty()) }
    var city by remember { mutableStateOf(initial?.city.orEmpty()) }
    var intent by remember { mutableStateOf(initial?.intent ?: Intent.FRIENDS) }
    var gender by remember { mutableStateOf(initial?.gender) }
    val interested = remember { mutableStateListOf<Gender>().apply { addAll(initial?.interestedIn.orEmpty()) } }
    val hobbies = remember { mutableStateListOf<String>().apply { addAll(initial?.hobbies.orEmpty()) } }
    val answers = remember { mutableStateListOf<Answer>().apply { addAll(initial?.answers.orEmpty()) } }
    var tried by remember { mutableStateOf(false) }

    val birth = runCatching { LocalDate.of(year.toInt(), month.toInt(), day.toInt()).toString() }.getOrDefault("")
    val input = ProfileInput(
        name = name.trim(),
        birthDate = birth,
        city = city,
        intent = intent,
        gender = if (intent.dating) gender else null,
        interestedIn = if (intent.dating) interested.toList() else emptyList(),
        hobbies = hobbies.toList(),
        answers = answers.map { it.copy(text = it.text.trim()) },
    )
    val problems = input.problems(clock.date)

    GroupHeader("First name")
    GlassField("First name", name, { name = it }, maxLength = SocialLimits.NAME_MAX)

    GroupHeader("Date of birth")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        GlassField("DD", day, { day = it.filter(Char::isDigit) }, Modifier.weight(1f), keyboard = KeyboardType.Number, maxLength = 2)
        GlassField("MM", month, { month = it.filter(Char::isDigit) }, Modifier.weight(1f), keyboard = KeyboardType.Number, maxLength = 2)
        GlassField("YYYY", year, { year = it.filter(Char::isDigit) }, Modifier.weight(1.5f), keyboard = KeyboardType.Number, maxLength = 4)
    }
    GroupFooter("Only your age is shown. You must be ${SocialLimits.MIN_AGE} or over.")

    GroupHeader("City")
    ChipFlow { Cities.all.forEach { c -> ChoiceChip(c.name, city == c.id) { city = c.id } } }

    GroupHeader("Here for")
    Segmented(Intent.entries.toList(), intent, { it.label }, { intent = it })
    if (intent.dating) {
        GroupHeader("I am")
        ChipFlow { Gender.entries.forEach { g -> ChoiceChip(g.label, gender == g) { gender = g } } }
        GroupHeader("Interested in")
        ChipFlow {
            Gender.entries.forEach { g ->
                ChoiceChip(g.label, g in interested) { if (g in interested) interested.remove(g) else interested.add(g) }
            }
        }
        GroupFooter("Used only to match people who'd want to meet each other. Shown on your profile only to people you could match with.")
    } else {
        GroupFooter("Friends mode never shows you to people looking to date, and doesn't ask for your gender.")
    }

    GroupHeader("Hobbies · ${hobbies.size} of ${SocialLimits.HOBBIES_MIN}–${SocialLimits.HOBBIES_MAX}")
    Stat.entries.forEach { s ->
        Text(s.label, style = MaterialTheme.typography.labelMedium, color = statColor(s), modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 6.dp))
        ChipFlow {
            Hobbies.of(s).forEach { h ->
                val on = h.id in hobbies
                ChoiceChip(h.name, on, color = statColor(s)) {
                    if (on) hobbies.remove(h.id) else if (hobbies.size < SocialLimits.HOBBIES_MAX) hobbies.add(h.id)
                }
            }
        }
    }

    GroupHeader("Prompts · ${answers.size} of ${SocialLimits.ANSWERS_MAX}")
    answers.forEachIndexed { i, a ->
        GlassCard(Modifier.fillMaxWidth().padding(bottom = 10.dp), padding = 14.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(Prompts[a.prompt]?.text ?: a.prompt, style = MaterialTheme.typography.titleSmall, color = Palette.Label, modifier = Modifier.weight(1f))
                CircleGlyphButton(Glyph.Close, size = 30.dp, tint = Palette.Label2) { answers.removeAt(i) }
            }
            Gap(8.dp)
            GlassField("Your answer", a.text, { answers[i] = a.copy(text = it) }, maxLength = SocialLimits.ANSWER_MAX, lines = 2)
        }
    }
    if (answers.size < SocialLimits.ANSWERS_MAX) {
        Text("Add a prompt", style = MaterialTheme.typography.bodySmall, color = Palette.Label3, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
        ChipFlow {
            Prompts.all.filter { p -> answers.none { it.prompt == p.id } }.forEach { p ->
                ChoiceChip(p.text, false, glyph = Glyph.Plus) { answers.add(Answer(p.id, "")) }
            }
        }
    }
    GroupFooter("The server only gets what's on this page. Your screen time and app usage never leave this phone.")

    if (tried && problems.isNotEmpty()) {
        Gap(14.dp)
        problems.forEach {
            Row(Modifier.padding(vertical = 2.dp)) {
                GlyphIcon(Glyph.Close, Palette.Orange, size = 14.dp, modifier = Modifier.padding(top = 3.dp))
                RowGap(6.dp)
                Text(it, style = MaterialTheme.typography.bodyMedium, color = Palette.Orange)
            }
        }
    }
    Gap(20.dp)
    PrimaryButton(saveLabel, Modifier.fillMaxWidth(), enabled = !busy) {
        tried = true
        if (problems.isEmpty()) onSave(input)
    }
}
