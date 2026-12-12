package com.choicky.app.ui.screens

import androidx.compose.runtime.LaunchedEffect
import com.choicky.core.social.discoverMissing
import com.choicky.app.ui.components.lit
import com.choicky.app.ui.components.arrive
import com.choicky.app.ui.components.Arrival
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.AnimatedContent
import com.choicky.app.ui.components.pressable
import com.choicky.app.ui.components.groupFill
import com.choicky.app.ui.components.rim
import com.choicky.app.ui.components.Shapes
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.choicky.app.net.SocialActions
import com.choicky.app.net.SocialJson
import com.choicky.app.net.SocialState
import com.choicky.app.ui.BackSlot
import com.choicky.app.ui.Device
import com.choicky.app.ui.components.BarButton
import com.choicky.app.ui.components.Button
import com.choicky.app.ui.components.Cell
import com.choicky.app.ui.components.Check
import com.choicky.app.ui.components.Chip
import com.choicky.app.ui.components.ChipFlow
import com.choicky.app.ui.components.Field
import com.choicky.app.ui.components.Footer
import com.choicky.app.ui.components.Gap
import com.choicky.app.ui.components.Glyph
import com.choicky.app.ui.components.GlyphIcon
import com.choicky.app.ui.components.Group
import com.choicky.app.ui.components.Header
import com.choicky.app.ui.components.LocalInsets
import com.choicky.app.ui.components.NavBar
import com.choicky.app.ui.components.Progress
import com.choicky.app.ui.theme.Palette
import com.choicky.app.ui.theme.Ty
import com.choicky.core.Clock
import com.choicky.core.social.Answer
import com.choicky.core.social.Cities
import com.choicky.core.social.Gender
import com.choicky.core.social.LocationInput
import com.choicky.core.social.LookingFor
import com.choicky.core.social.ProfileInput
import com.choicky.core.social.Religion
import com.choicky.core.social.SocialLimits
import com.choicky.core.social.ageOn
import com.choicky.core.social.problems
import java.time.LocalDate
import kotlinx.serialization.Serializable

/** Everything sign-up collects before it is sent, kept across rotation. Photos go up as they're picked. */
@Serializable
data class Draft(
    val name: String = "",
    val day: String = "",
    val month: String = "",
    val year: String = "",
    val gender: Gender? = null,
    val showMe: List<Gender> = emptyList(),
    val lookingFor: LookingFor? = null,
    val religion: Religion? = null,
    val religionAnswered: Boolean = false,
    val city: String? = null,
    val location: LocationInput? = null,
    val hobbies: List<String> = emptyList(),
    val answers: List<Answer> = emptyList(),
) {
    val birthDate: LocalDate?
        get() = runCatching { LocalDate.of(year.toInt(), month.toInt(), day.toInt()) }.getOrNull()

    fun input(): ProfileInput = ProfileInput(
        name = name.trim(),
        birthDate = birthDate?.toString().orEmpty(),
        gender = gender ?: Gender.WOMAN,
        lookingFor = lookingFor,
        religion = religion,
        city = city.orEmpty(),
        hobbies = hobbies,
        answers = answers,
    )

    companion object {
        /** Picks up from a saved profile, for setting up Discover. */
        fun from(input: ProfileInput, showMe: List<Gender>): Draft {
            val born = runCatching { LocalDate.parse(input.birthDate) }.getOrNull()
            return Draft(
                name = input.name,
                day = born?.dayOfMonth?.toString()?.padStart(2, '0').orEmpty(),
                month = born?.monthValue?.toString()?.padStart(2, '0').orEmpty(),
                year = born?.year?.toString().orEmpty(),
                gender = input.gender,
                showMe = showMe,
                lookingFor = input.lookingFor,
                religion = input.religion,
                religionAnswered = input.religion != null || input.lookingFor != null,
                city = input.city,
                hobbies = input.hobbies,
                answers = input.answers,
            )
        }
    }
}

private val DraftSaver = Saver<Draft, String>(
    save = { SocialJson.encodeToString(Draft.serializer(), it) },
    restore = { runCatching { SocialJson.decodeFromString(Draft.serializer(), it) }.getOrNull() },
)

enum class Step { NAME, BIRTHDAY, GENDER, SHOW_ME, LOOKING_FOR, RELIGION, CITY, PHOTOS, HOBBIES, PROMPTS }

/** Sign-up asks only what Plans needs, so people are in within a minute. */
val SignupSteps = listOf(Step.NAME, Step.BIRTHDAY, Step.GENDER, Step.CITY, Step.HOBBIES)

/** Discover asks the rest when someone opens it: the quick questions first, then photos and prompts. */
val DiscoverSteps = listOf(Step.SHOW_ME, Step.LOOKING_FOR, Step.RELIGION, Step.PHOTOS, Step.PROMPTS)

/**
 * Builds the profile one question per screen, then sends it all at once: sign-up's [steps], or
 * [DiscoverSteps] when setting up Discover ([onClose] then leaves from the first step).
 */
@Composable
fun OnboardingScreen(
    social: SocialState,
    actions: SocialActions,
    device: Device,
    clock: Clock,
    back: BackSlot,
    startStep: Int = 0,
    startDraft: Draft = Draft(),
    steps: List<Step> = SignupSteps,
    onClose: (() -> Unit)? = null,
) {
    val insets = LocalInsets.current
    var draft by rememberSaveable(stateSaver = DraftSaver) { mutableStateOf(startDraft) }
    var stepIndex by rememberSaveable { mutableStateOf(startStep) }
    var forward by remember { mutableStateOf(true) }
    var editingPrompt by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    val step = steps[stepIndex.coerceIn(0, steps.lastIndex)]
    val last = step == steps.last()
    val discover = steps == DiscoverSteps
    val today = clock.date

    fun go(delta: Int) {
        problem = null
        forward = delta > 0
        stepIndex = (stepIndex + delta).coerceIn(0, steps.lastIndex)
    }

    val photos = social.photos
    val ready = when (step) {
        Step.NAME -> draft.name.isNotBlank()
        Step.BIRTHDAY -> draft.birthDate?.let { ageOn(it, today) >= SocialLimits.MIN_AGE && ageOn(it, today) <= SocialLimits.MAX_AGE } == true
        Step.GENDER -> draft.gender != null
        Step.SHOW_ME -> draft.showMe.isNotEmpty()
        Step.LOOKING_FOR -> draft.lookingFor != null
        Step.RELIGION -> draft.religionAnswered
        Step.CITY -> draft.city != null
        Step.PHOTOS -> photos.size >= SocialLimits.PHOTOS_MIN && social.uploading == 0
        Step.HOBBIES -> draft.hobbies.size in SocialLimits.HOBBIES_MIN..SocialLimits.HOBBIES_MAX
        Step.PROMPTS -> draft.answers.size == SocialLimits.PROMPTS
    }

    fun next() {
        if (!last) return go(1)
        val input = draft.input()
        problem = input.problems(today).firstOrNull() ?: if (discover) input.discoverMissing(photos.size).firstOrNull() else null
        if (problem == null) actions.finishProfile(input, if (discover) draft.showMe else null, draft.location)
    }

    back(stepIndex > 0 && !editingPrompt) { go(-1) }

    Column(Modifier.fillMaxSize().padding(top = insets.top, bottom = insets.ime)) {
        if (!editingPrompt) {
            NavBar(
                onBack = if (stepIndex > 0) ({ go(-1) }) else onClose,
                center = { Progress((stepIndex + 1f) / steps.size, Modifier.widthIn(max = 160.dp).fillMaxWidth()) },
                trailing = { if (stepIndex == 0 && !discover) BarButton("Sign out", onClick = actions::signOut) },
            )
        }
        AnimatedContent(
            step,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            transitionSpec = {
                val dir = if (forward) 1 else -1
                (slideInHorizontally(tween(280)) { it / 5 * dir } + fadeIn(tween(200))) togetherWith
                    (slideOutHorizontally(tween(240)) { -it / 5 * dir } + fadeOut(tween(160)))
            },
            label = "step",
        ) { s ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                Column(
                    Modifier.widthIn(max = 560.dp).fillMaxWidth().then(if (s == Step.PROMPTS && editingPrompt) Modifier else Modifier.verticalScroll(rememberScrollState()))
                        .padding(horizontal = 20.dp),
                ) {
                    Arrival { StepContent(s, draft, { draft = it }, social, actions, device, today, onEditingPrompt = { editingPrompt = it }) }
                    Gap(24.dp)
                }
            }
        }
        if (!editingPrompt) {
            Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().align(Alignment.CenterHorizontally).padding(horizontal = 20.dp, vertical = 12.dp)) {
                problem?.let { Text(it, style = Ty.footnote, color = Palette.Red, modifier = Modifier.padding(bottom = 10.dp)) }
                Button(
                    if (last) "Finish" else "Continue",
                    Modifier.fillMaxWidth(),
                    enabled = ready,
                    loading = social.busy && last,
                    onClick = ::next,
                )
            }
        }
    }
}

/**
 * Setting up Discover from the Discover tab: what you'd like to see, what you're looking for,
 * religion, then photos and prompts. Starts from the saved profile, and closes once it's saved.
 */
@Composable
fun DiscoverSetupScreen(social: SocialState, actions: SocialActions, device: Device, clock: Clock, back: BackSlot, onClose: () -> Unit) {
    val me = social.me ?: return
    val input = me.input ?: return
    val ready = social.discoverReady
    LaunchedEffect(ready) { if (ready) onClose() }
    // Nothing ticked until Discover is set up: the filters saved with a short profile include
    // everyone by default, and starting from those would make tapping "Women" untick women.
    val start = remember { Draft.from(input, if (input.lookingFor == null) emptyList() else me.filters.genders) }
    OnboardingScreen(social, actions, device, clock, back, startDraft = start, steps = DiscoverSteps, onClose = onClose)
}

@Composable
private fun Question(title: String, subtitle: String? = null) {
    Gap(18.dp)
    Text(title, style = Ty.largeTitle.copy(fontSize = 38.sp, lineHeight = 41.sp), color = Palette.Label)
    if (subtitle != null) {
        Gap(10.dp)
        Text(subtitle, style = Ty.subhead, color = Palette.Label2)
    }
    Gap(26.dp)
}

@Composable
private fun <T> Choices(options: List<T>, isOn: (T) -> Boolean, label: (T) -> String, subtitle: (T) -> String? = { null }, onTap: (T) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        options.forEachIndexed { i, o -> Option(label(o), subtitle(o), isOn(o), Modifier.arrive(i)) { onTap(o) } }
    }
}

@Composable
private fun ColumnScope.StepContent(
    step: Step,
    d: Draft,
    set: (Draft) -> Unit,
    social: SocialState,
    actions: SocialActions,
    device: Device,
    today: LocalDate,
    onEditingPrompt: (Boolean) -> Unit,
) {
    when (step) {
        Step.NAME -> {
            Question("What's your first name?", "This is how you'll appear to people.")
            Field(
                d.name,
                { set(d.copy(name = it)) },
                "First name",
                keyboard = KeyboardOptions(imeAction = ImeAction.Done),
                maxLength = SocialLimits.NAME_MAX,
                style = Ty.title3,
            )
        }
        Step.BIRTHDAY -> {
            Question("When's your birthday?", "Only your age is shown.")
            val digits = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Field(d.day, { set(d.copy(day = it.filter(Char::isDigit))) }, "DD", Modifier.weight(1f), keyboard = digits, maxLength = 2, style = Ty.title3)
                Field(d.month, { set(d.copy(month = it.filter(Char::isDigit))) }, "MM", Modifier.weight(1f), keyboard = digits, maxLength = 2, style = Ty.title3)
                Field(d.year, { set(d.copy(year = it.filter(Char::isDigit))) }, "YYYY", Modifier.weight(1.6f), keyboard = digits.copy(imeAction = ImeAction.Done), maxLength = 4, style = Ty.title3)
            }
            val born = d.birthDate
            if (born != null && d.year.length == 4) {
                val age = ageOn(born, today)
                Gap(14.dp)
                Text(
                    when {
                        age < SocialLimits.MIN_AGE -> "Choicky is for people ${SocialLimits.MIN_AGE} and over."
                        age > SocialLimits.MAX_AGE -> "Check the year."
                        else -> "You're $age."
                    },
                    style = Ty.subhead,
                    color = if (age < SocialLimits.MIN_AGE || age > SocialLimits.MAX_AGE) Palette.Red else Palette.Label2,
                )
            }
        }
        Step.GENDER -> {
            Question("Which best describes you?")
            Choices(Gender.entries, { d.gender == it }, { it.label }) { set(d.copy(gender = it)) }
        }
        Step.SHOW_ME -> {
            Question("Who would you like to meet?", "Choose all that apply. You can change this in filters.")
            Choices(Gender.entries, { it in d.showMe }, { it.plural }) { g ->
                set(d.copy(showMe = if (g in d.showMe) d.showMe - g else d.showMe + g))
            }
        }
        Step.LOOKING_FOR -> {
            Question("What are you looking for?", "Shown on your profile. People looking for friends only meet others open to friends.")
            Choices(LookingFor.entries, { d.lookingFor == it }, { it.label }) { set(d.copy(lookingFor = it)) }
        }
        Step.RELIGION -> {
            Question("Religion", "Optional. If you pick one it's shown on your profile, and people can filter by it.")
            ChipFlow {
                Religion.entries.forEach { r ->
                    Chip(r.label, d.religionAnswered && d.religion == r) { set(d.copy(religion = r, religionAnswered = true)) }
                }
                Chip("Prefer not to say", d.religionAnswered && d.religion == null) { set(d.copy(religion = null, religionAnswered = true)) }
            }
        }
        Step.CITY -> {
            Question("Where do you live?", "You'll see people and plans in this city.")
            Option(
                "Use my location for distance",
                if (d.location != null) "On. Rounded to about 1 km." else "Optional. Shows how far people are.",
                on = d.location != null,
                leading = {
                    Box(Modifier.size(38.dp).clip(CircleShape).background(Palette.Accent.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                        GlyphIcon(Glyph.Location, Palette.Accent, size = 19.dp)
                    }
                },
            ) { device.locate { set(d.copy(location = it)) } }
            Header("Your city")
            Cities.all.chunked(2).forEachIndexed { i, pair ->
                Row(Modifier.fillMaxWidth().padding(bottom = 10.dp).arrive(i + 1), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pair.forEach { c -> CityTile(c.name, d.city == c.id, Modifier.weight(1f)) { set(d.copy(city = c.id)) } }
                    if (pair.size == 1) Box(Modifier.weight(1f))
                }
            }
        }
        Step.PHOTOS -> {
            Question("Add your photos", "Four to six. Clear, recent, and just you. The first one leads your profile.")
            val photos = social.photos
            PhotoGrid(
                photos,
                social.uploading,
                onAdd = { device.pickPhotos(SocialLimits.PHOTOS_MAX - photos.size - social.uploading) },
                onMakeMain = { actions.reorderPhotos(photos.movedToFront(it)) },
                onRemove = actions::deletePhoto,
                canRemove = true,
            )
            CountLine(
                if (photos.size < SocialLimits.PHOTOS_MIN) "${photos.size} of ${SocialLimits.PHOTOS_MIN} added" else "${photos.size} added",
                photos.size >= SocialLimits.PHOTOS_MIN,
            )
            Footer("Photos are re-saved on our server, which removes location and camera details.")
        }
        Step.HOBBIES -> {
            Question("What do you love doing?", "Pick ${SocialLimits.HOBBIES_MIN} to ${SocialLimits.HOBBIES_MAX}. Matching starts here: rarer shared hobbies count for more.")
            CountLine("${d.hobbies.size} picked", d.hobbies.size >= SocialLimits.HOBBIES_MIN)
            HobbyPicker(d.hobbies, { set(d.copy(hobbies = it)) })
        }
        Step.PROMPTS -> {
            PromptsEditor(
                d.answers,
                { set(d.copy(answers = it)) },
                onEditing = onEditingPrompt,
                header = {
                    Question("Three prompts", "Answers give people something to talk about. We also match on hobbies you mention.")
                },
            )
            if (social.busy) {
                Text("Setting up your profile…", style = Ty.footnote, color = Palette.Label2, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

/** A city you tap: its name in serif; sand when it's yours. */
@Composable
private fun CityTile(name: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val ink by animateColorAsState(if (on) Palette.OnAccent else Palette.Label, tween(200), label = "ink")
    Box(
        modifier.height(74.dp).lit(on, Shapes.Group, base = groupFill)
            .then(if (on) Modifier else Modifier.rim(Shapes.Group))
            .pressable(haptic = true, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        contentAlignment = Alignment.BottomStart,
    ) {
        Text(name, style = Ty.title2.copy(fontSize = 24.sp), color = ink, maxLines = 1)
        if (on) GlyphIcon(Glyph.Check, Palette.OnAccent, size = 14.dp, modifier = Modifier.align(Alignment.TopEnd))
    }
}
