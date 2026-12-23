package com.choicky.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.choicky.app.ui.Device
import com.choicky.app.ui.UpdateState
import com.choicky.app.ui.components.Button
import com.choicky.app.ui.components.Cell
import com.choicky.app.ui.components.Gap
import com.choicky.app.ui.components.Glyph
import com.choicky.app.ui.components.GlyphIcon
import com.choicky.app.ui.components.HGap
import com.choicky.app.ui.components.LocalInsets
import com.choicky.app.ui.components.Mark
import com.choicky.app.ui.components.Progress
import com.choicky.app.ui.components.Shapes
import com.choicky.app.ui.components.pressable
import com.choicky.app.ui.components.rim
import com.choicky.app.ui.theme.Palette
import com.choicky.app.ui.theme.Ty

/**
 * The update card: when a newer Choicky is out it drops in from the top, over whatever is on
 * screen, and follows the update through: download, permission, installer. Never in the way:
 * close it and it stays away until the next launch.
 */
@Composable
fun BoxScope.UpdateCard(device: Device) {
    val state = device.update
    val insets = LocalInsets.current
    val uri = LocalUriHandler.current
    var last by remember { mutableStateOf<UpdateState>(UpdateState.None) }
    val show = when (state) {
        is UpdateState.Available, is UpdateState.Downloading, is UpdateState.NeedsPermission, is UpdateState.Installing -> true
        is UpdateState.Failed -> state.reinstall != null
        else -> false
    }
    if (show) last = state
    AnimatedVisibility(
        show,
        modifier = Modifier.align(Alignment.TopCenter).padding(top = insets.top + 10.dp, start = 14.dp, end = 14.dp),
        enter = slideInVertically(spring(dampingRatio = 0.78f, stiffness = 380f)) { -it * 2 } + fadeIn(tween(220)),
        exit = slideOutVertically(tween(240)) { -it * 2 } + fadeOut(tween(200)),
    ) {
        val s = last
        Column(
            Modifier.widthIn(max = 520.dp).fillMaxWidth().clip(Shapes.Card).background(Color(0xF21C1916)).rim(Shapes.Card, strong = true)
                .padding(start = 18.dp, end = 14.dp, top = 16.dp, bottom = 16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Mark(44.dp)
                HGap(12.dp)
                Column(Modifier.weight(1f)) {
                    Text(
                        when (s) {
                            is UpdateState.Available -> "A new Choicky is ready"
                            is UpdateState.Downloading -> "Downloading the update"
                            is UpdateState.NeedsPermission -> "One switch, then it installs"
                            is UpdateState.Installing -> "Almost there"
                            is UpdateState.Failed -> "This update needs a reinstall"
                            else -> ""
                        },
                        style = Ty.headline,
                        color = Palette.Label,
                    )
                    Text(
                        when (s) {
                            is UpdateState.Available -> "Version ${s.version}" + (if (s.sizeMb > 0) " · %.1f MB".format(s.sizeMb) else "")
                            is UpdateState.Downloading -> "Version ${s.version} · ${(s.progress * 100).toInt()}%"
                            is UpdateState.NeedsPermission -> "Turn on \"Allow from this source\" for Choicky, then come back."
                            is UpdateState.Installing -> "Confirm on the next screen to update."
                            is UpdateState.Failed -> s.message
                            else -> ""
                        },
                        style = Ty.footnote,
                        color = Palette.Label2,
                    )
                }
                if (s !is UpdateState.Downloading) {
                    Box(
                        Modifier.size(32.dp).clip(CircleShape).pressable(onClick = device::dismissUpdate),
                        contentAlignment = Alignment.Center,
                    ) { GlyphIcon(Glyph.Close, Palette.Label3, size = 13.dp, description = "Not now") }
                }
            }
            when (s) {
                is UpdateState.Available -> {
                    Gap(14.dp)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button("Update", Modifier.weight(1f), onClick = device::startUpdate)
                    }
                }
                is UpdateState.Downloading -> {
                    Gap(14.dp)
                    Progress(s.progress)
                }
                is UpdateState.NeedsPermission -> {
                    Gap(14.dp)
                    Button("Open settings", Modifier.fillMaxWidth(), onClick = device::startUpdate)
                }
                is UpdateState.Failed -> s.reinstall?.let { page ->
                    Gap(14.dp)
                    Button("Get it from the website", Modifier.fillMaxWidth()) { uri.openUri(page) }
                }
                else -> Unit
            }
        }
    }
}

/** The app's version, and a way to check for a newer one, for the bottom of Profile. */
@Composable
fun UpdateRow(device: Device) {
    if (!device.selfUpdates) {
        Cell("Version", value = device.version, divider = false)
        return
    }
    val state = device.update
    Row(
        Modifier.fillMaxWidth().pressable { if (state !is UpdateState.Downloading) device.checkForUpdate(manual = true) }
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Check for updates", style = Ty.body.copy(fontWeight = FontWeight.Medium), color = Palette.Label)
            Text(
                when (state) {
                    is UpdateState.Checking -> "Checking…"
                    is UpdateState.UpToDate -> "You're on the newest version"
                    is UpdateState.Available -> "Version ${state.version} is ready"
                    is UpdateState.Downloading -> "Downloading… ${(state.progress * 100).toInt()}%"
                    is UpdateState.Failed -> state.message
                    else -> if (device.version.isNotEmpty()) "This is ${device.version}" else "Updates install inside the app"
                },
                style = Ty.footnote,
                color = Palette.Label2,
            )
        }
        GlyphIcon(Glyph.Chevron, Palette.Accent.copy(alpha = 0.7f), size = 13.dp)
    }
}
