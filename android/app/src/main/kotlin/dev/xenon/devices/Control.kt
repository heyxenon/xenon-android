package dev.xenon.devices

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.xenon.Peer
import dev.xenon.XenonApp
import dev.xenon.design.Heading
import dev.xenon.design.Look.Space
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
        if (watchable(peer)) {
            TextButton(onClick = {
                XenonApp.watching = peer.name
            }) { Text(stringResource(R.string.control_watch)) }
        }
        if (pressable(peer)) {
            TextButton(onClick = {
                control(peer, call)
            }) { Text(stringResource(R.string.control_take)) }
        }
    }
}

/** Pairings show who controls this phone and what it controls, each through a Bluetooth pairing, and how to pair. */
@Composable
fun Pairings() {
    val view = XenonApp.control
    Section(stringResource(R.string.control_controls_this_phone), view.controlling, buddy = true)
    Section(stringResource(R.string.control_this_phone_controls), view.controlled, buddy = false)
    // What a buddy may do here, once one is paired, named by the first of them.
    view.controlling.firstOrNull()?.let { buddy ->
        val name = XenonApp.app.network.labelOf(buddy.device)
        Text(
            stringResource(R.string.control_buddy_about, name),
            Modifier.padding(horizontal = Space.l),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    Text(
        stringResource(R.string.control_pair_help),
        Modifier.padding(horizontal = Space.l),
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun Section(title: String, rows: List<XenonApp.ControlRow>, buddy: Boolean) {
    if (rows.isEmpty()) return
    Heading(title)
    for (row in rows) key(row.device) { Pairing(row, buddy) }
}

// Pairing is one row of a Section: a buddy row is a device that controls this
// phone, any other a device this phone controls.
@Composable
private fun Pairing(row: XenonApp.ControlRow, buddy: Boolean) {
    val busy = when {
        row.busy.isEmpty() -> null

        buddy -> stringResource(
            R.string.control_busy_through_phone,
            XenonApp.app.network.labelOf(row.busy)
        )

        else -> stringResource(R.string.control_busy, XenonApp.app.network.labelOf(row.busy))
    }
    ListItem(
        headlineContent = {
            Text(
                XenonApp.app.network.labelOf(row.device),
                color =
                    if (row.online) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
            )
        },
        supportingContent = busy?.let { { Text(it) } },
        // This phone typing on row.device as its Bluetooth keyboard can always be stopped here.
        trailingContent = if (!buddy && row.busy.isNotEmpty()) {
            {
                TextButton(onClick = { XenonApp.app.stopTyping(row.device, row.busy) }) {
                    Text(stringResource(R.string.common_stop))
                }
            }
        } else {
            null
        }
    )
}

// Phones and computers running xenon show their screens; an iPhone once the person there starts it.
private fun watchable(peer: Peer) =
    peer.platform in listOf("android", "ios", "macos", "windows", "linux")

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
