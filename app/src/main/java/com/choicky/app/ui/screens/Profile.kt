package com.choicky.app.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.choicky.app.net.SocialActions
import com.choicky.app.net.SocialState
import com.choicky.app.ui.Device
import com.choicky.app.ui.ScreenTime
import com.choicky.app.ui.ScreenTimeActions
import com.choicky.app.ui.components.Alert
import com.choicky.app.ui.components.Avatar
import com.choicky.app.ui.components.BarButton
import com.choicky.app.ui.components.Button
import com.choicky.app.ui.components.ButtonStyle
import com.choicky.app.ui.components.Cell
import com.choicky.app.ui.components.Check
import com.choicky.app.ui.components.Chip
import com.choicky.app.ui.components.ChipFlow
import com.choicky.app.ui.components.Field
import com.choicky.app.ui.components.Footer
import com.choicky.app.ui.components.Gap
import com.choicky.app.ui.components.Group
import com.choicky.app.ui.components.Header
import com.choicky.app.ui.components.LargeTitle
import com.choicky.app.ui.components.LocalInsets
import com.choicky.app.ui.components.LocalSite
import com.choicky.app.ui.components.NavBar
import com.choicky.app.ui.components.Page
import com.choicky.app.ui.components.Shapes
import com.choicky.app.ui.components.Switch
import com.choicky.app.ui.theme.Palette
import com.choicky.app.ui.theme.Ty
import com.choicky.core.Clock
import com.choicky.core.Nudge
import com.choicky.core.social.Cities
import com.choicky.core.social.Gender
import com.choicky.core.social.LookingFor
import com.choicky.core.social.ProfileInput
import com.choicky.core.social.Religion
import com.choicky.core.social.SocialLimits
import com.choicky.core.social.Worlds
import com.choicky.core.social.problems

/** Your profile, your photos, who you see, the nudge, and your account. */
@Composable
fun ProfileScreen(
    social: SocialState,
    actions: SocialActions,
    device: Device,
    screenTime: ScreenTime,
    onEdit: () -> Unit,
    onPreview: () -> Unit,
    onFilters: () -> Unit,
    onScreenTime: () -> Unit,
    onPlans: () -> Unit = {},
    onVerify: () -> Unit = {},
) {
    LaunchedEffect(Unit) { actions.refreshPassport() }
    val me = social.me
    val p = me?.profile
    var deleting by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            LargeTitle("Profile")
            Page {
                Column(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Avatar(social.photos.firstOrNull(), p?.name.orEmpty(), 104.dp)
                    Gap(12.dp)
                    if (p != null) {
                        Text("${p.name}, ${p.age}", style = Ty.title2, color = Palette.Label)
                        Text(listOfNotNull(cityName(p.city), p.lookingFor?.short).joinToString(" · "), style = Ty.subhead, color = Palette.Label2)
                    }
                    Gap(16.dp)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button("Edit profile", Modifier.weight(1f), style = ButtonStyle.Gray, onClick = onEdit)
                        Button("Preview", Modifier.weight(1f), style = ButtonStyle.Gray, onClick = onPreview)
                    }
                }

                Header("Your passport")
                PassportCard(social.passport, onPlans)
                Footer("Only you see this.")

                Header("Photos")
                PhotoGrid(
                    social.photos,
                    social.uploading,
                    onAdd = { device.pickPhotos(SocialLimits.PHOTOS_MAX - social.photos.size - social.uploading) },
                    onMakeMain = { actions.reorderPhotos(social.photos.movedToFront(it)) },
                    onRemove = actions::deletePhoto,
                    // The four only have to stay once you're in Discover, as on the server.
                    canRemove = me?.input?.lookingFor == null || social.photos.size > SocialLimits.PHOTOS_MIN,
                )

                Header("Discovery")
                Group {
                    val f = social.filters
                    Cell(
                        "Filters",
                        value = "${f.genders.joinToString { it.plural.substringBefore(' ') }}, ${f.ageMin}–${if (f.ageMax >= 80) "80+" else f.ageMax}",
                        chevron = true,
                        onClick = onFilters,
                    )
                    Cell(
                        "Location",
                        value = if (me?.located == true) "Shared" else "City centre",
                        divider = false,
                        onClick = { device.locate { loc -> if (loc != null) actions.setLocation(loc) } },
                    )
                }
                Footer("Location is rounded to about 1 km and only used to show how far away people are.")

                Header("Wellbeing")
                Group {
                    Cell(
                        "Screen-time nudge",
                        value = if (screenTime.active) "On" else "Off",
                        chevron = true,
                        divider = false,
                        onClick = onScreenTime,
                    )
                }
                Footer("A notification when Instagram, YouTube and the like pass a daily limit. Usage stays on this phone.")

                val site = LocalSite.current
                if (site.isNotEmpty()) {
                    val uri = LocalUriHandler.current
                    val pages = listOf(
                        "Safety tips" to "safety", "Community guidelines" to "guidelines", "Child safety" to "child-safety", "Terms of use" to "terms",
                        "Privacy policy" to "privacy", "Contact and grievances" to "grievances", "Open-source licences" to "licenses",
                    )
                    Header("Legal and safety")
                    Group {
                        pages.forEachIndexed { i, (title, page) ->
                            Cell(title, chevron = true, divider = i < pages.lastIndex, onClick = { uri.openUri("$site/$page.html") })
                        }
                    }
                }

                Header("Account")
                Group {
                    if (me?.emailVerified == false) Cell("Email", subtitle = "${me.email}. Not confirmed yet", value = "Confirm", chevron = true, onClick = onVerify)
                    else Cell("Email", subtitle = me?.email)
                    Cell("Sign out", titleColor = Palette.Accent, onClick = actions::signOut)
                    Cell("Delete account", titleColor = Palette.Red, divider = false, onClick = { deleting = true })
                }

                Header("App")
                Group { UpdateRow(device) }
            }
        }
        Alert(
            deleting,
            "Delete your account?",
            "Your profile, photos, matches, messages and plans are deleted for good. Only your email and sign-up dates are kept for 180 days, as Indian law requires.",
            "Delete",
            destructive = true,
            onConfirm = actions::deleteAccount,
            onDismiss = { deleting = false },
        )
    }
}

/** Edit what people see. Birthday can't change; everything else can. */
@Composable
fun EditProfileScreen(social: SocialState, actions: SocialActions, clock: Clock, onBack: () -> Unit) {
    val insets = LocalInsets.current
    val start = social.me?.input ?: return
    var input by remember(start) { mutableStateOf(start) }
    var editingPrompt by remember { mutableStateOf(false) }
    val problem = input.problems(clock.date).firstOrNull()

    fun set(f: (ProfileInput) -> ProfileInput) {
        input = f(input)
    }

    Column(Modifier.fillMaxSize().padding(top = insets.top, bottom = insets.ime)) {
        if (editingPrompt) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                PromptsEditor(input.answers, { a -> set { it.copy(answers = a) } }, onEditing = { editingPrompt = it })
            }
            return@Column
        }
        NavBar("Edit profile", onBack = onBack, trailing = {
            BarButton("Save", bold = true, enabled = problem == null && input != start) {
                actions.saveProfile(input)
                onBack()
            }
        })
        Page {
            Header("Name")
            Field(input.name, { v -> set { it.copy(name = v) } }, "First name", maxLength = SocialLimits.NAME_MAX)
            Header("Prompts")
            PromptsEditor(input.answers, { a -> set { it.copy(answers = a) } }, onEditing = { editingPrompt = it })
            Header("Hobbies · ${input.hobbies.size} of ${SocialLimits.HOBBIES_MIN}–${SocialLimits.HOBBIES_MAX}")
            HobbyPicker(input.hobbies, { h -> set { it.copy(hobbies = h) } })
            Header("Looking for")
            ChipFlow { LookingFor.entries.forEach { l -> Chip(l.label, input.lookingFor == l) { set { it.copy(lookingFor = l) } } } }
            Header("Gender")
            ChipFlow { Gender.entries.forEach { g -> Chip(g.label, input.gender == g) { set { it.copy(gender = g) } } } }
            Header("Religion")
            ChipFlow {
                Religion.entries.forEach { r -> Chip(r.label, input.religion == r) { set { it.copy(religion = r) } } }
                Chip("Prefer not to say", input.religion == null) { set { it.copy(religion = null) } }
            }
            Header("City")
            val open = social.me?.openCities.orEmpty()
            ChipFlow { Cities.all.filter { it.id in open || it.id == start.city }.forEach { c -> Chip(c.name, input.city == c.id) { set { it.copy(city = c.id, haunts = if (c.id == start.city) start.haunts else emptyList()) } } } }
            Worlds[input.city]?.let { world ->
                Header("Usually around")
                HauntsPicker(world, input.haunts.orEmpty()) { h -> set { it.copy(haunts = h) } }
                Footer("Only used to say how far things are. Nobody sees it.")
            }
            Header("Birthday")
            Group { Cell(input.birthDate, divider = false) }
            Footer("Your birthday can't be changed.")
            if (problem != null) {
                Gap(12.dp)
                Text(problem, style = Ty.footnote, color = Palette.Red, modifier = Modifier.padding(start = 4.dp))
            }
        }
    }
}

/** The screen-time nudge's settings: on or off, permissions, the limit, and which apps count. */
@Composable
fun ScreenTimeScreen(st: ScreenTime, actions: ScreenTimeActions, onBack: () -> Unit) {
    val insets = LocalInsets.current
    Column(Modifier.fillMaxSize().padding(top = insets.top)) {
        NavBar("Screen-time nudge", onBack = onBack, backLabel = "Profile")
        Page {
            Text(
                "When social apps on this phone pass your daily limit, Choicky sends one notification, then at most every " +
                    "${Nudge.REPEAT_EVERY} minutes, ${Nudge.MAX_PER_DAY} times a day. Nothing is blocked.",
                style = Ty.subhead,
                color = Palette.Label2,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
            )
            Gap(8.dp)
            Group { Cell("Nudge me", divider = false) { Switch(st.enabled, actions::setEnabled, label = "Nudge me") } }
            if (!st.enabled) return@Page

            Header("Permissions")
            Group {
                Cell("Usage access", subtitle = "How long each app was open", value = if (st.usageAccess) "On" else "Allow", chevron = !st.usageAccess, onClick = actions::openUsageAccess)
                Cell("Notifications", value = if (st.notifications) "On" else "Allow", chevron = !st.notifications, divider = false, onClick = actions::requestNotifications)
            }
            Footer("Usage data stays on this phone. It is never sent to the server.")

            Header("Daily limit")
            ChipFlow { Nudge.LIMITS.forEach { m -> Chip(Nudge.duration(m), st.limitMinutes == m) { actions.setLimit(m) } } }

            if (!st.usageAccess) return@Page
            Header("Today")
            Group {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(Nudge.duration(st.countedMinutes), style = Ty.title1, color = if (st.countedMinutes >= st.limitMinutes) Palette.Orange else Palette.Label)
                        Text("  of ${Nudge.duration(st.limitMinutes)}", style = Ty.subhead, color = Palette.Label2, modifier = Modifier.padding(bottom = 5.dp))
                    }
                    Gap(10.dp)
                    val f = (st.countedMinutes / st.limitMinutes.toFloat()).coerceIn(0f, 1f)
                    Box(Modifier.fillMaxWidth().height(6.dp).clip(Shapes.Capsule).background(Palette.Surface3)) {
                        Box(Modifier.fillMaxWidth(f).height(6.dp).clip(Shapes.Capsule).background(if (f >= 1f) Palette.Orange else Palette.Label))
                    }
                }
            }

            Header("Counted apps")
            if (st.apps.isEmpty()) {
                Footer("None of the social apps Choicky knows are installed.")
            } else {
                Group {
                    st.apps.forEachIndexed { i, a ->
                        Cell(
                            a.name,
                            subtitle = if (a.minutesToday > 0) "${Nudge.duration(a.minutesToday)} today" else "Not opened today",
                            leading = { AppIcon(a.name, a.icon) },
                            divider = i < st.apps.lastIndex,
                            onClick = { actions.setCounted(a.pkg, !a.counted) },
                        ) { Check(a.counted) }
                    }
                }
                Footer("Untick an app to stop counting it, say if you use YouTube for lectures. Checks run about every 15 minutes.")
            }
        }
    }
}

@Composable
fun AppIcon(name: String, icon: ImageBitmap?, size: Dp = 32.dp) {
    val shape = RoundedCornerShape(size * 0.3f)
    if (icon != null) {
        Image(icon, contentDescription = null, modifier = Modifier.size(size).clip(shape))
    } else {
        Box(Modifier.size(size).clip(shape).background(Palette.Surface2), contentAlignment = Alignment.Center) {
            Text(name.take(1).uppercase(), style = Ty.subhead.copy(fontWeight = FontWeight.Bold), color = Palette.Label2)
        }
    }
}
