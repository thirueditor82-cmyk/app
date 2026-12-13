package com.studybuddy.app.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.studybuddy.app.R
import com.studybuddy.app.onboarding.sbTextFieldColors
import com.studybuddy.app.ui.components.PillChip
import com.studybuddy.app.ui.components.SbTextButton
import com.studybuddy.app.ui.theme.Sb
import com.studybuddy.app.ui.theme.SbTheme

/**
 * Class/level chips plus "Other", which opens a box to type any level
 * (e.g. "Diploma", "Home school", "Content creator").
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LevelPicker(level: String, onLevel: (String) -> Unit, modifier: Modifier = Modifier) {
    var other by rememberSaveable { mutableStateOf(level.isNotBlank() && level !in Levels.all) }
    Column(modifier) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Levels.all.forEach { l -> PillChip(l, onClick = { other = false; onLevel(l) }, selected = !other && l == level) }
            PillChip(stringResource(R.string.level_other), onClick = {
                if (!other) { other = true; if (level in Levels.all) onLevel("") }
            }, selected = other)
        }
        if (other) {
            OutlinedTextField(
                value = level, onValueChange = { onLevel(it.take(40)) },
                label = { Text(stringResource(R.string.level_other_hint)) },
                singleLine = true, shape = Sb.ButtonShape,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                colors = sbTextFieldColors(),
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            )
        }
    }
}

/** Settings → Level: same picker in a dialog. */
@Composable
fun LevelDialog(current: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var value by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = SbTheme.colors.surface,
        title = { Text(stringResource(R.string.level)) },
        text = { LevelPicker(value, { value = it }) },
        confirmButton = { SbTextButton(stringResource(R.string.save), { onSave(value.trim()) }) },
        dismissButton = { SbTextButton(stringResource(R.string.cancel), onDismiss) },
    )
}
