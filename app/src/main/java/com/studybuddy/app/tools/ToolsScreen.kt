package com.studybuddy.app.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Quiz
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material.icons.outlined.Summarize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.studybuddy.app.R
import com.studybuddy.app.navigation.Navigator
import com.studybuddy.app.navigation.Routes
import com.studybuddy.app.ui.components.IconBadge
import com.studybuddy.app.ui.components.SbCard
import com.studybuddy.app.ui.components.SbTopBar
import com.studybuddy.app.ui.theme.Sb
import com.studybuddy.app.ui.theme.SbTheme

private data class Tool(val icon: ImageVector, val title: Int, val subtitle: Int, val route: String)

@Composable
fun ToolsScreen(navigator: Navigator) {
    val tools = listOf(
        Tool(Icons.Outlined.Calculate, R.string.tool_problem, R.string.tool_problem_sub, Routes.PROBLEM),
        Tool(Icons.Outlined.Quiz, R.string.tool_quiz, R.string.tool_quiz_sub, Routes.quiz()),
        Tool(Icons.Outlined.Style, R.string.tool_flashcards, R.string.tool_flashcards_sub, Routes.flashcards()),
        Tool(Icons.Outlined.Summarize, R.string.tool_summariser, R.string.tool_summariser_sub, Routes.SUMMARISER),
        Tool(Icons.Outlined.CalendarMonth, R.string.tool_planner, R.string.tool_planner_sub, Routes.PLANNER),
        Tool(Icons.Outlined.School, R.string.tool_exam, R.string.tool_exam_sub, Routes.EXAM),
        Tool(Icons.Outlined.EditNote, R.string.tool_writing, R.string.tool_writing_sub, Routes.WRITING),
        Tool(Icons.Outlined.Lightbulb, R.string.tool_tips, R.string.tool_tips_sub, Routes.TIPS),
    )
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        SbTopBar(stringResource(R.string.study_tools), navigator::back)
        LazyColumn(
            contentPadding = PaddingValues(horizontal = Sb.ScreenPadding, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(tools) { tool ->
                SbCard(onClick = { navigator.open(tool.route) }, modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(tool.icon)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(tool.title), style = MaterialTheme.typography.titleMedium, color = SbTheme.colors.text)
                            Text(stringResource(tool.subtitle), style = MaterialTheme.typography.bodySmall, color = SbTheme.colors.textMuted)
                        }
                        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = SbTheme.colors.textMuted)
                    }
                }
            }
        }
    }
}
