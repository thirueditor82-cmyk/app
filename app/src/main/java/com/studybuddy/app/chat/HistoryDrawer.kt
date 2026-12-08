package com.studybuddy.app.chat

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Construction
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.studybuddy.app.R
import com.studybuddy.app.core.data.db.ConversationEntity
import com.studybuddy.app.core.util.Dates
import com.studybuddy.app.navigation.Routes
import com.studybuddy.app.onboarding.sbTextFieldColors
import com.studybuddy.app.ui.components.CardDivider
import com.studybuddy.app.ui.components.PrimaryButton
import com.studybuddy.app.ui.components.SbTextButton
import com.studybuddy.app.ui.components.SettingsRow
import com.studybuddy.app.ui.theme.Sb
import com.studybuddy.app.ui.theme.SbTheme
import java.time.LocalDate

/** Slide-in chat history: search, New chat, chats grouped by day, and links to the rest of the app. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HistoryDrawer(
    conversations: List<ConversationEntity>,
    query: String,
    onQuery: (String) -> Unit,
    currentId: Long?,
    onNewChat: () -> Unit,
    onOpen: (Long) -> Unit,
    onDelete: (Long) -> Unit,
    onNavigate: (String) -> Unit,
) {
    val c = SbTheme.colors
    var toDelete by remember { mutableStateOf<ConversationEntity?>(null) }
    val today = LocalDate.now()
    val groups = remember(conversations) {
        conversations.groupBy {
            when (Dates.toLocalDate(it.updatedAt)) {
                today -> 0
                today.minusDays(1) -> 1
                else -> 2
            }
        }.toSortedMap()
    }

    ModalDrawerSheet(drawerContainerColor = c.background, modifier = Modifier.width(310.dp)) {
        Column(Modifier.fillMaxHeight().systemBarsPadding().padding(horizontal = 16.dp)) {
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = query, onValueChange = onQuery, singleLine = true,
                placeholder = { Text(stringResource(R.string.search_chats)) },
                leadingIcon = { Icon(Icons.Outlined.Search, null) },
                shape = Sb.PillShape, colors = sbTextFieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
            PrimaryButton(stringResource(R.string.new_chat), onNewChat, Modifier.fillMaxWidth(), icon = Icons.Outlined.EditNote)
            Spacer(Modifier.height(8.dp))
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(vertical = 8.dp)) {
                if (conversations.isEmpty()) {
                    item {
                        Text(
                            stringResource(if (query.isBlank()) R.string.no_chats_yet else R.string.no_results),
                            style = MaterialTheme.typography.bodyMedium, color = c.textMuted,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }
                groups.forEach { (group, convs) ->
                    item(key = "header$group") {
                        Text(
                            stringResource(
                                when (group) { 0 -> R.string.today; 1 -> R.string.yesterday; else -> R.string.earlier },
                            ).uppercase(),
                            style = MaterialTheme.typography.labelSmall, color = c.textMuted,
                            modifier = Modifier.padding(start = 12.dp, top = 16.dp, bottom = 4.dp),
                        )
                    }
                    items(convs, key = { it.id }) { conv ->
                        val selected = conv.id == currentId
                        Text(
                            conv.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodyMedium, color = c.text,
                            modifier = Modifier.fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .combinedClickable(onClick = { onOpen(conv.id) }, onLongClick = { toDelete = conv })
                                .background(if (selected) c.accentTint else androidx.compose.ui.graphics.Color.Transparent)
                                .heightIn(min = Sb.MinTouch)
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            fontWeight = if (selected) androidx.compose.ui.text.font.FontWeight.SemiBold else null,
                        )
                    }
                }
            }
            CardDivider()
            SettingsRow(stringResource(R.string.study_tools), icon = Icons.Outlined.Construction, onClick = { onNavigate(Routes.TOOLS) }, trailing = {})
            SettingsRow(stringResource(R.string.focus_guard), icon = Icons.Outlined.Shield, onClick = { onNavigate(Routes.FOCUS) }, trailing = {})
            SettingsRow(stringResource(R.string.reports), icon = Icons.Outlined.BarChart, onClick = { onNavigate(Routes.REPORTS) }, trailing = {})
            SettingsRow(stringResource(R.string.settings), icon = Icons.Outlined.Settings, onClick = { onNavigate(Routes.SETTINGS) }, trailing = {})
            Spacer(Modifier.height(8.dp))
        }
    }

    toDelete?.let { conv ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text(stringResource(R.string.delete_chat_title)) },
            text = { Text(conv.title) },
            confirmButton = { SbTextButton(stringResource(R.string.delete), { onDelete(conv.id); toDelete = null }, color = c.error) },
            dismissButton = { SbTextButton(stringResource(R.string.cancel), { toDelete = null }) },
            containerColor = c.surface,
        )
    }
}
