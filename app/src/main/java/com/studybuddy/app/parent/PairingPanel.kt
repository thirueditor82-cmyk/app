package com.studybuddy.app.parent

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.studybuddy.app.R
import com.studybuddy.app.ui.components.SbCard
import com.studybuddy.app.ui.components.SbTextButton
import com.studybuddy.app.ui.components.SecondaryButton
import com.studybuddy.app.ui.theme.SbTheme

/** Where parents download the Study Buddy Parent app (always the newest build). */
const val PARENT_APP_URL = "https://github.com/thirueditor82-cmyk/app/releases/latest/download/parent-debug.apk"

/**
 * The 6-digit code for a parent to type into the Parent app, with a button to send them the
 * app. Calls [onPaired] once a new parent has paired.
 */
@Composable
fun PairingPanel(
    studentName: String,
    onPaired: () -> Unit,
    alreadyPaired: Int = 0,
    vm: PairingViewModel = hiltViewModel(),
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(Unit) { vm.run(studentName, alreadyPaired) }
    LaunchedEffect(ui.paired) { if (ui.paired) onPaired() }

    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (!ui.available) {
            Text(
                stringResource(R.string.pair_unavailable), style = MaterialTheme.typography.bodyMedium,
                color = SbTheme.colors.textMuted, textAlign = TextAlign.Center,
            )
            return@Column
        }
        SbCard(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.pair_code_label), style = MaterialTheme.typography.labelLarge, color = SbTheme.colors.textMuted)
                Spacer(Modifier.height(8.dp))
                val code = ui.code
                when {
                    ui.paired -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.CheckCircle, null, tint = SbTheme.colors.accent)
                        Text(stringResource(R.string.pair_done), style = MaterialTheme.typography.titleMedium, color = SbTheme.colors.text)
                    }
                    code == null -> CircularProgressIndicator(Modifier.size(40.dp), color = SbTheme.colors.accent)
                    else -> Text(
                        code.chunked(3).joinToString(" "),
                        fontSize = 44.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace,
                        color = SbTheme.colors.text, letterSpacing = 4.sp,
                        modifier = Modifier.semantics { contentDescription = code.toList().joinToString(" ") },
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(if (ui.offline) R.string.pair_offline else R.string.pair_waiting),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (ui.offline) SbTheme.colors.error else SbTheme.colors.textMuted,
                    textAlign = TextAlign.Center,
                )
                if (code != null && !ui.paired) SbTextButton(stringResource(R.string.pair_new_code), vm::newCode)
            }
        }
        Spacer(Modifier.height(16.dp))
        SecondaryButton(
            stringResource(R.string.pair_send_app),
            onClick = {
                val text = context.getString(R.string.pair_share_text, ui.code ?: "", PARENT_APP_URL)
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
                context.startActivity(Intent.createChooser(send, null))
            },
            icon = Icons.Outlined.Share,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
