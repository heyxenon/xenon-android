package dev.xenon.devices

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.xenon.Peer
import dev.xenon.XenonApp
import dev.xenon.design.Heading
import dev.xenon.design.Look.Space
import dev.xenon.design.said
import dev.xenon.shared.R
import org.json.JSONObject

/** Call runs one of Go's calls off the UI thread, then done on it. */
typealias Call = (name: String, args: JSONObject, done: () -> Unit) -> Unit

// PeerActions offers to watch an online device that shows its screen, and to
// control it when something can press on it.
@Composable
fun PeerActions(peer: Peer, call: Call) {
    if (!peer.online) return
    Row {
        if (watchable(peer)) TextButton(onClick = { XenonApp.watching = peer.name }) { Text(stringResource(R.string.control_watch)) }
        if (pressable(peer)) TextButton(onClick = { control(peer, call) }) { Text(stringResource(R.string.control_take)) }
    }
}

/** Pairings show who controls this phone and what it controls, each through a Bluetooth pairing. */
@Composable
fun Pairings(call: Call) {
    val view = XenonApp.control
    Section(stringResource(R.string.control_controls_this_phone), view.controlling, buddy = true, call)
    Section(stringResource(R.string.control_this_phone_controls), view.controlled, buddy = false, call)
    if (view.hint.isNotEmpty()) Text(view.hint, Modifier.padding(horizontal = Space.l), color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Section(title: String, rows: List<XenonApp.ControlRow>, buddy: Boolean, call: Call) {
    if (rows.isEmpty()) return
    Heading(title)
    for (row in rows) key(row.device) { Pairing(row, buddy, call) }
}

// Pairing is one row of a Section: a buddy row is a device that controls this
// phone, any other a device this phone controls.
@Composable
private fun Pairing(row: XenonApp.ControlRow, buddy: Boolean, call: Call) {
    var pairing by remember { mutableStateOf(false) }
    val busy = when {
        row.busy.isEmpty() -> null
        buddy -> stringResource(R.string.control_busy_through_phone, XenonApp.app.network.labelOf(row.busy))
        else -> stringResource(R.string.control_busy, XenonApp.app.network.labelOf(row.busy))
    }
    ListItem(
        headlineContent = {
            Text(XenonApp.app.network.labelOf(row.device), color = if (row.online) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
        },
        supportingContent = {
            Column {
                if (row.paired) Text(stringResource(R.string.control_paired))
                busy?.let { Text(it) }
            }
        },
        trailingContent = {
            when {
                // A buddy forgets this phone itself, so it has to be online to.
                row.paired && (!buddy || row.online) -> TextButton(onClick = { call("forget", about(row, buddy)) {} }) { Text(stringResource(R.string.control_forget)) }
                // Only an iPhone or iPad is offered buddies.
                !row.paired && row.online && !buddy -> TextButton(onClick = { pairing = true }) { Text(stringResource(R.string.control_pair)) }
            }
        },
    )
    if (pairing) PairDialog(row.device, call) { pairing = false }
}

// about is a call's args for row: a buddy row is asked to act for this phone.
private fun about(row: XenonApp.ControlRow, buddy: Boolean) =
    if (buddy) JSONObject().put("device", XenonApp.app.network.name).put("buddy", row.device) else JSONObject().put("device", row.device)

// PairDialog asks for the Bluetooth name of an iPhone or iPad, which it
// can't tell the network itself, then pairs with it as its keyboard.
@Composable
private fun PairDialog(device: String, call: Call, close: () -> Unit) {
    var bluetooth by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = close,
        title = { Text(stringResource(R.string.pair_title, XenonApp.app.network.labelOf(device))) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.m)) {
                Text(stringResource(R.string.pair_how, XenonApp.app.network.labelOf(device)))
                OutlinedTextField(bluetooth, { bluetooth = it }, label = { Text(stringResource(R.string.pair_name)) })
            }
        },
        confirmButton = {
            TextButton(onClick = {
                close()
                call("pair", JSONObject().put("device", device).put("bluetooth", bluetooth)) {}
            }, enabled = bluetooth.isNotBlank()) { Text(stringResource(R.string.control_pair)) }
        },
        dismissButton = { TextButton(onClick = close) { Text(stringResource(R.string.common_cancel)) } },
    )
}

// Phones and computers running xenon show their screens; an iPhone once the person there starts it.
private fun watchable(peer: Peer) = peer.platform in listOf("android", "ios", "macos", "windows", "linux")

// A device can be pressed on itself, or through a buddy online that pairs with it.
fun pressable(peer: Peer): Boolean {
    val buddies = XenonApp.app.network.peers.filter { it.online } + XenonApp.own
    return peer.presses || buddies.any { peer.name in it.buddyFor }
}

// control opens the device's screen and takes control, which the person
// there is asked first; refused, it stays watch-only and says why.
fun control(peer: Peer, call: Call) {
    // The picture starts the watch once it can show it.
    if (watchable(peer)) XenonApp.watching = peer.name
    call("control", JSONObject().put("target", peer.name)) {
        if (XenonApp.said == null) XenonApp.controlling = peer.name
    }
}
