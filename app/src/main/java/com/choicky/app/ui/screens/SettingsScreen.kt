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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.choicky.app.ui.AppInfo
import com.choicky.app.net.NoSocial
import com.choicky.app.net.SocialActions
import com.choicky.app.net.SocialState
import com.choicky.app.ui.ChoickyActions
import com.choicky.app.ui.UiEnv
import com.choicky.app.ui.components.ActionButton
import com.choicky.app.ui.components.ButtonKind
import com.choicky.app.ui.components.CheckCircle
import com.choicky.app.ui.components.CircleGlyphButton
import com.choicky.app.ui.components.ContinuousShape
import com.choicky.app.ui.components.Gap
import com.choicky.app.ui.components.Glass
import com.choicky.app.ui.components.GlassField
import com.choicky.app.ui.components.GlassSwitch
import com.choicky.app.ui.components.Glyph
import com.choicky.app.ui.components.GroupFooter
import com.choicky.app.ui.components.GroupHeader
import com.choicky.app.ui.components.GroupedList
import com.choicky.app.ui.components.Hairline
import com.choicky.app.ui.components.HoldButton
import com.choicky.app.ui.components.IconTile
import com.choicky.app.ui.components.LabeledSlider
import com.choicky.app.ui.components.ListRow
import com.choicky.app.ui.components.PrimaryButton
import com.choicky.app.ui.components.ValueChevron
import com.choicky.app.ui.components.formatMinutes
import com.choicky.app.ui.theme.Palette
import com.choicky.core.GameState
import com.choicky.core.UsageSnapshot

@Composable
fun SettingsScreen(
    state: GameState,
    env: UiEnv,
    actions: ChoickyActions,
    social: SocialState = SocialState(),
    socialActions: SocialActions = NoSocial,
    onClose: () -> Unit,
) {
    var pickingApps by remember { mutableStateOf(false) }
    if (pickingApps) {
        AppPicker(
            apps = env.apps,
            usage = env.usage,
            initial = state.hollowApps,
            suggested = env.suggestedHollow,
            onDone = {
                actions.setHollowApps(it)
                pickingApps = false
            },
            onCancel = { pickingApps = false },
        )
        return
    }
    var hero by remember { mutableStateOf(state.heroName) }
    var companion by remember { mutableStateOf(state.companionName) }
    var server by remember(social.server) { mutableStateOf(social.server.orEmpty()) }
    val s = state.settings
    val p = env.permissions

    ScreenColumn(bottomSpace = 40.dp) {
        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            CircleGlyphButton(Glyph.Back, onClick = onClose)
        }
        Text("Settings", style = MaterialTheme.typography.displaySmall, color = Palette.Label, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))

        GroupHeader("Guardian")
        GroupedList {
            ListRow("Usage Access", leading = { IconTile(Palette.Blue, glyph = Glyph.Eye) }, onClick = actions::openUsageAccess) { Status(p.usageAccess) }
            ListRow("Display over other apps", leading = { IconTile(Palette.Indigo, glyph = Glyph.Grid) }, onClick = actions::openOverlaySettings) { Status(p.overlay) }
            ListRow("Notifications", leading = { IconTile(Palette.Red, glyph = Glyph.Bell) }, onClick = actions::requestNotifications) { Status(p.notifications) }
            ListRow("Battery", leading = { IconTile(Palette.Green, glyph = Glyph.Battery) }, divider = false, onClick = actions::openBatterySettings) { ValueChevron("Unrestricted") }
        }
        GroupFooter("Usage Access measures screen time and spots Hollow apps; display over other apps lets the Gate appear. Some phones stop background apps, so set Battery to Unrestricted. Data stays on this phone.")

        GroupHeader("Hollow apps")
        GroupedList {
            ListRow("Guarded apps", leading = { IconTile(Palette.Orange, glyph = Glyph.Lock) }, divider = false, onClick = { pickingApps = true }) {
                ValueChevron("${state.hollowApps.size}")
            }
        }
        val names = state.hollowApps.mapNotNull { pkg -> env.apps.firstOrNull { it.pkg == pkg }?.label }.sorted()
        GroupFooter(names.joinToString(" · ").ifEmpty { "None yet. Pick the apps you open on autopilot." })

        GroupHeader("Limits")
        GroupedList {
            LabeledSlider("Hollow budget", s.hollowBudgetMinutes, 15, 240, 15, "${formatMinutes(s.hollowBudgetMinutes)} / day", Palette.Orange) { v ->
                actions.updateSettings { it.copy(hollowBudgetMinutes = v) }
            }
            Divider()
            LabeledSlider("Screen-time goal", s.screenGoalMinutes, 60, 600, 15, "${formatMinutes(s.screenGoalMinutes)} / day") { v ->
                actions.updateSettings { it.copy(screenGoalMinutes = v) }
            }
            Divider()
            LabeledSlider("Gate pause", s.gateBaseDelaySec, 3, 15, 1, "${s.gateBaseDelaySec}s", Palette.Mint) { v ->
                actions.updateSettings { it.copy(gateBaseDelaySec = v) }
            }
            Divider()
            LabeledSlider("Default focus", s.defaultFocusMinutes, 5, 90, 5, "${s.defaultFocusMinutes} min") { v ->
                actions.updateSettings { it.copy(defaultFocusMinutes = v) }
            }
        }
        GroupFooter("The Gate pause grows by 4 seconds with each repeat visit to the same app. Tip: cut the Hollow budget by about 10% a week instead of all at once.")

        GroupHeader("Downtime")
        GroupedList {
            ListRow("Downtime", leading = { IconTile(Palette.Indigo, glyph = Glyph.Moon) }, divider = s.bedtimeEnabled) {
                GlassSwitch(s.bedtimeEnabled, { v -> actions.updateSettings { it.copy(bedtimeEnabled = v) } })
            }
            if (s.bedtimeEnabled) {
                LabeledSlider("Starts", s.bedtimeStartHour, 19, 23, 1, "${s.bedtimeStartHour}:00", Palette.Indigo) { v -> actions.updateSettings { it.copy(bedtimeStartHour = v) } }
                Divider()
                LabeledSlider("Ends", s.bedtimeEndHour, 4, 9, 1, "${s.bedtimeEndHour}:00", Palette.Indigo) { v -> actions.updateSettings { it.copy(bedtimeEndHour = v) } }
            }
        }
        GroupFooter("During Downtime, buying time on a Hollow app costs double Ki.")

        GroupHeader("Names")
        GroupedList {
            Column(Modifier.padding(12.dp)) {
                GlassField("Your name", hero, { hero = it.take(20) }, glyph = Glyph.Person)
                Gap(8.dp)
                GlassField("Companion's name", companion, { companion = it.take(16) }, glyph = Glyph.Sparkle)
                Gap(10.dp)
                ActionButton("Save names", Modifier.fillMaxWidth(), kind = ButtonKind.Tinted, enabled = hero.isNotBlank() && companion.isNotBlank()) { actions.rename(hero.trim(), companion.trim()) }
            }
        }

        GroupHeader("Social")
        GroupedList {
            Column(Modifier.padding(12.dp)) {
                GlassField("https://your-app.up.railway.app", server, { server = it.trim() }, glyph = Glyph.People, keyboard = KeyboardType.Uri)
                Gap(10.dp)
                ActionButton(
                    "Use this server",
                    Modifier.fillMaxWidth(),
                    kind = ButtonKind.Tinted,
                    enabled = server != social.server.orEmpty() && (server.isEmpty() || server.startsWith("https://") || server.startsWith("http://")),
                ) { socialActions.setServer(server.ifEmpty { null }) }
            }
        }
        GroupFooter(
            when (social.server) {
                null -> "No social server is set, so Plans, People and Chats are off. Enter your server's address to turn them on."
                else -> "Connected to ${social.server}. Changing it signs you out. Leave it empty to go back to the built-in server."
            },
        )

        GroupHeader("Reset")
        GroupedList {
            Column(Modifier.padding(12.dp)) {
                HoldButton("Hold to erase all progress", Modifier.fillMaxWidth()) { actions.resetAll() }
            }
        }
        GroupFooter("Erases levels, history and settings on this phone. This can't be undone.")
        Gap(24.dp)
        Text(
            "Your game, screen time and app usage stay on this device. Choicky Social only sends what's on your social profile, your plans and your messages. No ads, no tracking.",
            style = MaterialTheme.typography.bodySmall, color = Palette.Label3, modifier = Modifier.padding(horizontal = 16.dp),
        )
    }
}

@Composable
private fun Status(on: Boolean) {
    if (on) ValueChevron("On") else ValueChevron("Allow", Palette.Red)
}

@Composable
private fun Divider() {
    Box(Modifier.padding(start = 16.dp).fillMaxWidth().height(Hairline).background(Palette.Separator))
}

/** Choose which apps count as Hollow. Shows today's minutes so the choice is grounded in data. */
@Composable
fun AppPicker(
    apps: List<AppInfo>,
    usage: UsageSnapshot?,
    initial: Set<String>,
    suggested: Set<String>,
    onDone: (Set<String>) -> Unit,
    onCancel: (() -> Unit)?,
    title: String = "Hollow apps",
) {
    var selected by remember { mutableStateOf(initial) }
    var query by remember { mutableStateOf("") }
    val ordered = apps
        .filter { query.isBlank() || it.label.contains(query, ignoreCase = true) }
        .sortedWith(compareByDescending<AppInfo> { it.pkg in suggested }.thenByDescending { usage?.perApp?.get(it.pkg) ?: 0L }.thenBy { it.label })
    Box(Modifier.fillMaxSize().imePadding(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 600.dp).fillMaxSize().padding(horizontal = 18.dp)) {
            Gap(10.dp)
            Text(title, style = MaterialTheme.typography.displaySmall, color = Palette.Label)
            Gap(4.dp)
            Text(
                "The apps you open on autopilot and leave feeling worse. Messaging, maps and banking usually don't belong here.",
                style = MaterialTheme.typography.bodySmall, color = Palette.Label2,
            )
            Gap(12.dp)
            GlassField("Search apps", query, { query = it }, glyph = Glyph.Eye)
            Gap(10.dp)
            Glass(Modifier.weight(1f).fillMaxWidth()) {
                LazyColumn(Modifier.fillMaxSize()) {
                    itemsIndexed(ordered, key = { _, a -> a.pkg }) { i, app ->
                        val checked = app.pkg in selected
                        val mins = ((usage?.perApp?.get(app.pkg) ?: 0L) / 60_000L).toInt()
                        val detail = listOfNotNull(
                            if (mins > 0) "${formatMinutes(mins)} today" else null,
                            if (app.pkg in suggested) "often a time sink" else null,
                        ).joinToString(" · ").ifEmpty { null }
                        ListRow(
                            app.label,
                            subtitle = detail,
                            leading = { AppIcon(app) },
                            divider = i < ordered.lastIndex,
                            onClick = { selected = if (checked) selected - app.pkg else selected + app.pkg },
                        ) { CheckCircle(checked, Palette.Orange) }
                    }
                }
            }
            Gap(12.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                if (onCancel != null) ActionButton("Cancel", Modifier.weight(1f), kind = ButtonKind.Glass, onClick = onCancel)
                val n = selected.size
                PrimaryButton("Guard $n app${if (n == 1) "" else "s"}", Modifier.weight(2f), enabled = n > 0) { onDone(selected) }
            }
            Gap(14.dp)
        }
    }
}

@Composable
fun AppIcon(app: AppInfo, size: androidx.compose.ui.unit.Dp = 32.dp) {
    val shape = ContinuousShape(size * 0.24f)
    val icon = app.icon
    if (icon != null) {
        Image(icon, contentDescription = null, modifier = Modifier.size(size).clip(shape))
    } else {
        Box(Modifier.size(size).clip(shape).background(Palette.Raised), contentAlignment = Alignment.Center) {
            Text(app.label.take(1).uppercase(), color = Palette.Label2, fontWeight = FontWeight.Bold)
        }
    }
}

