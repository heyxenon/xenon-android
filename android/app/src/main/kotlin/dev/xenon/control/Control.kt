package dev.xenon.control

import android.app.PictureInPictureParams
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import dev.xenon.Heading
import dev.xenon.MainActivity
import dev.xenon.XenonApp
import dev.xenon.design.Look
import dev.xenon.design.Look.Space
import dev.xenon.design.XenonTheme
import dev.xenon.design.said
import dev.xenon.screen.Picture
import dev.xenon.screen.touches
import dev.xenon.shared.R
import kotlinx.coroutines.delay
import org.json.JSONObject

/** Call runs one of Go's calls off the UI thread, then done on it. */
typealias Call = (name: String, args: JSONObject, done: () -> Unit) -> Unit

@Composable
fun PeerActions(device: String, call: Call) {
    val peer = XenonApp.peers.find { it.name == device } ?: return
    if (!peer.online || !(peer.state.sharing || pressable(peer))) return
    TextButton(onClick = { control(peer, call) }) { Text(stringResource(R.string.control_take)) }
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
fun Said(modifier: Modifier = Modifier) {
    val words = said(XenonApp.said ?: return)
    Text(
        words,
        modifier.padding(horizontal = Space.l, vertical = Space.s).semantics { liveRegion = LiveRegionMode.Polite },
        color = MaterialTheme.colorScheme.error,
    )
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
        buddy -> stringResource(R.string.control_busy_through_phone, row.busy)
        else -> stringResource(R.string.control_busy, row.busy)
    }
    ListItem(
        headlineContent = {
            Text(row.device, color = if (row.online) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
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

/** RemoteScreen is the device this phone controls or watches, edge to edge, until Stop or Back. */
@Composable
fun RemoteScreen(device: String, call: Call, modifier: Modifier) {
    val controlling = XenonApp.controlling != null
    val close = { closeRemote(device, call) }
    BackHandler(onBack = close)
    HideSystemBars()
    var bar by remember { mutableStateOf(true) }
    var typing by remember { mutableStateOf(false) }
    // The bar fades a few seconds after the last touch, which brings it back.
    LaunchedEffect(bar, typing) {
        if (bar && !typing) {
            delay(BAR_SHOWN_MS)
            bar = false
        }
    }
    Box(modifier.background(XenonTheme.colors.video).pointerInput(Unit) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false); bar = true } }) {
        if (XenonApp.watching != null) {
            Picture(device, controlling, call, Modifier.fillMaxSize())
        } else {
            Box(Modifier.fillMaxSize().touches().padding(Space.xl), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.control_no_picture, device), textAlign = TextAlign.Center, color = XenonTheme.colors.onPill)
            }
        }
        // In the corner, only the picture shows.
        if (!MainActivity.inCorner) {
            Column(Modifier.align(Alignment.BottomCenter).padding(Space.m), horizontalAlignment = Alignment.CenterHorizontally) {
                if (controlling && typing) {
                    Surface(Modifier.padding(bottom = Space.s), shape = RoundedCornerShape(Look.Radius.panel), color = XenonTheme.colors.container) { Typing(device) }
                }
                AnimatedVisibility(bar || typing, enter = fadeIn(), exit = fadeOut()) {
                    Bar(device, controlling, { typing = !typing }, call, close)
                }
            }
        }
    }
}

// The bar over the picture: the device's name, then icons to control it, type,
// go small and close; each icon's word is for screen readers.
@Composable
private fun Bar(device: String, controlling: Boolean, toggleTyping: () -> Unit, call: Call, close: () -> Unit) {
    val peer = XenonApp.peers.find { it.name == device }
    val label = XenonApp.app.network.peers.find { it.name == device }?.label ?: device
    val activity = LocalActivity.current
    Surface(shape = RoundedCornerShape(Look.Radius.panel), color = XenonTheme.colors.pill, contentColor = XenonTheme.colors.onPill) {
        Column(Modifier.padding(horizontal = Space.m, vertical = Space.xs)) {
            Said()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, Modifier.padding(end = Space.s), style = MaterialTheme.typography.labelMedium)
                if (controlling || (peer != null && pressable(peer))) {
                    IconToggleButton(controlling, { on ->
                        if (!on) call("release", JSONObject().put("target", device)) { XenonApp.controlling = null }
                        else if (peer != null) control(peer, call)
                    }) {
                        Icon(
                            painterResource(R.drawable.icon_control),
                            stringResource(if (controlling) R.string.watching_stop_controlling else R.string.watching_take_control),
                            tint = if (controlling) XenonTheme.colors.markBlue else LocalContentColor.current,
                        )
                    }
                }
                if (controlling) {
                    IconButton(onClick = toggleTyping) { Icon(painterResource(R.drawable.icon_keyboard), stringResource(R.string.watching_keyboard)) }
                }
                IconButton(onClick = { activity?.enterPictureInPictureMode(PictureInPictureParams.Builder().build()) }) {
                    Icon(painterResource(R.drawable.icon_pip), stringResource(R.string.control_small))
                }
                IconButton(onClick = close) { Icon(painterResource(R.drawable.icon_close), stringResource(R.string.common_stop)) }
            }
        }
    }
}

// HideSystemBars gives the picture the whole screen while it's open.
@Composable
private fun HideSystemBars() {
    val activity = LocalActivity.current ?: return
    DisposableEffect(activity) {
        val bars = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { bars.show(WindowInsetsCompat.Type.systemBars()) }
    }
}

/** closeRemote lets go of device and stops watching it. */
fun closeRemote(device: String, call: Call) {
    call("release", JSONObject().put("target", device)) {}
    call("unwatch", JSONObject().put("device", device)) {}
    XenonApp.controlling = null
    XenonApp.watching = null
}

// Typing types on the device controlled: the field sends what changes in it,
// and the buttons press the keys a phone's keyboard lacks.
@Composable
private fun Typing(device: String) {
    var typed by remember { mutableStateOf("") }
    Column(Modifier.padding(horizontal = Space.l, vertical = Space.s)) {
        OutlinedTextField(typed, { now ->
            val same = typed.commonPrefixWith(now).length
            repeat(typed.codePointCount(same, typed.length)) { key("backspace") }
            if (now.length > same) XenonApp.app.send(JSONObject().put("text", now.substring(same)))
            typed = now
        }, Modifier.fillMaxWidth(), placeholder = { Text(stringResource(R.string.control_type_on, device)) })
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            TextButton(onClick = { key("back") }) { Text(stringResource(R.string.common_back)) }
            TextButton(onClick = { key("home") }) { Text(stringResource(R.string.control_home)) }
            TextButton(onClick = {
                key("enter")
                typed = ""
            }) { Text(stringResource(R.string.control_enter)) }
        }
    }
}

// key presses the key named name and lets it go.
private fun key(name: String) {
    for (down in listOf(true, false)) XenonApp.app.send(JSONObject().put("key", JSONObject().put("name", name).put("down", down)))
}

// PairDialog asks for the Bluetooth name of an iPhone or iPad, which it
// can't tell the network itself, then pairs with it as its keyboard.
@Composable
private fun PairDialog(device: String, call: Call, close: () -> Unit) {
    var bluetooth by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = close,
        title = { Text(stringResource(R.string.pair_title, device)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.m)) {
                Text(stringResource(R.string.pair_how, device))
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

// A device can be pressed on itself, or through a buddy online that pairs with it.
private fun pressable(peer: XenonApp.Peer): Boolean {
    val buddies = XenonApp.peers.filter { it.online }.map { it.state } + XenonApp.own
    return peer.state.presses || buddies.any { peer.name in it.buddyFor }
}

// control opens the device's screen and takes control, which the person
// there is asked first; refused, it stays watch-only and says why.
private fun control(peer: XenonApp.Peer, call: Call) {
    if (peer.state.sharing) watch(peer.name)
    call("control", JSONObject().put("target", peer.name)) {
        if (XenonApp.said == null) XenonApp.controlling = peer.name
    }
}

// watch opens the remote, whose picture starts the watch once it can show it.
private fun watch(device: String) {
    XenonApp.watching = device
}

private const val BAR_SHOWN_MS = 4_000L
