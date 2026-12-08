package com.studybuddy.app.tools.problemsolver

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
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
import com.studybuddy.app.tools.AiOutput
import com.studybuddy.app.tools.AiToolViewModel
import com.studybuddy.app.tools.ToolScaffold
import com.studybuddy.app.tools.ToolTextField
import com.studybuddy.app.ui.components.PillChip
import com.studybuddy.app.ui.components.PrimaryButton
import com.studybuddy.app.ui.components.SecondaryButton
import kotlinx.coroutines.launch

/** Type or photograph a problem; Buddy solves it with every step shown (or gives hints). */
@Composable
fun ProblemSolverScreen(navigator: Navigator, vm: AiToolViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by vm.state.collectAsStateWithLifecycle()
    var problem by rememberSaveable { mutableStateOf("") }
    var hintsOnly by rememberSaveable { mutableStateOf(false) }
    var hintsSoFar by rememberSaveable { mutableStateOf("") }
    var photo by remember { mutableStateOf<Bitmap?>(null) }
    var showCamera by remember { mutableStateOf(false) }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch { photo = Images.loadBitmap(context, uri) }
    }

    fun problemText() = if (problem.isBlank()) "The problem is in the attached photo." else "Problem: $problem" +
        if (photo != null) "\n(There is also a photo of the problem attached.)" else ""

    fun solve(hints: Boolean, previous: String? = null) {
        val prompt = when {
            !hints -> "Solve this problem step by step. Number every step and explain it briefly in simple words. " +
                "Put the final answer in bold on its own line. Finish with one quick question to check I understood.\n\n" + problemText()
            previous == null -> "I want to try this problem myself. Give me ONLY the first hint (one or two sentences), " +
                "not the answer.\n\n" + problemText()
            else -> "I'm still working on this problem. Here are the hints you already gave me:\n$previous\n\n" +
                "Give me ONLY the next hint, a little more specific, still without the final answer.\n\n" + problemText()
        }
        vm.run(prompt, photo?.let { Attachment.Image(it) })
    }

    ToolScaffold(stringResource(R.string.tool_problem), navigator::back) {
        ToolTextField(problem, { problem = it }, stringResource(R.string.type_problem), minLines = 3)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PillChip(stringResource(R.string.take_photo), { showCamera = true }, icon = Icons.Outlined.PhotoCamera)
            PillChip(stringResource(R.string.from_gallery), { gallery.launch("image/*") }, icon = Icons.Outlined.Image)
        }
        photo?.let {
            Image(
                it.asImageBitmap(), stringResource(R.string.photo), contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp).clip(RoundedCornerShape(16.dp)),
            )
            PillChip(stringResource(R.string.remove_photo), { photo = null })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PillChip(stringResource(R.string.full_solution), { hintsOnly = false }, selected = !hintsOnly)
            PillChip(stringResource(R.string.hints_only), { hintsOnly = true }, selected = hintsOnly)
        }
        PrimaryButton(
            stringResource(if (hintsOnly) R.string.give_hint else R.string.solve_it),
            onClick = { hintsSoFar = ""; solve(hintsOnly) },
            enabled = (problem.isNotBlank() || photo != null) && !state.loading,
            modifier = Modifier.fillMaxWidth(),
        )
        AiOutput(state, onRetry = vm::retry)
        if (hintsOnly && state.output.isNotEmpty() && !state.loading) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton(stringResource(R.string.another_hint), {
                    hintsSoFar = (hintsSoFar + "\n- " + state.output).trim()
                    solve(true, hintsSoFar)
                }, Modifier.weight(1f))
                SecondaryButton(stringResource(R.string.show_solution), { hintsOnly = false; solve(false) }, Modifier.weight(1f))
            }
        }
    }

    if (showCamera) CameraCaptureDialog(onCaptured = { photo = it }, onDismiss = { showCamera = false })
}
