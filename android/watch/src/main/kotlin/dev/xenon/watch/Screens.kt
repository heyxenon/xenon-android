package dev.xenon.watch

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.foundation.rotary.RotaryScrollableDefaults
import androidx.wear.compose.foundation.rotary.rotaryScrollable
import androidx.wear.compose.material3.AlertDialog
import androidx.wear.compose.material3.AlertDialogDefaults
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.OpenOnPhoneDialog
import androidx.wear.compose.material3.OpenOnPhoneDialogDefaults
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import androidx.wear.compose.material3.openOnPhoneDialogCurvedText
import dev.xenon.Network
import dev.xenon.Peer
import dev.xenon.design.Look
import dev.xenon.design.Look.Space
import dev.xenon.said
import dev.xenon.shared.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun Home(app: WatchApp, offline: Boolean, signIn: (String) -> Unit, wifi: () -> Unit, devices: () -> Unit) {
    val (error, link, name) = app.network
    when {
        name != null -> Joined(app, offline, wifi, devices)
        error != null -> Note(stringResource(R.string.join_couldnt), action = stringResource(R.string.watch_try_now), act = app::tryAgain) {
            Hint(LocalContext.current.said(error))
        }
        offline -> Note(stringResource(R.string.watch_offline), action = stringResource(R.string.watch_wifi), act = wifi)
        link != null -> SignIn(app.removed) { signIn(link) }
        else -> Note(stringResource(R.string.join_joining), Mood.Working)
    }
}

// A watch has no browser, so signing in happens on the paired phone.
@Composable
private fun SignIn(removed: Boolean, signIn: () -> Unit) {
    var opened by remember { mutableStateOf(false) }
    val title = stringResource(if (removed) R.string.watch_removed else R.string.watch_add_title)
    Note(title, Mood.Breathing) {
        Hint(stringResource(R.string.watch_sign_in_how))
        Button(
            onClick = {
                signIn()
                opened = true
            },
            Modifier.padding(vertical = Space.s).heightIn(min = Target),
        ) { Text(stringResource(R.string.join_sign_in_on_phone)) }
        Hint(stringResource(R.string.watch_get_xenon))
    }
    val onPhone = OpenOnPhoneDialogDefaults.text
    val style = OpenOnPhoneDialogDefaults.curvedTextStyle
    // In xenon's blue, as Wear's own colours are purple.
    val colors = OpenOnPhoneDialogDefaults.colors(
        iconColor = MaterialTheme.colorScheme.onPrimary,
        iconContainerColor = MaterialTheme.colorScheme.primary,
        progressIndicatorColor = MaterialTheme.colorScheme.primary,
    )
    OpenOnPhoneDialog(opened, { opened = false }, colors = colors, curvedText = { openOnPhoneDialogCurvedText(onPhone, style) }) {
        OpenOnPhoneDialogDefaults.Icon()
    }
}

@Composable
private fun Joined(app: WatchApp, offline: Boolean, wifi: () -> Unit, devices: () -> Unit) {
    val state = rememberTransformingLazyColumnState()
    val spec = rememberTransformationSpec()
    val peers = app.network.peers
    var asking by remember { mutableStateOf(false) }
    var disconnecting by remember { mutableStateOf(false) }
    var refused by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    // Devices online copy the watch's chats before it goes; when they can't, it can go anyway.
    fun disconnect(anyway: Boolean) {
        asking = false
        refused = null
        disconnecting = true
        scope.launch {
            val failed = withContext(Dispatchers.IO) { runCatching { app.leave(anyway) }.exceptionOrNull() }
            refused = failed?.let { context.said(it.message.orEmpty()) }
            disconnecting = false
        }
    }
    ScreenScaffold(state) { padding ->
        TransformingLazyColumn(state = state, contentPadding = padding) {
            item {
                Column(
                    Modifier.fillMaxWidth().transformedHeight(this, spec).animateContentSize(Moving),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Mark(Modifier.size(40.dp))
                    val status = when {
                        offline -> stringResource(R.string.watch_offline_short)
                        peers.isEmpty() -> stringResource(R.string.devices_alone)
                        else -> null
                    }
                    if (status != null) {
                        Text(
                            status,
                            Modifier.padding(top = Space.s).semantics { liveRegion = LiveRegionMode.Polite },
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
            item {
                val online = peers.count { it.online }
                Button(
                    devices,
                    Modifier.fillMaxWidth().transformedHeight(this, spec),
                    transformation = SurfaceTransformation(spec),
                    colors = ButtonDefaults.filledTonalButtonColors(),
                    secondaryLabel = {
                        Text(pluralStringResource(R.plurals.devices_online_count, online, online), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Icon(painterResource(R.drawable.icon_chevron_right), null, Modifier.size(Space.l))
                    },
                ) { Text(stringResource(R.string.devices_title)) }
            }
            item {
                Button(
                    { asking = true },
                    Modifier.fillMaxWidth().transformedHeight(this, spec),
                    enabled = !disconnecting,
                    transformation = SurfaceTransformation(spec),
                    colors = ButtonDefaults.filledTonalButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text(stringResource(if (disconnecting) R.string.watch_disconnecting else R.string.watch_disconnect)) }
            }
            if (offline) {
                item {
                    Button(wifi, Modifier.fillMaxWidth().transformedHeight(this, spec), transformation = SurfaceTransformation(spec)) {
                        Text(stringResource(R.string.watch_wifi))
                    }
                }
            }
            item { Version(Modifier.transformedHeight(this, spec)) }
        }
    }
    // The only device on the network deletes its chats for good.
    val alone = peers.isEmpty()
    Ask(
        asking,
        stringResource(R.string.watch_disconnect_title),
        stringResource(if (alone) R.string.leave_alone else R.string.watch_disconnect_text),
        stringResource(R.string.watch_disconnect),
        { disconnect(anyway = alone) },
    ) { asking = false }
    Ask(
        refused != null,
        stringResource(R.string.watch_disconnect_couldnt),
        stringResource(R.string.watch_disconnect_anyway_text, refused.orEmpty()),
        stringResource(R.string.watch_disconnect_anyway),
        { disconnect(anyway = true) },
    ) { refused = null }
}

// The words don't fit in the round buttons, so they show a tick and a cross, and TalkBack reads the words.
@Composable
private fun Ask(visible: Boolean, title: String, text: String, yes: String, onYes: () -> Unit, onNo: () -> Unit) {
    val no = stringResource(R.string.common_keep)
    AlertDialog(
        visible,
        onNo,
        confirmButton = {
            AlertDialogDefaults.ConfirmButton(onYes, Modifier.semantics { contentDescription = yes }) {
                Row(Modifier.clearAndSetSemantics {}) { AlertDialogDefaults.ConfirmIcon(this) }
            }
        },
        title = { Text(title) },
        dismissButton = {
            AlertDialogDefaults.DismissButton(onNo, Modifier.semantics { contentDescription = no }) {
                Row(Modifier.clearAndSetSemantics {}) { AlertDialogDefaults.DismissIcon(this) }
            }
        },
        text = { Text(text) },
    )
}

@Composable
fun Devices(network: Network) {
    val state = rememberTransformingLazyColumnState()
    val spec = rememberTransformationSpec()
    val peers = network.peers.sortedByDescending { it.online }
    ScreenScaffold(state) { padding ->
        TransformingLazyColumn(state = state, contentPadding = padding) {
            item {
                ListHeader(Modifier.transformedHeight(this, spec), transformation = SurfaceTransformation(spec)) {
                    Text(stringResource(R.string.devices_title))
                }
            }
            if (peers.isEmpty()) item { Hint(stringResource(R.string.devices_alone), Modifier.transformedHeight(this, spec)) }
            items(peers.size) { i -> DeviceRow(peers[i], Modifier.transformedHeight(this, spec)) }
        }
    }
}

// Shaped like a button, but not one, as there's nothing to pick here.
@Composable
private fun DeviceRow(peer: Peer, modifier: Modifier) {
    val status = stringResource(if (peer.online) R.string.devices_status_online else R.string.devices_status_offline)
    val colors = ButtonDefaults.filledTonalButtonColors()
    Column(
        modifier.fillMaxWidth().heightIn(min = ButtonDefaults.Height)
            .clip(ButtonDefaults.shape).background(colors.containerColor)
            .padding(ButtonDefaults.ContentPadding)
            .semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.Center,
    ) {
        Text(peer.label, color = colors.contentColor, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(status, color = colors.secondaryContentColor, style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

@Composable
fun Note(
    words: String,
    mood: Mood = Mood.Still,
    action: String = "",
    act: () -> Unit = {},
    more: @Composable () -> Unit = {},
) {
    val scroll = rememberScrollState()
    ScreenScaffold(scroll) {
        Column(
            Modifier.fillMaxSize().crown(scroll).padding(horizontal = Space.xl, vertical = Space.xxl),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            LiveMark(mood, Modifier.size(48.dp))
            Text(
                words,
                Modifier.padding(vertical = Space.s).semantics { liveRegion = LiveRegionMode.Polite },
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.titleMedium,
            )
            more()
            if (action.isNotEmpty()) {
                Button(act, Modifier.heightIn(min = Target)) { Text(action) }
            }
        }
    }
}

@Composable
private fun Hint(words: String, modifier: Modifier = Modifier) {
    Text(
        words,
        modifier.fillMaxWidth().padding(vertical = Space.xs),
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun Version(modifier: Modifier) {
    val context = LocalContext.current
    val info = remember { context.packageManager.getPackageInfo(context.packageName, 0) }
    Text(
        stringResource(R.string.app_version, info.versionName.orEmpty()),
        modifier.fillMaxWidth(),
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

// Rotary input reaches the column only while it has focus, so it asks for it.
@Composable
private fun Modifier.crown(scroll: ScrollState): Modifier {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    return rotaryScrollable(RotaryScrollableDefaults.behavior(scroll), focus).verticalScroll(scroll)
}

private val Target = Look.Target.android

private val Moving = tween<IntSize>(Look.Motion.move, easing = Look.Curve.ease)
