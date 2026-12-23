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
import com.choicky.app.ui.components.CountCell
import com.choicky.app.ui.components.Field
import com.choicky.app.ui.components.Footer
import com.choicky.app.ui.components.Gap
import com.choicky.app.ui.components.Group
import com.choicky.app.ui.components.HGap
import com.choicky.app.ui.components.Header
import com.choicky.app.ui.components.LargeTitle
import com.choicky.app.ui.components.LocalInsets
import com.choicky.app.ui.components.LocalSite
import com.choicky.app.ui.components.NavBar
import com.choicky.app.ui.components.Page
import com.choicky.app.ui.components.Pick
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
                Row(Modifier.fillMaxWidth().padding(start = 4.dp, top = 4.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Avatar(social.photos.firstOrNull(), p?.name.orEmpty(), 76.dp)
                    HGap(16.dp)
                    if (p != null) Column(Modifier.weight(1f)) {
                        Text("${p.name}, ${p.age}", style = Ty.title2, color = Palette.Label)
                        Text(listOfNotNull(cityName(p.city), p.lookingFor?.short).joinToString(" · "), style = Ty.callout, color = Palette.Label2)
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button("Edit profile", Modifier.weight(1f), style = ButtonStyle.Gray, onClick = onEdit)
                    Button("Preview", Modifier.weight(1f), style = ButtonStyle.Gray, onClick = onPreview)
                }
                Gap(16.dp)
                PhotoGrid(
                    social.photos,
                    social.uploading,
                    onAdd = { device.pickPhotos(SocialLimits.PHOTOS_MAX - social.photos.size - social.uploading) },
                    onMakeMain = { actions.reorderPhotos(social.photos.movedToFront(it)) },
                    onRemove = actions::deletePhoto,
                    // The four only have to stay once you're in Discover, as on the server.
                    canRemove = me?.input?.lookingFor == null || social.photos.size > SocialLimits.PHOTOS_MIN,
                )
                Header("What you've been to")
                PassportCard(social.passport, onPlans)

                Header("Settings")
                Group {
                    val f = social.filters
                    Cell(
                        "Who you see",
                        value = "${f.genders.joinToString { it.plural.substringBefore(' ') }}, ${f.ageMin}–${if (f.ageMax >= 80) "80+" else f.ageMax}",
                        chevron = true,
                        onClick = onFilters,
                    )
                    Cell(
                        "Distance from",
                        subtitle = "Rounded to about 1 km",
                        value = if (me?.located == true) "My location" else "City centre",
                        onClick = { device.locate { loc -> if (loc != null) actions.setLocation(loc) } },
                    )
                    Cell("Screen-time nudge", value = if (screenTime.active) "On" else "Off", chevron = true, onClick = onScreenTime)
                    if (me?.emailVerified == false) Cell("Email", subtitle = "${me.email}. Not confirmed yet", value = "Confirm", chevron = true, onClick = onVerify)
                    else Cell("Email", subtitle = me?.email)
                    UpdateRow(device)
                }

                val site = LocalSite.current
                if (site.isNotEmpty()) {
                    val uri = LocalUriHandler.current
                    val pages = listOf(
                        "Safety tips" to "safety", "Community guidelines" to "guidelines", "Child safety" to "child-safety", "Terms of use" to "terms",
                        "Privacy policy" to "privacy", "Contact and grievances" to "grievances", "Open-source licences" to "licenses",
                    )
                    Gap(16.dp)
                    Group {
                        pages.forEachIndexed { i, (title, page) ->
                            Cell(title, chevron = true, divider = i < pages.lastIndex, onClick = { uri.openUri("$site/$page.html") })
                        }
                    }
                }

                Gap(16.dp)
                Group {
                    Cell("Sign out", onClick = actions::signOut)
                    Cell("Delete account", titleColor = Palette.Red, divider = false, onClick = { deleting = true })
                }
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
            Gap(8.dp)
            Field(input.name, { v -> set { it.copy(name = v) } }, "First name", maxLength = SocialLimits.NAME_MAX)
            Gap(16.dp)
            Group {
                Pick("Looking for", input.lookingFor?.label ?: "Choose", LookingFor.entries, { it == input.lookingFor }, { it.label }) { l -> set { it.copy(lookingFor = l) } }
                Pick("Gender", input.gender.label, Gender.entries, { it == input.gender }, { it.label }) { g -> set { it.copy(gender = g) } }
                Pick<Religion?>("Religion", input.religion?.label ?: "Not said", Religion.entries + null, { it == input.religion }, { it?.label ?: "Prefer not to say" }) { r -> set { it.copy(religion = r) } }
                val open = social.me?.openCities.orEmpty()
                Pick("City", cityName(input.city), Cities.all.filter { it.id in open || it.id == start.city }, { it.id == input.city }, { it.name }) { c -> set { it.copy(city = c.id, haunts = if (c.id == start.city) start.haunts else emptyList()) } }
                Cell("Birthday", subtitle = "Can't be changed", value = input.birthDate, divider = false)
            }
            Header("Prompts")
            PromptsEditor(input.answers, { a -> set { it.copy(answers = a) } }, onEditing = { editingPrompt = it })
            Header("Hobbies, ${input.hobbies.size} of up to ${SocialLimits.HOBBIES_MAX}")
            HobbyPicker(input.hobbies, { h -> set { it.copy(hobbies = h) } })
            Worlds[input.city]?.let { world ->
                Header("Where you're usually around")
                HauntsPicker(world, input.haunts.orEmpty()) { h -> set { it.copy(haunts = h) } }
                Footer("Only used to say how far things are. Nobody sees it.")
            }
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
                "One notification when social apps pass your daily limit, then at most every ${Nudge.REPEAT_EVERY} minutes, ${Nudge.MAX_PER_DAY} times a day. Nothing is blocked.",
                style = Ty.callout,
                color = Palette.Label2,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
            )
            Gap(8.dp)
            Group {
                Cell("Nudge me", divider = st.enabled) { Switch(st.enabled, actions::setEnabled, label = "Nudge me") }
                if (st.enabled) {
                    val at = Nudge.LIMITS.indexOf(st.limitMinutes).coerceAtLeast(0)
                    CountCell("After ${Nudge.duration(st.limitMinutes)} a day", at, 0, Nudge.LIMITS.lastIndex, 1, "limit") { actions.setLimit(Nudge.LIMITS[it]) }
                    Cell("Usage access", subtitle = "How long each app was open", value = if (st.usageAccess) "On" else "Allow", chevron = !st.usageAccess, onClick = actions::openUsageAccess)
                    Cell("Notifications", value = if (st.notifications) "On" else "Allow", chevron = !st.notifications, divider = false, onClick = actions::requestNotifications)
                }
            }
            Footer("Usage stays on this phone. It's never sent to the server.")
            if (!st.enabled || !st.usageAccess) return@Page
            Gap(24.dp)
            Column(Modifier.padding(horizontal = 4.dp)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(Nudge.duration(st.countedMinutes), style = Ty.title1, color = if (st.countedMinutes >= st.limitMinutes) Palette.Orange else Palette.Label)
                    Text("  of ${Nudge.duration(st.limitMinutes)} today", style = Ty.callout, color = Palette.Label2, modifier = Modifier.padding(bottom = 4.dp))
                }
                Gap(10.dp)
                val f = (st.countedMinutes / st.limitMinutes.toFloat()).coerceIn(0f, 1f)
                Box(Modifier.fillMaxWidth().height(6.dp).clip(Shapes.Capsule).background(Palette.Surface3)) {
                    Box(Modifier.fillMaxWidth(f).height(6.dp).clip(Shapes.Capsule).background(if (f >= 1f) Palette.Orange else Palette.Accent))
                }
            }

            Header("Apps that count")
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
                Footer("Checked about every 15 minutes.")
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
