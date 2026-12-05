package com.choicky.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.choicky.app.net.SocialActions
import com.choicky.app.net.SocialPhase
import com.choicky.app.net.SocialState
import com.choicky.app.ui.components.ActionButton
import com.choicky.app.ui.components.ButtonKind
import com.choicky.app.ui.components.CircleGlyphButton
import com.choicky.app.ui.components.Gap
import com.choicky.app.ui.components.GlassCard
import com.choicky.app.ui.components.GlassField
import com.choicky.app.ui.components.GlassSwitch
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
import com.choicky.app.ui.components.Segmented
import com.choicky.app.ui.components.ValueChevron
import com.choicky.app.ui.components.pressable
import com.choicky.app.ui.theme.Palette
import com.choicky.app.ui.theme.statColor
import com.choicky.core.Clock
import com.choicky.core.GameState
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

/** Your profile as others see it, your account, and the way to Settings. */
@Composable
fun YouScreen(
    state: GameState,
    social: SocialState,
    actions: SocialActions,
    onBack: () -> Unit,
    onEditProfile: () -> Unit,
    onSignIn: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    ScreenColumn(bottomSpace = 40.dp) {
        PageTop(onBack)
        Text("You", style = MaterialTheme.typography.displaySmall, color = Palette.Label, modifier = Modifier.padding(top = 10.dp, bottom = 14.dp))

        val profile = social.me?.profile
        if (social.ready && profile != null) {
            Text("How others see you", style = MaterialTheme.typography.bodySmall, color = Palette.Label3, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
            ProfileCard(profile) {
                ActionButton("Edit profile", Modifier.fillMaxWidth(), kind = ButtonKind.Tinted, onClick = onEditProfile)
            }
        } else {
            GlassCard(Modifier.fillMaxWidth(), padding = 20.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconTile(Palette.Purple, size = 44.dp, glyph = Glyph.People)
                    RowGap(14.dp)
                    Column(Modifier.weight(1f)) {
                        Text("Choicky Social", style = MaterialTheme.typography.titleMedium, color = Palette.Label)
                        Text("Plans and people around your hobbies.", style = MaterialTheme.typography.bodySmall, color = Palette.Label2)
                    }
                }
                Gap(14.dp)
                when (social.phase) {
                    SocialPhase.Unavailable -> ActionButton("Add a server in Settings", Modifier.fillMaxWidth(), kind = ButtonKind.Glass, onClick = onOpenSettings)
                    SocialPhase.Loading -> Text("Connecting…", style = MaterialTheme.typography.bodyMedium, color = Palette.Label2)
                    SocialPhase.NeedsProfile -> PrimaryButton("Finish your profile", Modifier.fillMaxWidth(), onClick = onSignIn)
                    else -> PrimaryButton("Get started", Modifier.fillMaxWidth(), onClick = onSignIn)
                }
            }
        }

        GroupHeader("Choicky")
        GroupedList {
            ListRow(
                "${state.heroName} · Level ${state.level}",
                subtitle = "${state.rank.letter}-Rank · ${state.completedPaths.size} Skill Paths finished",
                leading = { RankBadge(state.rank, 34.dp) },
                divider = true,
            )
            ListRow("Settings", leading = { IconTile(Palette.Graphite, glyph = Glyph.Gear) }, divider = false, onClick = onOpenSettings) { ValueChevron() }
        }

        if (social.phase != SocialPhase.Unavailable && social.phase != SocialPhase.SignedOut && social.me != null) {
            GroupHeader("Account")
            GroupedList {
                ListRow("Phone", leading = { IconTile(Palette.Green, glyph = Glyph.Phone) }) {
                    Text(social.me.phone, style = MaterialTheme.typography.bodyLarge, color = Palette.Label2)
                }
                ListRow("Sign out", titleColor = Palette.Accent, divider = false, onClick = actions::signOut)
            }
            Gap(16.dp)
            HoldButton("Hold to delete your social account", Modifier.fillMaxWidth()) { actions.deleteAccount() }
            GroupFooter("Deletes your profile, likes, matches, messages and plans from the server. Your game progress on this phone stays.")
        }
    }
}

/**
 * Joining: phone number, then the code, then the profile. One page that
 * follows the account's phase and closes itself when the profile is saved.
 */
@Composable
fun SignInScreen(state: GameState, social: SocialState, actions: SocialActions, clock: Clock, onDone: () -> Unit, onOpenSettings: () -> Unit) {
    LaunchedEffect(social.phase) { if (social.phase == SocialPhase.Ready) onDone() }
    ScreenColumn(bottomSpace = 40.dp) {
        PageTop(onDone)
        when (val phase = social.phase) {
            SocialPhase.Unavailable -> {
                Title("Choicky Social", "This copy of the app doesn't have a social server set.")
                ActionButton("Open Settings", Modifier.fillMaxWidth(), kind = ButtonKind.Glass, onClick = onOpenSettings)
            }
            SocialPhase.Loading, SocialPhase.Ready -> Title("Choicky Social", "Connecting…")
            SocialPhase.SignedOut -> PhoneStep(social, actions)
            is SocialPhase.CodeSent -> CodeStep(phase, social, actions)
            SocialPhase.NeedsProfile -> {
                Title("Your profile", "Hobbies and a few answers. No photos and no bio: people respond to something specific.")
                ProfileEditor(state, null, clock, "Join", social.busy) { actions.saveProfile(it) }
            }
        }
    }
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
    Title("Join Choicky Social", "Sign in with your phone number. We text you a code; there's no password.")
    GlassField("+91 98765 43210", phone, { phone = it }, glyph = Glyph.Phone, keyboard = KeyboardType.Phone, maxLength = 20)
    Gap(16.dp)
    PrimaryButton("Send code", Modifier.fillMaxWidth(), enabled = phone.count { it.isDigit() } >= 8 && !social.busy) { actions.startSignIn(toE164(phone)) }
    Gap(14.dp)
    GroupFooter("For people 18 and over. Your number is used to sign you in and is never shown to anyone. By continuing you agree to treat people the way you'd want at a plan: no harassment, no spam, no fake profiles.")
    Gap(18.dp)
    PrinciplesCard()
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

/** Edit an existing profile. */
@Composable
fun EditProfileScreen(state: GameState, social: SocialState, actions: SocialActions, clock: Clock, onBack: () -> Unit) {
    ScreenColumn(bottomSpace = 40.dp) {
        PageTop(onBack)
        Title("Edit profile", "Changes show in other people's picks from tomorrow.")
        ProfileEditor(state, social.me?.input, clock, "Save", social.busy) {
            actions.saveProfile(it)
            onBack()
        }
    }
}

/**
 * The profile form: name, date of birth, city, what you're here for, hobbies
 * by stat, and up to three prompts. Validation is the same code the server runs.
 */
@Composable
fun ProfileEditor(state: GameState, initial: ProfileInput?, clock: Clock, saveLabel: String, busy: Boolean, onSave: (ProfileInput) -> Unit) {
    val born = initial?.birthDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    var name by remember { mutableStateOf(initial?.name ?: state.heroName.takeIf { it != "Wanderer" }.orEmpty()) }
    var day by remember { mutableStateOf(born?.dayOfMonth?.toString().orEmpty()) }
    var month by remember { mutableStateOf(born?.monthValue?.toString().orEmpty()) }
    var year by remember { mutableStateOf(born?.year?.toString().orEmpty()) }
    var city by remember { mutableStateOf(initial?.city.orEmpty()) }
    var intent by remember { mutableStateOf(initial?.intent ?: Intent.FRIENDS) }
    var gender by remember { mutableStateOf(initial?.gender) }
    val interested = remember { mutableStateListOf<Gender>().apply { addAll(initial?.interestedIn.orEmpty()) } }
    val hobbies = remember { mutableStateListOf<String>().apply { addAll(initial?.hobbies.orEmpty()) } }
    val answers = remember { mutableStateListOf<Answer>().apply { addAll(initial?.answers.orEmpty()) } }
    var showGame by remember { mutableStateOf(initial == null || initial.rank != null) }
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
        rank = if (showGame) state.rank.letter else null,
        paths = if (showGame) state.completedPaths else emptyList(),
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
        Text(s.name.lowercase().replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.labelMedium, color = statColor(s), modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 6.dp))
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

    GroupHeader("From Choicky")
    GroupedList {
        ListRow(
            "Show my rank and Skill Paths",
            subtitle = "${state.rank.letter}-Rank · ${state.completedPaths.size} finished. Labelled as from Choicky, not verified.",
            divider = false,
        ) { GlassSwitch(showGame, { showGame = it }) }
    }
    GroupFooter("Your screen time and app usage never leave this phone. The server only gets what's on this page.")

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
