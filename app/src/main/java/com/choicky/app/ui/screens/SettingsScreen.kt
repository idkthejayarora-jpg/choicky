package com.choicky.app.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.choicky.app.net.SocialActions
import com.choicky.app.net.SocialState
import com.choicky.app.ui.ScreenTime
import com.choicky.app.ui.components.Gap
import com.choicky.app.ui.components.Glyph
import com.choicky.app.ui.components.GroupFooter
import com.choicky.app.ui.components.GroupHeader
import com.choicky.app.ui.components.GroupedList
import com.choicky.app.ui.components.IconTile
import com.choicky.app.ui.components.ListRow
import com.choicky.app.ui.components.ValueChevron
import com.choicky.app.ui.theme.Palette
import com.choicky.core.Nudge

@Composable
fun SettingsScreen(
    social: SocialState,
    socialActions: SocialActions,
    screenTime: ScreenTime,
    onOpenScreenTime: () -> Unit,
    onClose: () -> Unit,
) {
    ScreenColumn(bottomSpace = 40.dp) {
        PageTop(onClose)
        Text("Settings", style = MaterialTheme.typography.displaySmall, color = Palette.Label, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))

        GroupHeader("Notifications")
        GroupedList {
            ListRow("Screen-time nudge", leading = { IconTile(Palette.Orange, glyph = Glyph.Hourglass) }, divider = false, onClick = onOpenScreenTime) {
                ValueChevron(if (screenTime.enabled) Nudge.duration(screenTime.limitMinutes) else "Off")
            }
        }

        GroupHeader("Server")
        GroupedList {
            Column(Modifier.padding(12.dp)) { ServerField(social, socialActions) }
        }
        GroupFooter(
            when (social.server) {
                null -> "No server is set. Enter your server's address to sign in."
                else -> "Connected to ${social.server}. Changing it signs you out. Leave it empty to go back to the built-in server."
            },
        )

        Gap(24.dp)
        Text(
            "Choicky sends the server only what's on your profile, your plans and your messages. Screen time and app usage stay on this phone. No ads, no tracking.",
            style = MaterialTheme.typography.bodySmall,
            color = Palette.Label3,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
    }
}
