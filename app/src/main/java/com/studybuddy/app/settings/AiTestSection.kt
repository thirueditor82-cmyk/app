package com.studybuddy.app.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.clickable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.studybuddy.app.R
import com.studybuddy.app.ai.TestModeStore
import com.studybuddy.app.onboarding.sbTextFieldColors
import com.studybuddy.app.ui.components.CardDivider
import com.studybuddy.app.ui.components.SbCard
import com.studybuddy.app.ui.components.SbTextButton
import com.studybuddy.app.ui.components.SectionLabel
import com.studybuddy.app.ui.components.SettingsRow
import com.studybuddy.app.ui.theme.SbTheme

private enum class TestDialog { KEY, MODEL, RESULT }

/**
 * Settings → AI test mode: paste your own free Gemini key, pick any model (Gemma 4, Gemini, or
 * type a name) and try it. While a key is set, Buddy talks to Google directly with it.
 * [guarded] asks for the parent PIN first (when one is set).
 */
@Composable
fun AiTestSection(vm: SettingsViewModel, guarded: (() -> Unit) -> Unit) {
    val mode by vm.testMode.collectAsStateWithLifecycle()
    val trying by vm.testTrying.collectAsStateWithLifecycle()
    var dialog by remember { mutableStateOf<TestDialog?>(null) }
    var result by remember { mutableStateOf("") }
    val c = SbTheme.colors

    SectionLabel(stringResource(R.string.test_section))
    SbCard(Modifier.fillMaxWidth(), padding = PaddingValues(0.dp)) {
        SettingsRow(
            stringResource(R.string.test_key),
            if (mode.on) stringResource(R.string.test_key_set, mode.key.takeLast(4)) else stringResource(R.string.test_key_none),
            onClick = { guarded { dialog = TestDialog.KEY } },
        )
        CardDivider()
        SettingsRow(stringResource(R.string.test_model), TestModeStore.label(mode.model), onClick = { dialog = TestDialog.MODEL })
        if (mode.on) {
            CardDivider()
            SettingsRow(
                stringResource(R.string.test_try),
                onClick = { if (!trying) vm.tryTestModel { result = it; dialog = TestDialog.RESULT } },
                trailing = { if (trying) CircularProgressIndicator(Modifier.size(20.dp), color = c.accent, strokeWidth = 2.dp) },
            )
        }
    }
    Text(
        stringResource(R.string.test_body), style = MaterialTheme.typography.bodySmall, color = c.textMuted,
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
    )

    when (dialog) {
        TestDialog.KEY -> KeyDialog(
            hasKey = mode.on,
            onSave = { vm.setTestKey(it); dialog = null },
            onRemove = { vm.clearTestKey(); dialog = null },
            onDismiss = { dialog = null },
        )
        TestDialog.MODEL -> ModelDialog(mode.model, onSelect = { vm.setTestModel(it); dialog = null }, onDismiss = { dialog = null })
        TestDialog.RESULT -> AlertDialog(
            onDismissRequest = { dialog = null }, containerColor = c.surface,
            title = { Text(stringResource(R.string.test_try)) },
            text = { Text(result, color = c.text) },
            confirmButton = { SbTextButton(stringResource(R.string.ok), { dialog = null }) },
        )
        null -> Unit
    }
}

@Composable
private fun KeyDialog(hasKey: Boolean, onSave: (String) -> Unit, onRemove: () -> Unit, onDismiss: () -> Unit) {
    var value by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = SbTheme.colors.surface,
        title = { Text(stringResource(R.string.test_key)) },
        text = {
            Column {
                Text(stringResource(R.string.test_key_get), style = MaterialTheme.typography.bodySmall, color = SbTheme.colors.textMuted)
                OutlinedTextField(
                    value, { value = it.trim().take(200) }, singleLine = true,
                    label = { Text(stringResource(R.string.test_key_hint)) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                    colors = sbTextFieldColors(), modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
            }
        },
        confirmButton = { SbTextButton(stringResource(R.string.save), { onSave(value) }) },
        dismissButton = {
            if (hasKey) SbTextButton(stringResource(R.string.test_remove), onRemove, color = SbTheme.colors.error)
            else SbTextButton(stringResource(R.string.cancel), onDismiss)
        },
    )
}

@Composable
private fun ModelDialog(current: String, onSelect: (String) -> Unit, onDismiss: () -> Unit) {
    val known = TestModeStore.MODELS.any { it.first == current }
    var other by remember { mutableStateOf(if (known) "" else current) }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = SbTheme.colors.surface,
        title = { Text(stringResource(R.string.test_model)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                TestModeStore.MODELS.forEach { (id, label) ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onSelect(id) }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(id == current, { onSelect(id) }, colors = RadioButtonDefaults.colors(selectedColor = SbTheme.colors.accent))
                        Column {
                            Text(label, color = SbTheme.colors.text)
                            Text(id, style = MaterialTheme.typography.bodySmall, color = SbTheme.colors.textMuted)
                        }
                    }
                }
                OutlinedTextField(
                    other, { other = it.trim().lowercase().take(64) }, singleLine = true,
                    label = { Text(stringResource(R.string.test_model_other)) },
                    placeholder = { Text("gemini-2.0-flash") },
                    keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
                    colors = sbTextFieldColors(), modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
            }
        },
        confirmButton = {
            SbTextButton(stringResource(R.string.save), { if (TestModeStore.validModel(other.removePrefix("models/"))) onSelect(other) else onDismiss() })
        },
        dismissButton = { SbTextButton(stringResource(R.string.cancel), onDismiss) },
    )
}
