package com.studybuddy.app.chat

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.studybuddy.app.R
import com.studybuddy.app.ai.Attachment
import com.studybuddy.app.camera.CameraCaptureDialog
import com.studybuddy.app.core.data.db.MessageEntity
import com.studybuddy.app.core.util.Dates
import com.studybuddy.app.core.util.Images
import com.studybuddy.app.focusguard.FocusStatus
import com.studybuddy.app.navigation.Navigator
import com.studybuddy.app.navigation.Routes
import com.studybuddy.app.ui.components.ErrorCard
import com.studybuddy.app.ui.components.LogoTile
import com.studybuddy.app.ui.components.MarkdownText
import com.studybuddy.app.ui.components.OnResume
import com.studybuddy.app.ui.components.PillChip
import com.studybuddy.app.ui.components.SbCard
import com.studybuddy.app.ui.components.StatusPill
import com.studybuddy.app.ui.components.TypingDots
import com.studybuddy.app.ui.theme.Sb
import com.studybuddy.app.ui.theme.SbTheme
import kotlinx.coroutines.launch
import java.time.LocalTime

/** Home (new chat) and Chat with Buddy share this screen: the chat is the heart of the app. */
@Composable
fun ChatScreen(navigator: Navigator, vm: ChatViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val drawer = rememberDrawerState(DrawerValue.Closed)

    val messages by vm.messages.collectAsStateWithLifecycle()
    val title by vm.title.collectAsStateWithLifecycle()
    val reply by vm.reply.collectAsStateWithLifecycle()
    val name by vm.userName.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    val query by vm.searchQuery.collectAsStateWithLifecycle()
    val currentId by vm.currentId.collectAsStateWithLifecycle()
    val focus by vm.focusStatus.collectAsStateWithLifecycle()

    var showCamera by remember { mutableStateOf(false) }
    val isHome = currentId == null && messages.isEmpty() && reply.streamingText == null && !reply.thinking

    OnResume { vm.refreshFocusStatus() }

    val voice = rememberVoiceInput { spoken -> vm.input = (vm.input.trim() + " " + spoken).trim() }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val att = Images.loadAttachment(context, uri)
            if (att == null) Toast.makeText(context, R.string.file_not_supported, Toast.LENGTH_SHORT).show()
            else vm.attachment = att
        }
    }
    val pickFile = { picker.launch(arrayOf("image/*", "application/pdf")) }

    BackHandler(enabled = drawer.isOpen) { scope.launch { drawer.close() } }
    BackHandler(enabled = !drawer.isOpen && !isHome) { vm.newChat() }

    ModalNavigationDrawer(
        drawerState = drawer,
        drawerContent = {
            HistoryDrawer(
                conversations = history, query = query, onQuery = { vm.searchQuery.value = it },
                currentId = currentId,
                onNewChat = { vm.newChat(); scope.launch { drawer.close() } },
                onOpen = { vm.open(it); scope.launch { drawer.close() } },
                onDelete = vm::delete,
                onNavigate = { route -> scope.launch { drawer.close() }; navigator.open(route) },
            )
        },
    ) {
        Column(
            Modifier.fillMaxSize().background(SbTheme.colors.background)
                .statusBarsPadding().navigationBarsPadding().imePadding(),
        ) {
            // Top bar: menu · logo/title · new chat
            Row(Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { scope.launch { drawer.open() } }) {
                    Icon(Icons.Outlined.Menu, stringResource(R.string.chat_history), tint = SbTheme.colors.text)
                }
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    val chatTitle = title
                    if (isHome || chatTitle == null) {
                        LogoTile(26.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge, color = SbTheme.colors.text)
                    } else {
                        Text(
                            chatTitle, style = MaterialTheme.typography.titleMedium, color = SbTheme.colors.text,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                IconButton(onClick = vm::newChat) {
                    Icon(Icons.Outlined.EditNote, stringResource(R.string.new_chat), tint = SbTheme.colors.text)
                }
            }

            if (isHome) {
                HomeContent(name, focus, onFocusClick = { navigator.open(Routes.FOCUS) }, onSuggestion = { vm.input = it }, modifier = Modifier.weight(1f))
            } else {
                MessageList(messages, reply, onRetry = vm::retry, modifier = Modifier.weight(1f))
                if (!reply.thinking && reply.streamingText == null) {
                    QuickActions(onAction = { vm.send(it) })
                }
            }

            ChatInputBox(
                value = vm.input, onValueChange = { vm.input = it },
                placeholder = stringResource(if (isHome) R.string.ask_placeholder else R.string.reply_placeholder),
                onSend = { vm.send() }, onAdd = pickFile, onCamera = { showCamera = true }, onMic = voice,
                expanded = isHome,
                streaming = reply.thinking || reply.streamingText != null, onStop = vm::stop,
                attachmentLabel = vm.attachment?.label, onRemoveAttachment = { vm.attachment = null },
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
    }

    if (showCamera) {
        CameraCaptureDialog(
            onCaptured = { vm.attachment = Attachment.Image(it, context.getString(R.string.photo)) },
            onDismiss = { showCamera = false },
        )
    }
}

@Composable
private fun HomeContent(
    name: String,
    focus: FocusStatus?,
    onFocusClick: () -> Unit,
    onSuggestion: (String) -> Unit,
    modifier: Modifier,
) {
    val hour = LocalTime.now().hour
    val greetingRes = when { hour < 12 -> R.string.good_morning; hour < 17 -> R.string.good_afternoon; else -> R.string.good_evening }
    Column(modifier.fillMaxWidth().padding(horizontal = Sb.ScreenPadding)) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            StatusPill(focusPillText(focus), Icons.Outlined.Shield, onFocusClick)
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
        ) {
            LogoTile(120.dp, tile = false)
            Spacer(Modifier.height(20.dp))
            Text(
                if (name.isBlank()) stringResource(greetingRes) else stringResource(greetingRes) + ", " + name,
                style = MaterialTheme.typography.displaySmall, color = SbTheme.colors.text, textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.what_to_study), style = MaterialTheme.typography.bodyLarge,
                color = SbTheme.colors.textMuted, textAlign = TextAlign.Center,
            )
        }
        val suggestions = listOf(
            R.string.sugg_explain_title to R.string.sugg_explain_example,
            R.string.sugg_quiz_title to R.string.sugg_quiz_example,
            R.string.sugg_summarise_title to R.string.sugg_summarise_example,
            R.string.sugg_plan_title to R.string.sugg_plan_example,
        )
        suggestions.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (t, e) ->
                    val example = stringResource(e)
                    SbCard(
                        onClick = { onSuggestion(example) }, modifier = Modifier.weight(1f),
                        padding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    ) {
                        Text(stringResource(t), style = MaterialTheme.typography.titleSmall, color = SbTheme.colors.text)
                        Text(
                            example, style = MaterialTheme.typography.bodySmall, color = SbTheme.colors.textMuted,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun focusPillText(focus: FocusStatus?): String = when {
    focus == null || !focus.enabled -> stringResource(R.string.focus_pill_off)
    focus.needsPermission -> stringResource(R.string.focus_pill_permission)
    focus.minutesLeft != null -> stringResource(R.string.focus_pill_left, Dates.minutesLabel(focus.minutesLeft))
    else -> stringResource(R.string.focus_pill_on)
}

@Composable
private fun MessageList(messages: List<MessageEntity>, reply: ReplyState, onRetry: () -> Unit, modifier: Modifier) {
    val listState = rememberLazyListState()
    val extra = (if (reply.thinking || reply.streamingText != null) 1 else 0) + (if (reply.error != null) 1 else 0)
    val total = messages.size + extra
    LaunchedEffect(total, reply.streamingText?.length) {
        if (total > 0) listState.scrollToItem(total - 1, scrollOffset = Int.MAX_VALUE / 2)
    }
    LazyColumn(
        modifier.fillMaxWidth(), state = listState,
        contentPadding = PaddingValues(horizontal = Sb.ScreenPadding, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        items(messages, key = { it.id }) { m ->
            if (m.role == ChatRepository.ROLE_USER) UserBubble(m.text, m.attachmentLabel) else BuddyMessage(m.text, showCopy = true)
        }
        if (reply.thinking) item(key = "thinking") { BuddyRow { TypingDots(Modifier.padding(top = 4.dp)) } }
        reply.streamingText?.let { text -> item(key = "streaming") { BuddyMessage(text, showCopy = false) } }
        reply.error?.let { err ->
            item(key = "error") { ErrorCard(err, onRetry = if (reply.canRetry) onRetry else null) }
        }
    }
}

@Composable
private fun UserBubble(text: String, attachmentLabel: String?) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        Column(
            Modifier.widthIn(max = 300.dp)
                .background(SbTheme.colors.userBubble, RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp))
                .padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            if (attachmentLabel != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.AttachFile, null, tint = SbTheme.colors.textMuted, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(attachmentLabel, style = MaterialTheme.typography.labelMedium, color = SbTheme.colors.textMuted)
                }
            }
            Text(text, style = MaterialTheme.typography.bodyLarge, color = SbTheme.colors.text)
        }
    }
}

@Composable
private fun BuddyRow(content: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth()) {
        LogoTile(26.dp, Modifier.padding(top = 2.dp))
        Spacer(Modifier.width(12.dp))
        Box(Modifier.weight(1f)) { content() }
    }
}

/** Buddy's replies: no bubble, just text on the background beside the book avatar. */
@Composable
private fun BuddyMessage(text: String, showCopy: Boolean) {
    val clipboard = LocalClipboardManager.current
    BuddyRow {
        Column {
            MarkdownText(text)
            if (showCopy) {
                IconButton(onClick = { clipboard.setText(AnnotatedString(text)) }, modifier = Modifier.size(Sb.MinTouch)) {
                    Icon(Icons.Outlined.ContentCopy, stringResource(R.string.copy), tint = SbTheme.colors.textMuted, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
private fun QuickActions(onAction: (String) -> Unit) {
    val actions = listOf(R.string.chip_hint, R.string.chip_simpler, R.string.chip_example, R.string.chip_quiz)
    LazyRow(
        contentPadding = PaddingValues(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
    ) {
        items(actions) { res ->
            val label = stringResource(res)
            PillChip(label, onClick = { onAction(label) })
        }
    }
}
