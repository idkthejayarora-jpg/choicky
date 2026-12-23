package com.choicky.app.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.choicky.app.ui.components.Cell
import com.choicky.app.ui.components.Chip
import com.choicky.app.ui.components.Divider
import com.choicky.app.ui.components.Group
import com.choicky.app.ui.components.HGap
import com.choicky.app.ui.components.controlFill
import com.choicky.app.ui.components.tap
import com.choicky.app.ui.theme.Palette
import com.choicky.app.ui.theme.Ty
import com.choicky.core.social.Passport
import com.choicky.core.social.Spark
import com.choicky.core.social.Sparks

/** What a spark needs next, in a line. */
fun sparkLine(s: Spark): String {
    val more = Sparks.NEEDED - s.interested
    val need = if (more == 1) "One more makes a group." else "$more more make a group."
    return when {
        s.ready && s.mine -> "${s.interested} of you are in. Pick a time and it's a plan."
        s.ready -> "${s.interested} people are in."
        s.mine && s.interested <= 1 -> "You're in. $need"
        s.interested == 0 -> "${s.people} people here are into it."
        else -> "${s.interested} in. $need"
    }
}

/**
 * Plans that could happen: hobbies people here share and nobody is hosting. Saying "I'm in" costs
 * nothing and shows nobody's name; at three there's a group, and hosting is only picking a time.
 */
@Composable
fun SparkList(sparks: List<Spark>, onSet: (String, Boolean) -> Unit, onHost: (String) -> Unit) {
    Group {
        sparks.forEachIndexed { i, s ->
            Row(Modifier.padding(start = 16.dp, end = 10.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).tap(role = Role.Button) { onHost(s.hobby) }) {
                    Text(hobbyName(s.hobby), style = Ty.headline, color = Palette.Label)
                    Text(sparkLine(s), style = Ty.subhead, color = Palette.Label2)
                }
                HGap(12.dp)
                if (s.ready && s.mine) Chip("Host it", selected = true) { onHost(s.hobby) }
                else Chip(if (s.mine) "You're in" else "I'm in", selected = s.mine, fill = controlFill) { onSet(s.hobby, !s.mine) }
            }
            if (i < sparks.lastIndex) Divider(inset = 16.dp)
        }
    }
}

/**
 * What you've done off the phone, from plans other people saw you at. No points and no streak:
 * it only ever grows, and nobody else sees it.
 */
@Composable
fun PassportCard(p: Passport?, onPlans: () -> Unit) {
    if (p == null || p.plans == 0) {
        Group { Cell("No plans yet", subtitle = "Go to one, and what you did is kept here.", value = "Find one", chevron = true, divider = false, onClick = onPlans) }
        return
    }
    Group {
        Row(Modifier.fillMaxWidth().padding(16.dp)) {
            Figure(p.plans, if (p.plans == 1) "plan" else "plans", Modifier.weight(1f))
            Figure(p.people, if (p.people == 1) "person met" else "people met", Modifier.weight(1f))
            Figure(p.hosted, "hosted", Modifier.weight(1f))
        }
        Divider(inset = 16.dp)
        Text(
            p.stamps.joinToString(", ") { hobbyName(it.hobby) + if (it.times > 1) " ×${it.times}" else "" },
            style = Ty.subhead, color = Palette.Label2, modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        )
    }
}

@Composable
private fun Figure(n: Int, label: String, modifier: Modifier) {
    Column(modifier.semantics(mergeDescendants = true) { }) {
        Text("$n", style = Ty.title1.copy(fontFeatureSettings = "tnum"), color = Palette.Label)
        Text(label, style = Ty.footnote, color = Palette.Label2)
    }
}
