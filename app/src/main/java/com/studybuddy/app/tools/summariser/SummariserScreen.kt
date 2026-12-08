package com.studybuddy.app.tools.summariser

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Style
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.studybuddy.app.R
import com.studybuddy.app.ai.Attachment
import com.studybuddy.app.camera.CameraCaptureDialog
import com.studybuddy.app.core.util.Images
import com.studybuddy.app.navigation.Navigator
import com.studybuddy.app.navigation.Routes
import com.studybuddy.app.tools.AiOutput
import com.studybuddy.app.tools.AiToolViewModel
import com.studybuddy.app.tools.NotesHandoff
import com.studybuddy.app.tools.ToolScaffold
import com.studybuddy.app.tools.ToolTextField
import com.studybuddy.app.ui.components.PillChip
import com.studybuddy.app.ui.components.PrimaryButton
import com.studybuddy.app.ui.components.SecondaryButton
import kotlinx.coroutines.launch

/** Paste text, pick a PDF or photograph a page → short summary + key points. */
@Composable
fun SummariserScreen(navigator: Navigator, vm: AiToolViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by vm.state.collectAsStateWithLifecycle()
    var text by rememberSaveable { mutableStateOf("") }
    var file by remember { mutableStateOf<Attachment?>(null) }
    var showCamera by remember { mutableStateOf(false) }
    val pdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val att = Images.loadAttachment(context, uri)
            if (att == null) Toast.makeText(context, R.string.file_not_supported, Toast.LENGTH_SHORT).show() else file = att
        }
    }

    val prompt = "Summarise the study material below for a learner. Use exactly this Markdown layout:\n" +
        "## Summary\n(3 to 5 short sentences in simple words)\n## Key points\n(5 to 8 bullet points with the **key words** in bold)\n" +
        "## Remember\n(one memory trick or analogy)\n\n"

    ToolScaffold(stringResource(R.string.tool_summariser), navigator::back) {
        ToolTextField(text, { text = it }, stringResource(R.string.paste_text), minLines = 5)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PillChip(stringResource(R.string.pick_pdf), { pdfPicker.launch(arrayOf("application/pdf", "image/*")) }, icon = Icons.Outlined.PictureAsPdf)
            PillChip(stringResource(R.string.scan_page), { showCamera = true }, icon = Icons.Outlined.PhotoCamera)
        }
        file?.let { PillChip(it.label + "  ✕", { file = null }, selected = true) }
        PrimaryButton(
            stringResource(R.string.summarise),
            onClick = {
                val material = if (text.isBlank()) "The material is in the attached file." else "Material:\n$text"
                vm.run(prompt + material, file)
            },
            enabled = (text.isNotBlank() || file != null) && !state.loading,
            modifier = Modifier.fillMaxWidth(),
        )
        AiOutput(state, onRetry = vm::retry)
        if (state.output.isNotEmpty() && !state.loading) {
            SecondaryButton(
                stringResource(R.string.make_flashcards_from_this),
                onClick = {
                    NotesHandoff.put(if (text.isNotBlank()) text else state.output)
                    navigator.open(Routes.flashcards(fromNotes = true))
                },
                icon = Icons.Outlined.Style, modifier = Modifier.fillMaxWidth(),
            )
        }
    }
    if (showCamera) {
        CameraCaptureDialog(
            onCaptured = { file = Attachment.Image(it, context.getString(R.string.photo)) },
            onDismiss = { showCamera = false },
        )
    }
}
