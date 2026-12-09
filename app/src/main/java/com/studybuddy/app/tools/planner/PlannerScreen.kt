package com.studybuddy.app.tools.planner

import kotlinx.coroutines.delay
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.rememberScrollState
import android.Manifest
import android.app.DatePickerDialog
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.studybuddy.app.R
import com.studybuddy.app.core.util.Dates
import com.studybuddy.app.navigation.Navigator
import com.studybuddy.app.tools.ToolScaffold
import com.studybuddy.app.tools.ToolTextField
import com.studybuddy.app.ui.components.CardDivider
import com.studybuddy.app.ui.components.PillChip
import com.studybuddy.app.ui.components.PrimaryButton
import com.studybuddy.app.ui.components.SbCard
import com.studybuddy.app.ui.components.SecondaryButton
import com.studybuddy.app.ui.components.SectionLabel
import com.studybuddy.app.ui.components.SettingsSwitchRow
import com.studybuddy.app.ui.theme.SbTheme
import java.time.LocalDate

/** Exam dates + subjects + daily free time → a day-by-day timetable with reminders. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlannerScreen(navigator: Navigator, vm: PlannerViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val exams by vm.exams.collectAsStateWithLifecycle()
    val plan by vm.plan.collectAsStateWithLifecycle()
    val minutes by vm.dailyMinutes.collectAsStateWithLifecycle()
    val (remindersOn, reminderHour) = vm.reminders.collectAsStateWithLifecycle().value
    var subject by rememberSaveable { mutableStateOf("") }
    var date by rememberSaveable { mutableStateOf(LocalDate.now().plusDays(14).toString()) }
    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

    val scroll = rememberScrollState()
    var timetableY by remember { mutableIntStateOf(0) }
    var scrollRequests by remember { mutableIntStateOf(0) }
    // After "Make my timetable", bring the new timetable into view (it is below the fold on most phones).
    LaunchedEffect(plan, scrollRequests) {
        if (scrollRequests > 0 && plan.isNotEmpty()) { delay(150); scroll.animateScrollTo(timetableY) }
    }
    ToolScaffold(stringResource(R.string.tool_planner), navigator::back, scroll = scroll) {
        SectionLabel(stringResource(R.string.your_exams))
        SbCard(Modifier.fillMaxWidth(), padding = PaddingValues(0.dp)) {
            exams.forEachIndexed { i, e ->
                if (i > 0) CardDivider()
                Row(Modifier.padding(start = 16.dp).heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(e.subject, style = MaterialTheme.typography.bodyLarge, color = SbTheme.colors.text)
                        Text(Dates.pretty(LocalDate.parse(e.date)), style = MaterialTheme.typography.bodySmall, color = SbTheme.colors.textMuted)
                    }
                    IconButton(onClick = { vm.deleteExam(e.id) }) {
                        Icon(Icons.Outlined.Close, stringResource(R.string.remove), tint = SbTheme.colors.textMuted)
                    }
                }
            }
            if (exams.isNotEmpty()) CardDivider()
            Column(Modifier.padding(16.dp)) {
                ToolTextField(subject, { subject = it }, stringResource(R.string.subject), singleLine = true)
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    PillChip(
                        Dates.pretty(LocalDate.parse(date)),
                        onClick = {
                            val d = LocalDate.parse(date)
                            DatePickerDialog(context, { _, y, m, day -> date = LocalDate.of(y, m + 1, day).toString() }, d.year, d.monthValue - 1, d.dayOfMonth)
                                .apply { datePicker.minDate = System.currentTimeMillis() }
                                .show()
                        },
                        icon = Icons.Outlined.CalendarMonth,
                    )
                    SecondaryButton(
                        stringResource(R.string.add_exam),
                        onClick = { vm.addExam(subject, LocalDate.parse(date)); subject = "" },
                        enabled = subject.isNotBlank(),
                    )
                }
            }
        }

        SectionLabel(stringResource(R.string.free_time_per_day))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(30, 60, 90, 120, 180, 240).forEach { m ->
                PillChip(Dates.minutesLabel(m), { vm.setDailyMinutes(m) }, selected = minutes == m)
            }
        }
        PrimaryButton(stringResource(R.string.make_timetable), { vm.generate(); scrollRequests++ }, Modifier.fillMaxWidth(), enabled = exams.isNotEmpty())

        SbCard(Modifier.fillMaxWidth(), padding = PaddingValues(0.dp)) {
            SettingsSwitchRow(
                stringResource(R.string.daily_reminder),
                checked = remindersOn,
                subtitle = stringResource(R.string.reminder_at, Dates.clock(reminderHour * 60)),
                onChange = { on ->
                    if (on && Build.VERSION.SDK_INT >= 33) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    vm.setReminders(on, reminderHour)
                },
            )
            if (remindersOn) {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(7, 16, 18, 20).forEach { h ->
                        PillChip(Dates.clock(h * 60), { vm.setReminders(true, h) }, selected = reminderHour == h)
                    }
                }
            }
        }

        if (plan.isNotEmpty()) {
            Box(Modifier.onGloballyPositioned { timetableY = it.positionInParent().y.toInt() }) {
                SectionLabel(stringResource(R.string.your_timetable))
            }
        }
        plan.forEach { (day, items) ->
            val d = LocalDate.parse(day)
            SbCard(Modifier.fillMaxWidth(), padding = PaddingValues(vertical = 8.dp)) {
                Text(
                    if (d == LocalDate.now()) stringResource(R.string.today) else Dates.pretty(d),
                    style = MaterialTheme.typography.titleSmall, color = SbTheme.colors.accentDark,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
                items.forEach { item ->
                    Row(
                        Modifier.fillMaxWidth().clickable { vm.toggleDone(item) }.padding(end = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = item.done, onCheckedChange = { vm.toggleDone(item) },
                            colors = CheckboxDefaults.colors(checkedColor = SbTheme.colors.accent),
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                item.subject, style = MaterialTheme.typography.bodyLarge, color = SbTheme.colors.text,
                                textDecoration = if (item.done) TextDecoration.LineThrough else null,
                            )
                            Text(item.task, style = MaterialTheme.typography.bodySmall, color = SbTheme.colors.textMuted)
                        }
                        Text(Dates.minutesLabel(item.minutes), style = MaterialTheme.typography.labelMedium, color = SbTheme.colors.textMuted)
                    }
                }
            }
        }
    }
}
