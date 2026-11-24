package dev.xenon.control

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import dev.xenon.MainActivity
import dev.xenon.XenonService
import dev.xenon.screen.Picture
import dev.xenon.screen.touches
import org.json.JSONObject

/** Call runs one of Go's calls off the UI thread, then done on it. */
typealias Call = (name: String, args: JSONObject, done: () -> Unit) -> Unit

/** PeerRow shows a device on the network and what this phone can do with it. */
@Composable
fun PeerRow(peer: XenonService.Peer, call: Call) {
    val own = XenonService.own
    val state = peer.state
    val buddies = XenonService.peers.filter { it.online }.map { it.state } + own
    val pressable = state.presses || buddies.any { peer.name in it.buddyFor }
    Text(if (peer.online) "${peer.name} · online" else "${peer.name} · offline")
    if (peer.online && state.platform.isEmpty() && !pressable) Text("Open Xenon on it to use it.") // its Xenon is closed, so it tells nothing
    Row {
        if (pressable) {
            TextButton(onClick = { control(peer, call) }) { Text("Control") }
        }
        if (state.platform in listOf("android", "macos")) TextButton(onClick = { watch(peer.name) }) { Text("Watch") } // one not sharing is asked to
    }
}

/** Pairings show who controls this phone and what it controls, each through a Bluetooth pairing. */
@Composable
fun Pairings(call: Call) {
    val view = XenonService.control
    Section("Controls this phone", view.controlling, buddy = true, call)
    Section("This phone controls", view.controlled, buddy = false, call)
    if (view.hint.isNotEmpty()) Text(view.hint)
}

@Composable
private fun Section(title: String, rows: List<XenonService.ControlRow>, buddy: Boolean, call: Call) {
    if (rows.isEmpty()) return
    Text(title, style = MaterialTheme.typography.titleMedium)
    for (row in rows) key(row.device) { Pairing(row, buddy, call) }
}

// Pairing is one row of a Section: a buddy row is a device that controls this
// phone, any other a device this phone controls.
@Composable
private fun Pairing(row: XenonService.ControlRow, buddy: Boolean, call: Call) {
    var pairing by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(row.device, color = if (row.online) Color.Unspecified else Color.Gray)
        if (row.paired) {
            Text(" · Paired")
            // A buddy forgets this phone itself, so it has to be online to.
            if (!buddy || row.online) TextButton(onClick = { call("forget", about(row, buddy)) {} }) { Text("Forget") }
        } else if (row.online && !buddy) { // only an iPhone or iPad is offered buddies
            TextButton(onClick = { pairing = true }) { Text("Pair") }
        }
    }
    if (row.busy.isNotEmpty()) Text(if (buddy) "${row.busy} is controlling this phone through it" else "${row.busy} is controlling it")
    if (pairing) PairDialog(row.device, call) { pairing = false }
}

// about is a call's args for row: a buddy row is asked to act for this phone.
private fun about(row: XenonService.ControlRow, buddy: Boolean) =
    if (buddy) JSONObject().put("device", XenonService.name).put("buddy", row.device) else JSONObject().put("device", row.device)

/** RemoteScreen is the device this phone controls or watches, until Release or Back. */
@Composable
fun RemoteScreen(device: String, call: Call, modifier: Modifier) {
    val controlling = XenonService.controlling != null
    val close = { closeRemote(device, call) }
    BackHandler(onBack = close)
    Column(modifier) {
        // In the corner, only the picture shows.
        if (!MainActivity.inCorner) Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (controlling) "Controlling $device" else "Watching $device", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            Button(onClick = close) { Text(if (controlling) "Release" else "Stop watching") }
        }
        val space = Modifier.weight(1f).fillMaxWidth()
        if (XenonService.watching != null) {
            Picture(device, controlling, call, space)
        } else {
            Box(space.touches(), contentAlignment = Alignment.Center) {
                Text("$device doesn't share its screen. This space stands for it, edge to edge.", textAlign = TextAlign.Center)
            }
        }
        if (controlling && !MainActivity.inCorner) Typing(device)
    }
}

/** closeRemote lets go of device and stops watching it. */
fun closeRemote(device: String, call: Call) {
    call("release", JSONObject().put("target", device)) {}
    call("unwatch", JSONObject().put("device", device)) {}
    XenonService.controlling = null
    XenonService.watching = null
}

// Typing types on the device controlled: the field sends what changes in it,
// and the buttons press the keys a phone's keyboard lacks.
@Composable
private fun Typing(device: String) {
    var typed by remember { mutableStateOf("") }
    OutlinedTextField(typed, { now ->
        val same = typed.commonPrefixWith(now).length
        repeat(typed.codePointCount(same, typed.length)) { key("backspace") }
        if (now.length > same) XenonService.running?.send(JSONObject().put("text", now.substring(same)))
        typed = now
    }, Modifier.fillMaxWidth(), placeholder = { Text("Type on $device") })
    Row {
        TextButton(onClick = { key("back") }) { Text("Back") }
        TextButton(onClick = { key("home") }) { Text("Home") }
        TextButton(onClick = {
            key("enter")
            typed = ""
        }) { Text("Enter") }
    }
}

// key presses the key named name and lets it go.
private fun key(name: String) {
    for (down in listOf(true, false)) XenonService.running?.send(JSONObject().put("key", JSONObject().put("name", name).put("down", down)))
}

// PairDialog asks for the Bluetooth name of an iPhone or iPad, which it
// can't tell the network itself, then pairs with it as its keyboard.
@Composable
private fun PairDialog(device: String, call: Call, close: () -> Unit) {
    var bluetooth by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Be $device's keyboard") },
        text = {
            Column {
                Text("On $device, open Settings, then Bluetooth, and keep it open until it asks to pair.")
                OutlinedTextField(bluetooth, { bluetooth = it }, label = { Text("Its Bluetooth name") })
            }
        },
        confirmButton = {
            TextButton(onClick = {
                close()
                call("pair", JSONObject().put("device", device).put("bluetooth", bluetooth)) { XenonService.running?.readOwnState() }
            }, enabled = bluetooth.isNotBlank()) { Text("Pair") }
        },
        dismissButton = { TextButton(onClick = close) { Text("Cancel") } },
    )
}

private fun control(peer: XenonService.Peer, call: Call) {
    call("control", JSONObject().put("target", peer.name)) {
        if (XenonService.said != null) return@call // it couldn't start, and the words say why: no remote
        XenonService.controlling = peer.name
        if (peer.state.sharing) watch(peer.name)
    }
}

// watch opens the remote, whose picture starts the watch once it can show it.
private fun watch(device: String) {
    XenonService.watching = device
}
