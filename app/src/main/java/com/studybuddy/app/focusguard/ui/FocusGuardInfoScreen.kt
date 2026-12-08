package com.studybuddy.app.focusguard.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.studybuddy.app.R
import com.studybuddy.app.navigation.Navigator
import com.studybuddy.app.tools.ToolScaffold
import com.studybuddy.app.ui.components.SbCard
import com.studybuddy.app.ui.theme.SbTheme

/**
 * Plain-language explanation of every Focus Guard permission and what happens to the data.
 * Also used as the prominent disclosure for Google Play's permission review.
 */
@Composable
fun FocusGuardInfoScreen(navigator: Navigator) {
    val sections = listOf(
        R.string.info_what_title to R.string.info_what_body,
        R.string.info_usage_title to R.string.info_usage_body,
        R.string.info_overlay_title to R.string.info_overlay_body,
        R.string.info_service_title to R.string.info_service_body,
        R.string.info_boot_title to R.string.info_boot_body,
        R.string.info_privacy_title to R.string.info_privacy_body,
        R.string.info_control_title to R.string.info_control_body,
    )
    ToolScaffold(stringResource(R.string.how_focus_guard_works), navigator::back) {
        sections.forEach { (title, body) ->
            SbCard(Modifier.fillMaxWidth()) {
                Text(stringResource(title), style = MaterialTheme.typography.titleMedium, color = SbTheme.colors.text)
                Text(stringResource(body), style = MaterialTheme.typography.bodyMedium, color = SbTheme.colors.textMuted)
            }
        }
    }
}
