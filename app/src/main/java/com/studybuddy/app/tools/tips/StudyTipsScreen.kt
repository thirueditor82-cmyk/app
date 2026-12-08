package com.studybuddy.app.tools.tips

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.SelfImprovement
import androidx.compose.material.icons.outlined.Spa
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.studybuddy.app.R
import com.studybuddy.app.navigation.Navigator
import com.studybuddy.app.tools.AiOutput
import com.studybuddy.app.tools.AiToolViewModel
import com.studybuddy.app.tools.ToolScaffold
import com.studybuddy.app.ui.components.IconBadge
import com.studybuddy.app.ui.components.SbCard
import com.studybuddy.app.ui.components.SbTextButton
import com.studybuddy.app.ui.theme.SbTheme

private data class TipGroup(val icon: ImageVector, val title: Int, val tips: Int, val topic: String)

/** Curated offline tips, plus "Ask Buddy for more" for personalised ideas. */
@Composable
fun StudyTipsScreen(navigator: Navigator, vm: AiToolViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    var open by rememberSaveable { mutableStateOf(0) }
    val groups = listOf(
        TipGroup(Icons.Outlined.Psychology, R.string.tips_memory, R.array.tips_memory, "memory tricks"),
        TipGroup(Icons.Outlined.Timer, R.string.tips_focus, R.array.tips_focus, "focus techniques"),
        TipGroup(Icons.Outlined.SelfImprovement, R.string.tips_procrastination, R.array.tips_procrastination, "beating procrastination"),
        TipGroup(Icons.Outlined.Spa, R.string.tips_stress, R.array.tips_stress, "handling exam stress"),
    )
    ToolScaffold(stringResource(R.string.tool_tips), navigator::back) {
        groups.forEachIndexed { i, g ->
            val expanded = open == i
            SbCard(onClick = { open = if (expanded) -1 else i }, modifier = Modifier.fillMaxWidth().animateContentSize()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(g.icon, 40.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(stringResource(g.title), style = MaterialTheme.typography.titleMedium, color = SbTheme.colors.text, modifier = Modifier.weight(1f))
                    Icon(if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null, tint = SbTheme.colors.textMuted)
                }
                if (expanded) {
                    Spacer(Modifier.height(8.dp))
                    stringArrayResource(g.tips).forEach { tip ->
                        Row(Modifier.padding(vertical = 6.dp)) {
                            Text("•  ", color = SbTheme.colors.accent, style = MaterialTheme.typography.bodyLarge)
                            Text(tip, style = MaterialTheme.typography.bodyLarge, color = SbTheme.colors.text)
                        }
                    }
                    SbTextButton(stringResource(R.string.ask_buddy_more), {
                        vm.run(
                            "Give me 5 fresh, practical study tips about ${g.topic} that suit my level. " +
                                "Number them, keep each to two sentences, and add a tiny example for each.",
                        )
                    })
                }
            }
        }
        AiOutput(state, onRetry = vm::retry)
    }
}
