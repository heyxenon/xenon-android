package dev.xenon.watch

import android.os.Build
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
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
import androidx.compose.ui.text.style.TextAlign
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import dev.xenon.MainActivity
import dev.xenon.XenonApp
import dev.xenon.design.Look
import dev.xenon.design.Look.Space
import dev.xenon.design.Said
import dev.xenon.design.XenonTheme
import dev.xenon.devices.Call
import dev.xenon.devices.control
import dev.xenon.devices.pressable
import dev.xenon.shared.R
import dev.xenon.toCorner
import kotlinx.coroutines.delay
import org.json.JSONObject

// WatchView is another device's screen, full screen, with a bar that fades.
@Composable
fun WatchView(device: String, call: Call, modifier: Modifier) {
    val controlling = XenonApp.controlling != null
    val close = { closeWatch(device, call) }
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
    Box(
        modifier.background(XenonTheme.colors.video).pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                bar = true
            }
        }
    ) {
        if (XenonApp.watching != null) {
            Picture(device, controlling, call, Modifier.fillMaxSize())
        } else {
            Box(
                Modifier.fillMaxSize().touches().padding(Space.xl),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    stringResource(
                        R.string.control_no_picture,
                        XenonApp.app.network.labelOf(device)
                    ),
                    textAlign = TextAlign.Center,
                    color = XenonTheme.colors.onPill
                )
            }
        }
        // In the corner, only the picture shows.
        if (!MainActivity.inCorner) {
            Column(
                Modifier.align(Alignment.BottomCenter).padding(Space.m),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (controlling && typing) {
                    Surface(
                        Modifier.padding(bottom = Space.s),
                        shape = RoundedCornerShape(Look.Radius.panel),
                        color = XenonTheme.colors.container
                    ) { Typing(device) }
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
private fun Bar(
    device: String,
    controlling: Boolean,
    toggleTyping: () -> Unit,
    call: Call,
    close: () -> Unit
) {
    val peer = XenonApp.app.network.peers.find { it.name == device }
    val label = XenonApp.app.network.labelOf(device)
    val activity = LocalActivity.current
    Surface(
        shape = RoundedCornerShape(Look.Radius.panel),
        color = XenonTheme.colors.pill,
        contentColor = XenonTheme.colors.onPill
    ) {
        Column(Modifier.padding(horizontal = Space.m, vertical = Space.xs)) {
            Said()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    label,
                    Modifier.padding(end = Space.s),
                    style = MaterialTheme.typography.labelMedium
                )
                if (controlling || (peer != null && pressable(peer))) {
                    IconToggleButton(controlling, { on ->
                        if (!on) {
                            call("release", JSONObject().put("target", device)) {
                                XenonApp.controlling = null
                            }
                        } else if (peer != null) {
                            control(peer, call)
                        }
                    }) {
                        Icon(
                            painterResource(R.drawable.icon_control),
                            stringResource(
                                if (controlling) {
                                    R.string.watching_stop_controlling
                                } else {
                                    R.string.watching_take_control
                                }
                            ),
                            tint =
                                if (controlling) {
                                    XenonTheme.colors.markBlue
                                } else {
                                    LocalContentColor.current
                                }
                        )
                    }
                }
                if (controlling) {
                    IconButton(onClick = toggleTyping) {
                        Icon(
                            painterResource(R.drawable.icon_keyboard),
                            stringResource(R.string.watching_keyboard)
                        )
                    }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    IconButton(onClick = { activity?.toCorner() }) {
                        Icon(
                            painterResource(R.drawable.icon_pip),
                            stringResource(R.string.control_small)
                        )
                    }
                }
                IconButton(onClick = close) {
                    Icon(
                        painterResource(R.drawable.icon_close),
                        stringResource(R.string.common_stop)
                    )
                }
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

/** closeWatch lets go of device and stops watching it. */
fun closeWatch(device: String, call: Call) {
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
        }, Modifier.fillMaxWidth(), placeholder = {
            Text(stringResource(R.string.control_type_on, XenonApp.app.network.labelOf(device)))
        })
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
    for (down in listOf(true, false)) {
        XenonApp.app.send(
            JSONObject().put("key", JSONObject().put("name", name).put("down", down))
        )
    }
}

private const val BAR_SHOWN_MS = 4_000L
