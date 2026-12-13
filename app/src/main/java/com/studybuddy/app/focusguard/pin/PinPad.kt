package com.studybuddy.app.focusguard.pin

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.studybuddy.app.R
import com.studybuddy.app.ui.components.SbTextButton
import com.studybuddy.app.ui.theme.SbTheme
import kotlinx.coroutines.launch

/** Four dots + a big number pad. Calls [onComplete] when 4 digits are entered. */
@Composable
fun PinPad(title: String, error: String?, onComplete: (String) -> Unit, modifier: Modifier = Modifier) {
    val c = SbTheme.colors
    var pin by remember { mutableStateOf("") }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = c.text, textAlign = TextAlign.Center)
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            repeat(4) { i ->
                Box(
                    Modifier.size(14.dp).clip(CircleShape)
                        .background(if (i < pin.length) c.accent else c.surface)
                        .border(1.5.dp, c.accent, CircleShape),
                )
            }
        }
        Text(
            error ?: " ", style = MaterialTheme.typography.bodySmall, color = c.error,
            modifier = Modifier.padding(top = 8.dp),
        )
        Spacer(Modifier.height(8.dp))
        val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "", "0", "⌫")
        keys.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                row.forEach { key ->
                    if (key.isEmpty()) Spacer(Modifier.size(64.dp))
                    else Surface(
                        onClick = {
                            if (key == "⌫") pin = pin.dropLast(1)
                            else if (pin.length < 4) {
                                pin += key
                                if (pin.length == 4) { val entered = pin; pin = ""; onComplete(entered) }
                            }
                        },
                        shape = CircleShape, color = c.surface,
                        modifier = Modifier.size(64.dp).border(1.dp, c.border, CircleShape),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (key == "⌫") Icon(Icons.AutoMirrored.Outlined.Backspace, stringResource(R.string.delete), tint = c.text)
                            else Text(key, style = MaterialTheme.typography.headlineSmall, color = c.text)
                        }
                    }
                }
            }
        }
    }
}

/** Asks for the parent PIN. [verify] returns true when correct. */
@Composable
fun PinDialog(title: String, verify: suspend (String) -> Boolean, onSuccess: () -> Unit, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var error by remember { mutableStateOf<String?>(null) }
    val wrong = stringResource(R.string.wrong_pin)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SbTheme.colors.background,
        text = {
            PinPad(title, error, onComplete = { pin ->
                scope.launch { if (verify(pin)) onSuccess() else error = wrong }
            })
        },
        confirmButton = {},
        dismissButton = { SbTextButton(stringResource(R.string.cancel), onDismiss) },
    )
}

/** Creates a new PIN: enter it, then enter it again to confirm. Calls [onSet] when both match. */
@Composable
fun NewPinPad(onSet: (String) -> Unit, modifier: Modifier = Modifier) {
    var first by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val mismatch = stringResource(R.string.pins_dont_match)
    PinPad(
        stringResource(if (first == null) R.string.choose_pin else R.string.confirm_pin), error,
        onComplete = { pin ->
            val f = first
            when {
                f == null -> { first = pin; error = null }
                f == pin -> onSet(pin)
                else -> { first = null; error = mismatch }
            }
        },
        modifier = modifier,
    )
}

/** Creates a new PIN in a dialog. */
@Composable
fun SetPinDialog(onSet: (String) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SbTheme.colors.background,
        text = { NewPinPad(onSet) },
        confirmButton = {},
        dismissButton = { SbTextButton(stringResource(R.string.cancel), onDismiss) },
    )
}
