package com.studybuddy.parent.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FamilyRestroom
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.studybuddy.parent.R
import com.studybuddy.parent.alerts.LimitAlert
import com.studybuddy.parent.children.Child

private val Sage = Color(0xFF2F6B57)
private val SageTint = Color(0xFFE6EFEA)
private val Cream = Color(0xFFFAF9F5)
private val Muted = Color(0xFF6B6B66)

/** Study Buddy's colours: sage green on cream. */
@Composable
fun ParentTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Sage, onPrimary = Color.White, background = Cream, surface = Color.White,
            primaryContainer = SageTint, onPrimaryContainer = Sage,
        ),
        content = content,
    )
}

@Composable
fun ParentApp(vm: ParentViewModel) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    var adding by rememberSaveable { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().background(Cream).systemBarsPadding().imePadding()) {
        when {
            !ui.configured -> Centered { Text(stringResource(R.string.not_configured), textAlign = TextAlign.Center, color = Muted) }
            ui.children == null -> Centered { CircularProgressIndicator(color = Sage) }
            ui.children.isNullOrEmpty() || adding -> AddChildScreen(
                ui = ui,
                canGoBack = !ui.children.isNullOrEmpty(),
                onPair = vm::pair,
                onBack = { adding = false; vm.clearPairMessage() },
            )
            else -> HomeScreen(ui, onAdd = { adding = true }, onRemove = vm::remove)
        }
    }
    // Close the "add a child" screen once pairing worked.
    LaunchedEffect(ui.justPaired) { if (ui.justPaired != null) adding = false }
    ui.justPaired?.let { name ->
        AlertDialog(
            onDismissRequest = vm::clearPairMessage,
            title = { Text(stringResource(R.string.paired_title)) },
            text = { Text(stringResource(R.string.paired_body, name.ifBlank { stringResource(R.string.your_child) })) },
            confirmButton = { TextButton(vm::clearPairMessage) { Text(stringResource(R.string.ok)) } },
        )
    }
}

@Composable
private fun Centered(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) { content() }
}

@Composable
private fun RoundIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, size: Int = 72) {
    Box(Modifier.size(size.dp).clip(CircleShape).background(SageTint), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = Sage, modifier = Modifier.size((size / 2).dp))
    }
}

/** Type the 6-digit code shown on the student's phone. */
@Composable
private fun AddChildScreen(ui: ParentUi, canGoBack: Boolean, onPair: (String) -> Unit, onBack: () -> Unit) {
    var code by rememberSaveable { mutableStateOf("") }
    val ready = code.length == 6 && !ui.pairing
    Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(32.dp))
        RoundIcon(Icons.Outlined.FamilyRestroom)
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.add_title), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.add_body), color = Muted, textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        OutlinedTextField(
            value = code,
            onValueChange = { v -> code = v.filter(Char::isDigit).take(6) },
            label = { Text(stringResource(R.string.code_label)) },
            singleLine = true,
            textStyle = MaterialTheme.typography.headlineMedium.copy(fontFamily = FontFamily.Monospace, letterSpacing = 6.sp, textAlign = TextAlign.Center),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (ready) onPair(code) }),
            modifier = Modifier.fillMaxWidth(),
        )
        ui.pairMessage?.let { msg ->
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(
                    when (msg) {
                        PairMessage.WRONG_CODE -> R.string.wrong_code
                        PairMessage.TOO_MANY_TRIES -> R.string.too_many_tries
                        PairMessage.OFFLINE -> R.string.offline
                    },
                ),
                color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.height(16.dp))
        Button(onClick = { onPair(code) }, enabled = ready, modifier = Modifier.fillMaxWidth().height(52.dp)) {
            if (ui.pairing) CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
            else Text(stringResource(R.string.pair))
        }
        if (canGoBack) TextButton(onBack) { Text(stringResource(R.string.cancel)) }
        Spacer(Modifier.height(24.dp))
        Text(stringResource(R.string.privacy_note), color = Muted, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
    }
}

/** Paired children and the latest "limit reached" alerts. */
@Composable
private fun HomeScreen(ui: ParentUi, onAdd: () -> Unit, onRemove: (Child) -> Unit) {
    var removing by remember { mutableStateOf<Child?>(null) }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineSmall)
            if (ui.offline) Text(stringResource(R.string.offline), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.children), style = MaterialTheme.typography.titleMedium)
        }
        items(ui.children.orEmpty(), key = { it.id }) { child ->
            Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(20.dp)) {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    RoundIcon(Icons.Outlined.Person, 40)
                    Spacer(Modifier.width(12.dp))
                    Text(child.name.ifBlank { stringResource(R.string.your_child) }, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    TextButton({ removing = child }) { Text(stringResource(R.string.remove), color = Muted) }
                }
            }
        }
        item {
            OutlinedButton(onClick = onAdd, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.add_another)) }
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.alerts), style = MaterialTheme.typography.titleMedium)
        }
        if (ui.alerts.isEmpty()) {
            item { Text(stringResource(R.string.no_alerts), color = Muted) }
        }
        items(ui.alerts, key = { it.id }) { AlertRow(it) }
        item { Spacer(Modifier.height(24.dp)) }
    }
    removing?.let { child ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text(stringResource(R.string.remove)) },
            text = { Text(stringResource(R.string.remove_confirm, child.name.ifBlank { stringResource(R.string.your_child) })) },
            confirmButton = { TextButton({ onRemove(child); removing = null }) { Text(stringResource(R.string.remove), color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton({ removing = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun AlertRow(a: LimitAlert) {
    Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(20.dp)) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundIcon(Icons.Outlined.NotificationsActive, 40)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.alert_title, a.studentName.ifBlank { stringResource(R.string.your_child) }),
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(stringResource(R.string.alert_text, a.appLabel, a.limitMinutes), color = Muted)
                Text(a.day, color = Muted, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
