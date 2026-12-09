package com.studybuddy.app.tools.examprep

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Quiz
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.studybuddy.app.R
import com.studybuddy.app.navigation.Navigator
import com.studybuddy.app.navigation.Routes
import com.studybuddy.app.tools.AiOutput
import com.studybuddy.app.tools.AiToolViewModel
import com.studybuddy.app.tools.ToolScaffold
import com.studybuddy.app.tools.ToolTextField
import com.studybuddy.app.ui.components.PillChip
import com.studybuddy.app.ui.components.PrimaryButton
import com.studybuddy.app.ui.components.SecondaryButton
import com.studybuddy.app.ui.theme.SbTheme

/** Important topics, revision tips and a practice test for a chosen subject. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExamPrepScreen(navigator: Navigator, vm: AiToolViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    var subject by rememberSaveable { mutableStateOf("") }
    var days by rememberSaveable { mutableStateOf(7) }

    ToolScaffold(stringResource(R.string.tool_exam), navigator::back) {
        ToolTextField(subject, { subject = it }, stringResource(R.string.subject_or_chapter), singleLine = true)
        Text(stringResource(R.string.exam_in), style = MaterialTheme.typography.titleSmall, color = SbTheme.colors.text)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(1, 3, 7, 14, 30).forEach { d ->
                PillChip(pluralStringResource(R.plurals.days_n, d, d), { days = d }, selected = days == d)
            }
        }
        PrimaryButton(
            stringResource(R.string.topics_and_tips),
            onClick = {
                vm.run(
                    "I have an exam on \"$subject\" in $days day(s). Help me prepare. Use this Markdown layout:\n" +
                        "## Most important topics\n(numbered, most likely to be asked first, one line on why each matters)\n" +
                        "## Revision plan\n(a short plan that fits $days day(s))\n" +
                        "## Revision tips\n(4 to 6 practical tips for this subject)\n" +
                        "## Common mistakes\n(3 to 5 bullets)\nEnd with one encouraging sentence.",
                )
            },
            enabled = subject.isNotBlank() && !state.loading, modifier = Modifier.fillMaxWidth(),
        )
        SecondaryButton(
            stringResource(R.string.practice_test), onClick = { navigator.open(Routes.quiz(subject)) },
            enabled = subject.isNotBlank(), icon = Icons.Outlined.Quiz, modifier = Modifier.fillMaxWidth(),
        )
        AiOutput(state, onRetry = vm::retry)
    }
}
