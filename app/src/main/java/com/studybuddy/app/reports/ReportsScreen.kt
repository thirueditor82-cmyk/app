package com.studybuddy.app.reports

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.studybuddy.app.R
import com.studybuddy.app.core.util.Dates
import com.studybuddy.app.navigation.Navigator
import com.studybuddy.app.navigation.Routes
import com.studybuddy.app.tools.ToolScaffold
import com.studybuddy.app.ui.components.ErrorCard
import com.studybuddy.app.ui.components.OnResume
import com.studybuddy.app.ui.components.SbCard
import com.studybuddy.app.ui.components.SbTextButton
import com.studybuddy.app.ui.components.SectionLabel
import com.studybuddy.app.ui.components.TypingDots
import com.studybuddy.app.ui.components.UsageBar
import com.studybuddy.app.ui.components.WeeklyBarChart
import com.studybuddy.app.ui.theme.SbTheme

/** Weekly report: study vs screen time, stat cards, and time per distracting app. */
@Composable
fun ReportsScreen(navigator: Navigator, vm: ReportsViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val c = SbTheme.colors
    OnResume { vm.load() }
    ToolScaffold(stringResource(R.string.weekly_report), navigator::back) {
        if (s.loading) TypingDots() else ReportBody(s, navigator)
    }
}

@Composable
private fun ReportBody(s: ReportState, navigator: Navigator) {
    val c = SbTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SbCard(Modifier.fillMaxWidth()) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Legend(c.accent, stringResource(R.string.study_time_label))
                Legend(c.chartScreen, stringResource(R.string.screen_time_label))
            }
            Spacer(Modifier.height(16.dp))
            WeeklyBarChart(s.days)
        }
        if (!s.hasUsageAccess) {
            ErrorCard(stringResource(R.string.report_needs_usage))
            SbTextButton(stringResource(R.string.focus_guard), { navigator.open(Routes.FOCUS) })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard(stringResource(R.string.total_study), Dates.minutesLabel(s.totalStudyMinutes), Modifier.weight(1f))
            StatCard(stringResource(R.string.best_day), s.bestDay ?: "—", Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard(stringResource(R.string.streak), pluralStringResource(R.plurals.days_n, s.streak, s.streak), Modifier.weight(1f))
            StatCard(
                stringResource(R.string.most_used_app),
                s.apps.firstOrNull()?.takeIf { it.minutes > 0 }?.label ?: "—", Modifier.weight(1f),
            )
        }
        if (s.apps.isNotEmpty()) {
            SectionLabel(stringResource(R.string.time_per_app))
            SbCard(Modifier.fillMaxWidth()) {
                val max = (s.apps.maxOf { it.minutes }).coerceAtLeast(1)
                s.apps.forEach { app ->
                    Row(Modifier.fillMaxWidth()) {
                        Text(app.label, style = MaterialTheme.typography.bodyMedium, color = c.text, modifier = Modifier.weight(1f))
                        Text(Dates.minutesLabel(app.minutes), style = MaterialTheme.typography.bodySmall, color = c.textMuted)
                    }
                    Spacer(Modifier.height(6.dp))
                    UsageBar(app.minutes.toFloat() / max)
                    Spacer(Modifier.height(14.dp))
                }
            }
        }
        Text(
            stringResource(R.string.report_privacy), style = MaterialTheme.typography.bodySmall, color = c.textMuted,
        )
    }
}

@Composable
private fun Legend(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.bodySmall, color = SbTheme.colors.textMuted)
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier) {
    SbCard(modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = SbTheme.colors.textMuted)
        Spacer(Modifier.height(4.dp))
        Text(value, style = MaterialTheme.typography.titleLarge, color = SbTheme.colors.text, maxLines = 1)
    }
}
