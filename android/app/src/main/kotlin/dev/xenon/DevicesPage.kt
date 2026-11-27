package dev.xenon

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Laptop
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.Tablet
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material.icons.outlined.Watch
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.xenon.design.PageScaffold
import dev.xenon.design.Space
import dev.xenon.shared.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun DevicesPage(
    network: Network,
    leave: suspend (anyway: Boolean) -> Unit,
    back: () -> Unit,
    peerActions: @Composable (Peer) -> Unit,
    pairings: @Composable () -> Unit,
    thisPhone: @Composable () -> Unit,
) {
    val peers = network.peers.sortedByDescending { it.online }
    PageScaffold(stringResource(R.string.devices_title), back) { padding ->
        LazyColumn(contentPadding = padding) {
            item {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.devices_this, network.name.orEmpty()), style = MaterialTheme.typography.titleMedium) },
                    supportingContent = { Text(stringResource(R.string.devices_this_about)) },
                    leadingContent = { DeviceBadge("phone", online = true) },
                )
            }
            item { thisPhone() }
            item { Heading(stringResource(R.string.devices_others)) }
            items(peers, key = { it.name }) { PeerRow(it, peerActions) }
            if (peers.isEmpty()) {
                item {
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.devices_alone)) },
                        supportingContent = { Text(stringResource(R.string.devices_alone_how)) },
                    )
                }
            }
            item { pairings() }
            item { LeaveNetwork(alone = peers.isEmpty(), leave) }
        }
    }
}

@Composable
fun Heading(words: String) {
    Text(
        words,
        Modifier.padding(start = Space.l, end = Space.l, top = Space.xl, bottom = Space.xs).semantics { heading() },
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun PeerRow(peer: Peer, actions: @Composable (Peer) -> Unit) {
    ListItem(
        headlineContent = { Text(peer.label) },
        supportingContent = {
            Column {
                Text(stringResource(if (peer.online) R.string.peer_online else R.string.peer_offline))
                actions(peer)
            }
        },
        leadingContent = { DeviceBadge(peer.kind, peer.online) },
    )
}

// With no other device online to copy its chats, this phone can only leave with "anyway", which deletes them.
@Composable
private fun LeaveNetwork(alone: Boolean, leave: suspend (anyway: Boolean) -> Unit) {
    var asking by remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }
    var refused by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    fun go(anyway: Boolean) {
        asking = false
        refused = null
        leaving = true
        scope.launch {
            try {
                leave(anyway)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                refused = e.message.orEmpty().trimEnd('.')
            }
            leaving = false
        }
    }
    ListItem(
        headlineContent = {
            Text(stringResource(if (leaving) R.string.leave_leaving else R.string.leave), color = MaterialTheme.colorScheme.error)
        },
        supportingContent = { Text(stringResource(R.string.leave_about)) },
        modifier = Modifier.padding(top = Space.l).clickable(enabled = !leaving, role = Role.Button) { asking = true },
    )
    if (asking) {
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text(stringResource(R.string.leave_title)) },
            text = { Text(stringResource(if (alone) R.string.leave_alone else R.string.leave_kept)) },
            confirmButton = { TextButton(onClick = { go(anyway = alone) }) { Text(stringResource(R.string.leave_yes)) } },
            dismissButton = { TextButton(onClick = { asking = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    refused?.let { why ->
        AlertDialog(
            onDismissRequest = { refused = null },
            title = { Text(stringResource(R.string.leave_couldnt)) },
            text = { Text(stringResource(R.string.leave_couldnt_why, why)) },
            confirmButton = { TextButton(onClick = { go(anyway = true) }) { Text(stringResource(R.string.leave_anyway)) } },
            dismissButton = { TextButton(onClick = { refused = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun DeviceBadge(kind: String, online: Boolean) {
    val ring = when {
        !online -> MaterialTheme.colorScheme.outline
        isSystemInDarkTheme() -> DarkOnline
        else -> LightOnline
    }
    Box(
        Modifier.size(40.dp).background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape).border(2.dp, ring, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        val tint = if (online) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
        Icon(kindIcon(kind), contentDescription = null, Modifier.size(20.dp), tint = tint)
    }
}

private fun kindIcon(kind: String): ImageVector = when (kind) {
    "phone" -> Icons.Outlined.Smartphone
    "tablet" -> Icons.Outlined.Tablet
    "watch" -> Icons.Outlined.Watch
    "tv" -> Icons.Outlined.Tv
    "laptop" -> Icons.Outlined.Laptop
    "desktop" -> Icons.Outlined.DesktopWindows
    "server" -> Icons.Outlined.Dns
    else -> Icons.Outlined.Devices
}

// The same online green as the Apple apps.
private val LightOnline = Color(0xFF008542)
private val DarkOnline = Color(0xFF2AB463)
