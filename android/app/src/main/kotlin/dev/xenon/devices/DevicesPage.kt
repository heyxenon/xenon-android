package dev.xenon.devices

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.xenon.Network
import dev.xenon.Peer
import dev.xenon.XenonApp
import dev.xenon.design.Heading
import dev.xenon.design.Look.Space
import dev.xenon.design.PageScaffold
import dev.xenon.design.Said
import dev.xenon.design.XenonTheme
import dev.xenon.design.tryTo
import dev.xenon.model.ChoiceMark
import dev.xenon.model.ChoiceRow
import dev.xenon.shared.R

@Composable
fun DevicesPage(
    network: Network,
    leave: suspend (anyway: Boolean) -> Unit,
    deleteAccount: suspend () -> Unit,
    add: suspend (code: String) -> Unit,
    back: (() -> Unit)?,
    peerActions: @Composable (Peer) -> Unit,
    remove: (Peer) -> Unit,
    pairings: @Composable () -> Unit,
    licences: (() -> Unit)? = null
) {
    val peers = network.peers.sortedByDescending { it.online }
    PageScaffold(stringResource(R.string.devices_title), back) { padding ->
        LazyColumn(contentPadding = padding) {
            item {
                ListItem(
                    headlineContent = {
                        Text(
                            stringResource(R.string.devices_this, XenonApp.own.label),
                            style = MaterialTheme.typography.titleMedium
                        )
                    },
                    leadingContent = { DeviceBadge(XenonApp.own.kind, online = true) }
                )
            }
            item { Said() }
            item { Heading(stringResource(R.string.devices_others)) }
            items(peers, key = { it.name }) { PeerRow(it, peerActions, remove) }
            if (peers.isEmpty()) {
                item {
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.devices_alone)) }
                    )
                }
            }
            item { AddDevice(add) }
            item { pairings() }
            item { LeaveNetwork(alone = peers.isEmpty(), leave) }
            item { DeleteAccount(deleteAccount) }
            if (licences != null) {
                item {
                    ChoiceRow(
                        stringResource(R.string.general_licences),
                        null,
                        ChoiceMark.None,
                        icon = R.drawable.icon_document,
                        onClick = licences
                    )
                }
            }
        }
    }
}

// Any device can be removed, online or not, such as a lost phone.
@Composable
private fun PeerRow(peer: Peer, actions: @Composable (Peer) -> Unit, remove: (Peer) -> Unit) {
    var asking by remember { mutableStateOf(false) }
    ListItem(
        headlineContent = { Text(peer.label) },
        supportingContent = {
            Text(
                stringResource(
                    if (peer.online) {
                        R.string.devices_status_online
                    } else {
                        R.string.devices_status_offline
                    }
                )
            )
        },
        leadingContent = { DeviceBadge(peer.kind, peer.online) },
        trailingContent = {
            Row {
                actions(peer)
                TextButton(onClick = {
                    asking = true
                }) {
                    Text(
                        stringResource(R.string.common_remove),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    )
    if (asking) {
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text(stringResource(R.string.devices_remove_ask, peer.label)) },
            text = { Text(stringResource(R.string.devices_remove_about)) },
            confirmButton = {
                TextButton(onClick = {
                    asking = false
                    remove(peer)
                }) {
                    Text(
                        stringResource(R.string.common_remove),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { asking = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }
}

// With no other device online to copy its chats, this phone can only leave with "anyway", which deletes them.
@Composable
private fun LeaveNetwork(alone: Boolean, leave: suspend (anyway: Boolean) -> Unit) {
    var asking by remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }
    var refused by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    fun go(anyway: Boolean) {
        asking = false
        refused = null
        leaving = true
        scope.tryTo(context, {
            refused = it
            leaving = false
        }) {
            leave(anyway)
            leaving = false
        }
    }
    ListItem(
        headlineContent = {
            Text(
                stringResource(if (leaving) R.string.leave_leaving else R.string.leave_network),
                color = MaterialTheme.colorScheme.error
            )
        },
        modifier = Modifier.padding(top = Space.l)
            .clickable(enabled = !leaving, role = Role.Button) { asking = true }
    )
    if (asking) {
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text(stringResource(R.string.leave_ask)) },
            text = {
                Text(stringResource(if (alone) R.string.leave_alone else R.string.leave_kept))
            },
            confirmButton = {
                TextButton(onClick = { go(anyway = alone) }) {
                    Text(stringResource(R.string.common_leave))
                }
            },
            dismissButton = {
                TextButton(onClick = { asking = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }
    refused?.let { why ->
        AlertDialog(
            onDismissRequest = { refused = null },
            title = { Text(stringResource(R.string.leave_couldnt)) },
            text = { Text(stringResource(R.string.leave_couldnt_why, why)) },
            confirmButton = {
                TextButton(onClick = { go(anyway = true) }) {
                    Text(stringResource(R.string.leave_anyway))
                }
            },
            dismissButton = {
                TextButton(onClick = { refused = null }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }
}

// Asks first, as it takes every device off the network and deletes its chats.
@Composable
private fun DeleteAccount(delete: suspend () -> Unit) {
    var asking by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    ListItem(
        headlineContent = {
            Text(
                stringResource(if (deleting) R.string.leave_deleting else R.string.leave_delete),
                color = MaterialTheme.colorScheme.error
            )
        },
        supportingContent = failed?.let { { Text(it, color = MaterialTheme.colorScheme.error) } },
        modifier = Modifier.clickable(enabled = !deleting, role = Role.Button) { asking = true }
    )
    if (asking) {
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text(stringResource(R.string.leave_delete_ask)) },
            text = { Text(stringResource(R.string.leave_delete_about)) },
            confirmButton = {
                TextButton(onClick = {
                    asking = false
                    deleting = true
                    failed = null
                    scope.tryTo(context, {
                        failed = it
                        deleting = false
                    }) {
                        delete()
                        deleting = false
                    }
                }) {
                    Text(
                        stringResource(R.string.common_delete),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { asking = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }
}

@Composable
fun DeviceBadge(kind: String, online: Boolean) {
    val ring = if (online) XenonTheme.colors.ok else MaterialTheme.colorScheme.outline
    Box(
        Modifier.size(40.dp)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape)
            .border(
                2.dp,
                ring,
                CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        val tint =
            if (online) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
        Icon(
            painterResource(kindIcon(kind)),
            contentDescription = null,
            Modifier.size(20.dp),
            tint = tint
        )
    }
}

private fun kindIcon(kind: String) = when (kind) {
    "phone" -> R.drawable.icon_phone
    "tablet" -> R.drawable.icon_tablet
    "watch" -> R.drawable.icon_watch
    "tv" -> R.drawable.icon_tv
    "laptop" -> R.drawable.icon_laptop
    "desktop" -> R.drawable.icon_desktop
    "server" -> R.drawable.icon_server
    else -> R.drawable.icon_devices
}
