package dev.xenon.watch

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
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
import androidx.wear.compose.material3.RadioButton
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import dev.xenon.Licences
import dev.xenon.Peer
import dev.xenon.design.Look
import dev.xenon.design.Look.Space
import dev.xenon.said
import dev.xenon.shared.R
import dev.xenon.voice.allowed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun Home(
    app: WatchApp,
    offline: Boolean,
    wifi: () -> Unit,
    devices: () -> Unit,
    licences: () -> Unit
) {
    val error = app.network.error
    val name = app.network.name
    val code = app.network.code
    when {
        name != null && !app.agreedToAi -> Note(
            stringResource(R.string.start_ai_title),
            action = stringResource(R.string.start_ai_agree),
            act = app::agreeToAi
        ) {
            Hint(stringResource(R.string.start_ai_answerer))
            Hint(stringResource(R.string.start_ai_wrong))
        }

        name != null -> Joined(app, offline, wifi, devices, licences)

        error != null -> Note(
            stringResource(R.string.join_couldnt),
            action = stringResource(R.string.watch_try_now),
            act = app::tryAgain
        ) {
            Hint(LocalContext.current.said(error))
        }

        offline -> Note(
            stringResource(R.string.watch_offline),
            action = stringResource(R.string.watch_wifi),
            act = wifi
        )

        code != null -> AddByCode(app.removed, code)

        else -> Note(stringResource(R.string.join_joining), Mood.Working)
    }
}

// A watch has no browser, so it shows a code to type on a device already in the network.
@Composable
private fun AddByCode(removed: Boolean, code: String) {
    val title = stringResource(if (removed) R.string.watch_removed else R.string.watch_add_title)
    Note(title, Mood.Breathing) {
        Text(
            code.chunked(code.length / 2).joinToString(" "),
            // Read digit by digit, not as two numbers.
            Modifier.padding(vertical = Space.s).semantics {
                contentDescription = code.toList().joinToString(" ")
            },
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.primary
        )
        Hint(stringResource(R.string.watch_code_how))
    }
}

@Composable
private fun Joined(
    app: WatchApp,
    offline: Boolean,
    wifi: () -> Unit,
    devices: () -> Unit,
    licences: () -> Unit
) {
    val state = rememberTransformingLazyColumnState()
    val spec = rememberTransformationSpec()
    val peers = app.network.peers
    var asking by remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }
    var refused by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    // Devices online copy the watch's chats before it goes; when they can't, it can go anyway.
    fun leave(anyway: Boolean) {
        asking = false
        refused = null
        leaving = true
        scope.launch {
            val failed =
                withContext(Dispatchers.IO) { runCatching { app.leave(anyway) }.exceptionOrNull() }
            refused = failed?.let { context.said(it.message.orEmpty()) }
            leaving = false
        }
    }
    ScreenScaffold(state) { padding ->
        TransformingLazyColumn(state = state, contentPadding = padding) {
            item {
                Column(
                    Modifier.fillMaxWidth().transformedHeight(this, spec)
                        .animateContentSize(Moving),
                    horizontalAlignment = Alignment.CenterHorizontally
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
                            Modifier.padding(top = Space.s).semantics {
                                liveRegion = LiveRegionMode.Polite
                            },
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
            item {
                TalkButton(
                    app,
                    devices,
                    Modifier.fillMaxWidth().transformedHeight(this, spec),
                    SurfaceTransformation(spec)
                )
            }
            item {
                val online = peers.count { it.online }
                Button(
                    devices,
                    Modifier.fillMaxWidth().transformedHeight(this, spec),
                    transformation = SurfaceTransformation(spec),
                    colors = ButtonDefaults.filledTonalButtonColors(),
                    secondaryLabel = {
                        Text(
                            pluralStringResource(R.plurals.devices_online_count, online, online),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Icon(
                            painterResource(R.drawable.icon_chevron_right),
                            null,
                            Modifier.size(Space.l)
                        )
                    }
                ) { Text(stringResource(R.string.devices_title)) }
            }
            item {
                Button(
                    { asking = true },
                    Modifier.fillMaxWidth().transformedHeight(this, spec),
                    enabled = !leaving,
                    transformation = SurfaceTransformation(spec),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text(
                        stringResource(
                            if (leaving) R.string.leave_leaving else R.string.leave_network
                        )
                    )
                }
            }
            if (offline) {
                item {
                    Button(
                        wifi,
                        Modifier.fillMaxWidth().transformedHeight(this, spec),
                        transformation = SurfaceTransformation(spec)
                    ) {
                        Text(stringResource(R.string.watch_wifi))
                    }
                }
            }
            item {
                Button(
                    licences,
                    Modifier.fillMaxWidth().transformedHeight(this, spec),
                    transformation = SurfaceTransformation(spec),
                    colors = ButtonDefaults.filledTonalButtonColors()
                ) { Text(stringResource(R.string.general_licences)) }
            }
            item { Version(Modifier.transformedHeight(this, spec)) }
        }
    }
    // The only device on the network deletes its chats for good.
    val alone = peers.isEmpty()
    Ask(
        asking,
        stringResource(R.string.leave_ask),
        stringResource(if (alone) R.string.leave_alone else R.string.leave_kept),
        stringResource(R.string.common_leave),
        { leave(anyway = alone) }
    ) { asking = false }
    Ask(
        refused != null,
        stringResource(R.string.leave_couldnt),
        stringResource(R.string.leave_couldnt_why, refused.orEmpty()),
        stringResource(R.string.leave_anyway),
        { leave(anyway = true) }
    ) { refused = null }
}

// TalkButton talks to the device that answers, asking for the mic first; with none picked yet, it leads to Devices to pick one.
@Composable
private fun TalkButton(
    app: WatchApp,
    devices: () -> Unit,
    modifier: Modifier,
    transformation: SurfaceTransformation
) {
    val talk = app.talk
    val context = LocalContext.current
    val asking =
        rememberLauncherForActivityResult(RequestPermission()) { granted ->
            if (granted) talk.talk(true) else talk.refused()
        }
    val answerer = app.answerer
    val state = when {
        talk.line != null -> talk.line.orEmpty()
        answerer == null -> stringResource(R.string.model_choose_who)
        talk.speaking -> stringResource(R.string.voice_speaking)
        talk.talking -> stringResource(R.string.voice_listening)
        else -> stringResource(R.string.model_answers, app.network.labelOf(answerer))
    }
    Button(
        {
            when {
                answerer == null -> devices()
                talk.talking -> talk.talk(false)
                allowed(context) -> talk.talk(true)
                else -> asking.launch(Manifest.permission.RECORD_AUDIO)
            }
        },
        modifier,
        transformation = transformation,
        icon = { Icon(painterResource(R.drawable.icon_mic), null) },
        secondaryLabel = {
            Text(
                state,
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }
    ) {
        Text(stringResource(if (talk.talking) R.string.voice_stop_talking else R.string.voice_talk))
    }
}

// The words don't fit in the round buttons, so they show a tick and a cross, and TalkBack reads the words.
@Composable
private fun Ask(
    visible: Boolean,
    title: String,
    text: String,
    yes: String,
    onYes: () -> Unit,
    onNo: () -> Unit
) {
    val no = stringResource(R.string.common_keep)
    AlertDialog(
        visible,
        onNo,
        confirmButton = {
            AlertDialogDefaults.ConfirmButton(
                onYes,
                Modifier.semantics { contentDescription = yes }
            ) {
                Row(Modifier.clearAndSetSemantics {}) { AlertDialogDefaults.ConfirmIcon(this) }
            }
        },
        title = { Text(title) },
        dismissButton = {
            AlertDialogDefaults.DismissButton(
                onNo,
                Modifier.semantics { contentDescription = no }
            ) {
                Row(Modifier.clearAndSetSemantics {}) { AlertDialogDefaults.DismissIcon(this) }
            }
        },
        text = { Text(text) }
    )
}

@Composable
fun Devices(app: WatchApp) {
    val state = rememberTransformingLazyColumnState()
    val spec = rememberTransformationSpec()
    val peers = app.network.peers.sortedByDescending { it.online }
    ScreenScaffold(state) { padding ->
        TransformingLazyColumn(state = state, contentPadding = padding) {
            item {
                ListHeader(
                    Modifier.transformedHeight(this, spec),
                    transformation = SurfaceTransformation(spec)
                ) {
                    Text(stringResource(R.string.devices_title))
                }
            }
            item {
                Hint(
                    stringResource(
                        if (peers.isEmpty()) R.string.devices_alone else R.string.model_choose_who
                    ),
                    Modifier.transformedHeight(this, spec)
                )
            }
            items(peers.size) { i ->
                DeviceRow(
                    peers[i],
                    peers[i].name == app.answerer,
                    Modifier.transformedHeight(this, spec),
                    SurfaceTransformation(spec)
                ) { app.answerWith(peers[i].name) }
            }
        }
    }
}

// LicencesAndSource is xenon's copyright and licence, the links to the licence
// and to this release's source, which a watch shows as text, and the
// third-party notices.
@Composable
fun LicencesAndSource() {
    val context = LocalContext.current
    val licences = remember { Licences(context) }
    val state = rememberTransformingLazyColumnState()
    val spec = rememberTransformationSpec()
    val lines = listOf(
        stringResource(R.string.general_copyright),
        stringResource(R.string.general_no_warranty),
        stringResource(R.string.general_agpl) + "\n" + Licences.AGPL,
        stringResource(R.string.general_source) + "\n" + licences.source
    )
    ScreenScaffold(state) { padding ->
        TransformingLazyColumn(state = state, contentPadding = padding) {
            item {
                ListHeader(
                    Modifier.transformedHeight(this, spec),
                    transformation = SurfaceTransformation(spec)
                ) {
                    Text(stringResource(R.string.general_licences))
                }
            }
            items(lines.size) { i -> Hint(lines[i], Modifier.transformedHeight(this, spec)) }
            items(licences.paragraphs.size) { i ->
                Text(
                    licences.paragraphs[i],
                    Modifier.fillMaxWidth()
                        .transformedHeight(this, spec)
                        .padding(vertical = Space.xs),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

// A device without a model can't answer, so it can't be picked.
@Composable
private fun DeviceRow(
    peer: Peer,
    picked: Boolean,
    modifier: Modifier,
    transformation: SurfaceTransformation,
    pick: () -> Unit
) {
    val status =
        stringResource(
            if (peer.online) R.string.devices_status_online else R.string.devices_status_offline
        )
    RadioButton(
        picked,
        pick,
        modifier.fillMaxWidth(),
        enabled = peer.model.isNotEmpty(),
        transformation = transformation,
        secondaryLabel = { Text(status, maxLines = 1) }
    ) { Text(peer.label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
}

@Composable
fun Note(
    words: String,
    mood: Mood = Mood.Still,
    action: String = "",
    act: () -> Unit = {},
    more: @Composable () -> Unit = {}
) {
    val scroll = rememberScrollState()
    ScreenScaffold(scroll) {
        Column(
            Modifier.fillMaxSize().crown(scroll).padding(
                horizontal = Space.xl,
                vertical = Space.xxl
            ),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            LiveMark(mood, Modifier.size(48.dp))
            Text(
                words,
                Modifier.padding(vertical = Space.s).semantics {
                    liveRegion = LiveRegionMode.Polite
                },
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.titleMedium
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
        color = MaterialTheme.colorScheme.onSurfaceVariant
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
        color = MaterialTheme.colorScheme.onSurfaceVariant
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
