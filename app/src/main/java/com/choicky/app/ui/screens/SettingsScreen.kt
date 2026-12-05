package com.choicky.app.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.choicky.app.ui.AppInfo
import com.choicky.app.ui.ChoickyActions
import com.choicky.app.ui.UiEnv
import com.choicky.app.ui.components.Gap
import com.choicky.app.ui.components.GhostButton
import com.choicky.app.ui.components.GlassCard
import com.choicky.app.ui.components.HoldButton
import com.choicky.app.ui.components.NeonButton
import com.choicky.app.ui.components.Pill
import com.choicky.app.ui.components.RowGap
import com.choicky.app.ui.components.SectionHeader
import com.choicky.app.ui.components.formatMinutes
import com.choicky.app.ui.theme.Palette
import com.choicky.core.GameState
import com.choicky.core.UsageSnapshot

@Composable
fun SettingsScreen(state: GameState, env: UiEnv, actions: ChoickyActions, onClose: () -> Unit) {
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
    val s = state.settings

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        Gap(12.dp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("SETTINGS", style = MaterialTheme.typography.headlineSmall, color = Palette.Text, modifier = Modifier.weight(1f))
            GhostButton("Close", onClick = onClose)
        }
        Gap(12.dp)

        SectionHeader("守", "Guardian", Palette.Danger)
        GlassCard(Modifier.fillMaxWidth()) {
            PermissionRow("Usage Access", "Lets Choicky see which app is open and measure screen time. Data stays on this phone.", env.permissions.usageAccess, actions::openUsageAccess)
            PermissionRow("Display over other apps", "Lets the Gate appear on top of a Hollow app.", env.permissions.overlay, actions::openOverlaySettings)
            PermissionRow("Notifications", "Shows the focus timer and Guardian status.", env.permissions.notifications, actions::requestNotifications)
            Gap(4.dp)
            GhostButton("Battery: keep Guardian alive", Modifier.fillMaxWidth(), sub = "Some phones kill background apps. Set Choicky to Unrestricted.", onClick = actions::openBatterySettings)
        }
        Gap(16.dp)

        SectionHeader("虚", "Hollow Apps", Palette.Sakura)
        GlassCard(Modifier.fillMaxWidth()) {
            Text("${state.hollowApps.size} apps guarded by the Gate", style = MaterialTheme.typography.titleSmall, color = Palette.Text)
            Gap(4.dp)
            val names = state.hollowApps.mapNotNull { p -> env.apps.firstOrNull { it.pkg == p }?.label }.sorted()
            Text(names.joinToString(" · ").ifEmpty { "None yet." }, style = MaterialTheme.typography.bodySmall, color = Palette.TextDim)
            Gap(10.dp)
            NeonButton("Choose Hollow apps", Modifier.fillMaxWidth()) { pickingApps = true }
        }
        Gap(16.dp)

        SectionHeader("限", "Limits", Palette.Gold)
        GlassCard(Modifier.fillMaxWidth()) {
            LabeledSlider("Hollow budget: ${formatMinutes(s.hollowBudgetMinutes)} / day", s.hollowBudgetMinutes, 15, 240, 15) { v ->
                actions.updateSettings { it.copy(hollowBudgetMinutes = v) }
            }
            LabeledSlider("Screen-time goal: ${formatMinutes(s.screenGoalMinutes)} / day", s.screenGoalMinutes, 60, 600, 15) { v ->
                actions.updateSettings { it.copy(screenGoalMinutes = v) }
            }
            LabeledSlider("Gate breathing delay: ${s.gateBaseDelaySec}s (+4s per repeat visit)", s.gateBaseDelaySec, 3, 15, 1) { v ->
                actions.updateSettings { it.copy(gateBaseDelaySec = v) }
            }
            LabeledSlider("Default Dojo round: ${s.defaultFocusMinutes} min", s.defaultFocusMinutes, 5, 90, 5) { v ->
                actions.updateSettings { it.copy(defaultFocusMinutes = v) }
            }
            Text(
                "Tip: cut the Hollow budget by about 10% a week instead of all at once. Gradual cuts tend to stick better than cold turkey.",
                style = MaterialTheme.typography.bodySmall, color = Palette.TextMuted,
            )
        }
        Gap(16.dp)

        SectionHeader("月", "Moon Shrine", Palette.Violet)
        GlassCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Bedtime mode", style = MaterialTheme.typography.titleSmall, color = Palette.Text)
                    Text("Unlocking Hollow apps costs double Ki between these hours.", style = MaterialTheme.typography.bodySmall, color = Palette.TextDim)
                }
                Switch(
                    checked = s.bedtimeEnabled,
                    onCheckedChange = { v -> actions.updateSettings { it.copy(bedtimeEnabled = v) } },
                    colors = SwitchDefaults.colors(checkedThumbColor = Palette.Night0, checkedTrackColor = Palette.Violet),
                )
            }
            if (s.bedtimeEnabled) {
                LabeledSlider("Starts at ${s.bedtimeStartHour}:00", s.bedtimeStartHour, 19, 23, 1) { v -> actions.updateSettings { it.copy(bedtimeStartHour = v) } }
                LabeledSlider("Ends at ${s.bedtimeEndHour}:00", s.bedtimeEndHour, 4, 9, 1) { v -> actions.updateSettings { it.copy(bedtimeEndHour = v) } }
            }
        }
        Gap(16.dp)

        SectionHeader("名", "Names", Palette.Cyan)
        GlassCard(Modifier.fillMaxWidth()) {
            ChoickyField("Your name", hero) { hero = it.take(20) }
            Gap(8.dp)
            ChoickyField("Companion's name", companion) { companion = it.take(16) }
            Gap(10.dp)
            GhostButton("Save names", Modifier.fillMaxWidth()) { actions.rename(hero, companion) }
        }
        Gap(16.dp)

        SectionHeader("危", "Danger Zone", Palette.Danger)
        GlassCard(Modifier.fillMaxWidth()) {
            Text("Erase all progress and start over. This can't be undone.", style = MaterialTheme.typography.bodySmall, color = Palette.TextDim)
            Gap(8.dp)
            HoldButton("Hold to reset everything", Modifier.fillMaxWidth()) { actions.resetAll() }
        }
        Gap(16.dp)
        Text(
            "Choicky keeps every byte on this device. No account, no ads, no tracking.",
            style = MaterialTheme.typography.bodySmall, color = Palette.TextMuted,
        )
        Gap(110.dp)
    }
}

@Composable
private fun PermissionRow(title: String, detail: String, granted: Boolean, onFix: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = Palette.Text)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = Palette.TextDim)
        }
        RowGap(10.dp)
        if (granted) Pill("ON", Palette.Jade) else GhostButton("Grant", color = Palette.Danger, onClick = onFix)
    }
}

@Composable
fun LabeledSlider(label: String, value: Int, min: Int, max: Int, step: Int, onChange: (Int) -> Unit) {
    Text(label, style = MaterialTheme.typography.titleSmall, color = Palette.Text, modifier = Modifier.padding(top = 6.dp))
    Slider(
        value = value.toFloat(),
        onValueChange = { raw -> onChange(((raw - min) / step).toInt() * step + min) },
        valueRange = min.toFloat()..max.toFloat(),
        colors = SliderDefaults.colors(thumbColor = Palette.Sakura, activeTrackColor = Palette.Sakura, inactiveTrackColor = Color.White.copy(alpha = 0.1f)),
    )
}

@Composable
fun ChoickyField(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Palette.Sakura,
            unfocusedBorderColor = Palette.GlassStroke,
            focusedLabelColor = Palette.Sakura,
            cursorColor = Palette.Sakura,
            focusedTextColor = Palette.Text,
            unfocusedTextColor = Palette.Text,
        ),
    )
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
    title: String = "Choose your Hollow apps",
) {
    var selected by remember { mutableStateOf(initial) }
    var query by remember { mutableStateOf("") }
    val ordered = apps
        .filter { query.isBlank() || it.label.contains(query, ignoreCase = true) }
        .sortedWith(compareByDescending<AppInfo> { it.pkg in suggested }.thenByDescending { usage?.perApp?.get(it.pkg) ?: 0L }.thenBy { it.label })
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        Gap(12.dp)
        Text(title.uppercase(), style = MaterialTheme.typography.headlineSmall, color = Palette.Text)
        Text(
            "Hollow apps are the ones you open on autopilot and leave feeling worse. Messaging, maps and banking usually don't belong here.",
            style = MaterialTheme.typography.bodySmall, color = Palette.TextDim,
        )
        Gap(10.dp)
        ChoickyField("Search apps", query) { query = it }
        Gap(8.dp)
        LazyColumn(Modifier.weight(1f)) {
            items(ordered, key = { it.pkg }) { app ->
                val checked = app.pkg in selected
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { selected = if (checked) selected - app.pkg else selected + app.pkg }
                        .background(if (checked) Palette.Sakura.copy(alpha = 0.1f) else Color.Transparent)
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val icon = app.icon
                    if (icon != null) {
                        Image(icon, contentDescription = null, modifier = Modifier.size(36.dp).clip(RoundedCornerShape(9.dp)))
                    } else {
                        Box(Modifier.size(36.dp).clip(RoundedCornerShape(9.dp)).background(Palette.Night3), contentAlignment = Alignment.Center) {
                            Text(app.label.take(1), color = Palette.TextDim, fontWeight = FontWeight.Bold)
                        }
                    }
                    RowGap(12.dp)
                    Column(Modifier.weight(1f)) {
                        Text(app.label, style = MaterialTheme.typography.titleSmall, color = Palette.Text)
                        val mins = ((usage?.perApp?.get(app.pkg) ?: 0L) / 60_000L).toInt()
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (mins > 0) Text("${formatMinutes(mins)} today", style = MaterialTheme.typography.bodySmall, color = Palette.TextMuted)
                            if (app.pkg in suggested) Text("often a time sink", style = MaterialTheme.typography.bodySmall, color = Palette.Sakura)
                        }
                    }
                    Checkbox(
                        checked = checked,
                        onCheckedChange = { selected = if (checked) selected - app.pkg else selected + app.pkg },
                        colors = CheckboxDefaults.colors(checkedColor = Palette.Sakura, uncheckedColor = Palette.TextMuted, checkmarkColor = Palette.Night0),
                    )
                }
            }
        }
        Gap(10.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (onCancel != null) GhostButton("Cancel", Modifier.weight(1f), onClick = onCancel)
            NeonButton("Guard ${selected.size} apps", Modifier.weight(2f), enabled = selected.isNotEmpty()) { onDone(selected) }
        }
        Gap(16.dp)
    }
}
