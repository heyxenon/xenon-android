package dev.xenon.chat

import androidx.annotation.DrawableRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.xenon.Page
import dev.xenon.design.Look.Space
import dev.xenon.design.Mark
import dev.xenon.shared.R

@Composable
fun ChatDrawer(
    chats: Chats,
    openChat: (String?) -> Unit,
    version: String,
    open: (Page) -> Unit,
    rename: (Chat) -> Unit,
    delete: (Chat) -> Unit
) {
    ModalDrawerSheet {
        Column(Modifier.padding(horizontal = Space.m)) {
            Row(
                Modifier.padding(Space.l),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.s)
            ) {
                Mark(24.dp)
                Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge)
            }
            FilledTonalButton(onClick = { openChat(null) }, Modifier.fillMaxWidth()) {
                Icon(painterResource(R.drawable.icon_add), null, Modifier.size(18.dp))
                Text(stringResource(R.string.chat_new), Modifier.padding(start = Space.s))
            }
            Text(
                stringResource(R.string.chat_list),
                Modifier.padding(start = Space.l, top = Space.l, bottom = Space.xs).semantics {
                    heading()
                },
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            LazyColumn(Modifier.weight(1f)) {
                items(chats.list, key = { it.id }) { chat ->
                    ChatRow(
                        chat,
                        chat.id == chats.open,
                        chats.isRunning(chat.id),
                        { rename(chat) },
                        { delete(chat) }
                    ) { openChat(chat.id) }
                }
                if (chats.listed && chats.list.isEmpty()) {
                    item {
                        Text(
                            stringResource(R.string.chat_none),
                            Modifier.padding(Space.l),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            // The settings stay at the bottom, however many chats scroll above them.
            HorizontalDivider(Modifier.padding(vertical = Space.s))
            PageItem(R.drawable.icon_devices, stringResource(R.string.devices_title)) {
                open(Page.Devices)
            }
            PageItem(R.drawable.icon_model, stringResource(R.string.model_label)) {
                open(Page.Model)
            }
            PageItem(R.drawable.icon_permissions, stringResource(R.string.permissions_title)) {
                open(Page.Permissions)
            }
            PageItem(R.drawable.icon_plugins, stringResource(R.string.plugins_title)) {
                open(Page.Plugins)
            }
            PageItem(R.drawable.icon_settings, stringResource(R.string.general_title)) {
                open(Page.General)
            }
            Text(
                version,
                Modifier.padding(start = Space.l, top = Space.xs, bottom = Space.l),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun PageItem(@DrawableRes icon: Int, title: String, onClick: () -> Unit) {
    NavigationDrawerItem(
        label = { Text(title) },
        selected = false,
        onClick = onClick,
        icon = { Icon(painterResource(icon), null) }
    )
}

// Drawn like a NavigationDrawerItem, which has no long press.
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatRow(
    chat: Chat,
    open: Boolean,
    running: Boolean,
    rename: () -> Unit,
    delete: () -> Unit,
    onClick: () -> Unit
) {
    var menu by remember { mutableStateOf(false) }
    val working = stringResource(R.string.chat_working)
    val colors = MaterialTheme.colorScheme
    Box {
        Row(
            Modifier.fillMaxWidth().height(56.dp).clip(CircleShape)
                .background(if (open) colors.secondaryContainer else Color.Transparent)
                .combinedClickable(
                    onLongClickLabel = stringResource(R.string.chat_actions),
                    onLongClick = { menu = true },
                    onClick = onClick
                )
                .semantics { selected = open }
                .padding(horizontal = Space.l),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                chat.title.ifEmpty { stringResource(R.string.chat_new) },
                Modifier.weight(1f),
                color = if (open) colors.onSecondaryContainer else colors.onSurfaceVariant,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (running) {
                CircularProgressIndicator(
                    Modifier.size(16.dp).semantics { contentDescription = working },
                    strokeWidth = 2.dp
                )
            }
        }
        ChatMenu(menu, { menu = false }, rename, delete)
    }
}
