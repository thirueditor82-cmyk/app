package com.studybuddy.app.chat

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.studybuddy.app.R
import com.studybuddy.app.ui.components.pressScale
import com.studybuddy.app.ui.theme.Sb
import com.studybuddy.app.ui.theme.SbTheme

/**
 * The rounded white input box.
 * [expanded] = home layout (text on top, buttons below); otherwise a single row.
 */
@Composable
fun ChatInputBox(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    onSend: () -> Unit,
    onAdd: () -> Unit,
    onCamera: () -> Unit,
    onMic: () -> Unit,
    modifier: Modifier = Modifier,
    expanded: Boolean = false,
    streaming: Boolean = false,
    onStop: () -> Unit = {},
    attachmentLabel: String? = null,
    onRemoveAttachment: () -> Unit = {},
) {
    val c = SbTheme.colors
    val canSend = value.isNotBlank() || attachmentLabel != null
    Surface(
        shape = Sb.InputShape, color = c.surface, border = BorderStroke(1.dp, c.border),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
            if (attachmentLabel != null) AttachmentChip(attachmentLabel, onRemoveAttachment)
            if (expanded) {
                InputField(value, onValueChange, placeholder, Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp), minLines = 2)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RoundIcon(Icons.Outlined.Add, stringResource(R.string.add_file), onAdd)
                    RoundIcon(Icons.Outlined.PhotoCamera, stringResource(R.string.scan), onCamera)
                    RoundIcon(Icons.Outlined.Mic, stringResource(R.string.voice), onMic)
                    Spacer(Modifier.weight(1f))
                    SendButton(canSend, streaming, onSend, onStop)
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RoundIcon(Icons.Outlined.Add, stringResource(R.string.add_file), onAdd)
                    InputField(value, onValueChange, placeholder, Modifier.weight(1f).padding(horizontal = 6.dp, vertical = 10.dp), minLines = 1)
                    RoundIcon(Icons.Outlined.Mic, stringResource(R.string.voice), onMic)
                    SendButton(canSend, streaming, onSend, onStop)
                }
            }
        }
    }
}

@Composable
private fun InputField(value: String, onValueChange: (String) -> Unit, placeholder: String, modifier: Modifier, minLines: Int) {
    val c = SbTheme.colors
    BasicTextField(
        value = value, onValueChange = onValueChange,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.text),
        cursorBrush = SolidColor(c.accent),
        minLines = minLines, maxLines = 6,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        modifier = modifier,
        decorationBox = { inner ->
            Box {
                if (value.isEmpty()) Text(placeholder, style = MaterialTheme.typography.bodyLarge, color = c.textMuted)
                inner()
            }
        },
    )
}

@Composable
private fun RoundIcon(icon: ImageVector, description: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(Sb.MinTouch)) {
        Icon(icon, description, tint = SbTheme.colors.textMuted, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun SendButton(enabled: Boolean, streaming: Boolean, onSend: () -> Unit, onStop: () -> Unit) {
    val c = SbTheme.colors
    val active = enabled || streaming
    val bg by animateColorAsState(if (active) c.accent else c.divider, label = "sendBg")
    val interaction = remember { MutableInteractionSource() }
    Surface(
        onClick = { if (streaming) onStop() else if (enabled) onSend() },
        shape = CircleShape, color = bg, interactionSource = interaction,
        modifier = Modifier.padding(4.dp).size(40.dp).pressScale(interaction),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                if (streaming) Icons.Outlined.Stop else Icons.Outlined.ArrowUpward,
                stringResource(if (streaming) R.string.stop else R.string.send),
                tint = if (active) c.onAccent else c.textMuted, modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun AttachmentChip(label: String, onRemove: () -> Unit) {
    val c = SbTheme.colors
    Surface(shape = Sb.PillShape, color = c.accentTint, modifier = Modifier.padding(6.dp)) {
        Row(Modifier.padding(start = 12.dp, end = 4.dp).heightIn(min = 36.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.AttachFile, null, tint = c.accentDark, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                label, style = MaterialTheme.typography.labelMedium, color = c.accentDark,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 200.dp),
            )
            IconButton(onClick = onRemove, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Outlined.Close, stringResource(R.string.remove), tint = c.accentDark, modifier = Modifier.size(16.dp))
            }
        }
    }
}
