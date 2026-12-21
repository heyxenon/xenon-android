package dev.xenon.model

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import dev.xenon.Model
import dev.xenon.XenonApp
import dev.xenon.design.Look.Space
import dev.xenon.design.PageScaffold
import dev.xenon.design.said
import dev.xenon.design.tryTo
import dev.xenon.models
import dev.xenon.shared.R
import dev.xenon.voice.VoiceSection

private enum class Tab { Here, Another }

// ModelPage is where this phone's chats are answered: on this phone, with
// one of its models, or on another device of the network. The tab shown
// first is where they're answered now. In onboarding it ends with Later, or
// Continue once something answers.
@Composable
fun ModelPage(app: XenonApp, back: (() -> Unit)?, onboarding: (() -> Unit)? = null) {
    var tab by rememberSaveable {
        mutableStateOf(if (app.thinkingOn == null) Tab.Here else Tab.Another)
    }
    LaunchedEffect(Unit) {
        runCatching { app.loadModels() }
        runCatching { app.sources.load() }
        runCatching { app.accounts.load() } // first run shows this page before the chats load them
    }
    val bottomBar = @Composable {
        if (onboarding != null) {
            Row(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(
                    horizontal = Space.l,
                    vertical = Space.m
                ),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TextButton(onboarding) { Text(stringResource(R.string.start_later)) }
                Button(onboarding, enabled = app.answers) {
                    Text(stringResource(R.string.common_continue))
                }
            }
        }
    }
    PageScaffold(stringResource(R.string.model_label), back, bottomBar) { padding ->
        Column(Modifier.padding(padding).imePadding().verticalScroll(rememberScrollState())) {
            SingleChoiceSegmentedButtonRow(
                Modifier.fillMaxWidth().padding(horizontal = Space.l, vertical = Space.s)
            ) {
                SegmentedButton(
                    tab == Tab.Here,
                    { tab = Tab.Here },
                    SegmentedButtonDefaults.itemShape(0, 2)
                ) {
                    Text(stringResource(R.string.devices_this_device))
                }
                SegmentedButton(
                    tab == Tab.Another,
                    { tab = Tab.Another },
                    SegmentedButtonDefaults.itemShape(1, 2)
                ) {
                    Text(stringResource(R.string.model_another_device))
                }
            }
            when (tab) {
                Tab.Here -> ThisDevice(app)
                Tab.Another -> AnotherDevice(app)
            }
            if (onboarding == null) VoiceSection(app.voice)
        }
    }
}

// This phone's models under Your models, a tap to answer with one, Start or
// Stop on the row of the model on this phone in use, and Remove on a long
// press; the models the person's other devices lend; then the ways to add one.
@Composable
private fun ThisDevice(app: XenonApp) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var failed by remember { mutableStateOf<String?>(null) }

    fun tryTo(action: suspend () -> Unit) {
        failed = null
        scope.tryTo(context, { failed = it }, action)
    }
    // One not downloaded yet shows with the models to download.
    val (lent, sources) = app.sources.list.filter { !it.notDownloaded }
        .partition { it.kind == "device" }
    Group(stringResource(R.string.model_your_models)) {
        if (sources.isEmpty()) {
            Text(
                stringResource(R.string.model_none_yet),
                Modifier.padding(Space.l),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Rows(sources) { source ->
            SourceRow(
                app,
                source,
                use = { tryTo { use(app, source) } },
                remove = { tryTo { app.sources.remove(source) } },
                run = { start -> tryTo { app.runModel(start) } }
            )
        }
    }
    if (sources.any { it.kind == "local" }) LendSwitch(app, ::tryTo)
    if (lent.isNotEmpty()) {
        Group(stringResource(R.string.model_from_devices)) {
            Rows(lent) { source ->
                ChoiceRow(
                    source.name,
                    detail(app, source),
                    mark(app, source),
                    icon = icon(source),
                    failed = source.state == "failed",
                    enabled = source.state != "offline"
                ) { tryTo { use(app, source) } }
            }
        }
        Caption(stringResource(R.string.model_borrow_about))
    }
    failed?.let {
        Text(
            it,
            Modifier.padding(horizontal = Space.xl, vertical = Space.s),
            color = MaterialTheme.colorScheme.error
        )
    }
    AddSections(app)
}

// LendSwitch lets the person's other devices use the model running here.
@Composable
private fun LendSwitch(app: XenonApp, tryTo: (suspend () -> Unit) -> Unit) {
    var on by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(Unit) { on = runCatching { app.sources.lending() }.getOrNull() }
    ListItem(
        headlineContent = { Text(stringResource(R.string.model_lend)) },
        supportingContent = { Text(stringResource(R.string.model_lend_about)) },
        trailingContent = {
            Switch(
                on == true,
                onCheckedChange = { lend ->
                    tryTo {
                        app.sources.lend(lend)
                        on = lend
                    }
                },
                enabled = on != null
            )
        }
    )
}

// SourceRow is one source, with Remove in its long-press menu; Go refuses to remove the one in use.
@Composable
private fun SourceRow(
    app: XenonApp,
    source: Source,
    use: () -> Unit,
    remove: () -> Unit,
    run: (start: Boolean) -> Unit
) {
    var menu by remember { mutableStateOf(false) }
    Box {
        ChoiceRow(
            title(app, source),
            detail(app, source),
            mark(app, source),
            icon = icon(source),
            failed = source.state == "failed",
            onLongClick = if (source.inUse) null else ({ menu = true }),
            trailing = if (source ==
                app.local
            ) {
                ({ StartStop(source, whileRunning = true, run) })
            } else {
                null
            },
            onClick = use
        )
        DropdownMenu(menu, { menu = false }) {
            DropdownMenuItem(
                text = {
                    Text(
                        stringResource(R.string.common_remove),
                        color = MaterialTheme.colorScheme.error
                    )
                },
                onClick = {
                    menu = false
                    remove()
                }
            )
        }
    }
}

// A check on the one answering, only while this phone answers.
private fun mark(app: XenonApp, source: Source) = if (source.state == "ready" && source.inUse &&
    app.thinkingOn == null
) {
    ChoiceMark.Chosen
} else {
    ChoiceMark.None
}

private fun icon(source: Source) = when (source.kind) {
    "account" -> R.drawable.icon_person
    "cloud", "endpoint" -> R.drawable.icon_key
    else -> R.drawable.icon_chip
}

// StartStop starts the model on this phone while it is stopped or failed,
// and stops it while it starts, which cancels a download, and while it runs
// too where whileRunning.
@Composable
fun StartStop(source: Source, whileRunning: Boolean, run: (start: Boolean) -> Unit) {
    when {
        source.state == "stopped" || source.state == "failed" -> FilledTonalButton({
            run(true)
        }) { Text(stringResource(R.string.common_start)) }

        source.state == "starting" && source.downloaded > 0 -> OutlinedButton({
            run(false)
        }) { Text(stringResource(R.string.common_cancel)) }

        source.state == "starting" || whileRunning -> OutlinedButton({
            run(false)
        }) { Text(stringResource(R.string.common_stop)) }
    }
}

// The model an account or a provider answers with, else its name.
private fun title(app: XenonApp, source: Source) = if (source.kind != "local" &&
    source.model.isNotEmpty()
) {
    app.modelName(source.model)
} else {
    source.name
}

// Why it failed, that a model on this phone starts, where it runs and its
// size, or whose account or key answers.
@Composable
private fun detail(app: XenonApp, source: Source) = when {
    source.state == "failed" -> said(source.why)

    source.kind == "device" -> onDevice(source)

    source.state == "starting" -> stringResource(R.string.model_starting)

    source.kind == "local" -> withSize(
        app,
        source.model,
        stringResource(R.string.model_on_this_phone)
    )

    source.kind == "account" && source.model.isNotEmpty() -> stringResource(
        R.string.model_account_of,
        source.name
    )

    source.kind == "account" -> source.email

    source.kind == "endpoint" -> stringResource(R.string.model_endpoint_of, source.name)

    source.model.isNotEmpty() -> stringResource(R.string.model_key_of, source.name)

    else -> stringResource(R.string.model_key)
}

// Where a lent model runs, and why it can't answer now.
@Composable
private fun onDevice(source: Source) = stringResource(
    when (source.state) {
        "busy" -> R.string.model_on_device_busy
        "starting" -> R.string.model_on_device_starting
        "stopped" -> R.string.model_on_device_stopped
        "notlent" -> R.string.model_on_device_not_lent
        "offline" -> R.string.model_on_device_offline
        else -> R.string.model_on_device
    },
    source.device
)

// The one in use only brings the chats back here.
private suspend fun use(app: XenonApp, source: Source) {
    when {
        !source.inUse -> choose(app, source)
        app.thinkingOn != null -> app.thinkOn(null)
    }
}

// hereInstead is this device's own model, to use while the borrowed one in use can't answer:
// its device is offline, stopped it, or stopped lending it.
fun hereInstead(app: XenonApp): Source? {
    val list = app.sources.list
    val away = setOf("offline", "stopped", "notlent")
    if (list.none { it.inUse && it.kind == "device" && it.state in away }) return null
    return list.find { it.kind == "local" && !it.notDownloaded }
}

// choose has source answer with the model Go says it used last, else the
// first its provider lists, and Go's saved key; with no model listed yet,
// nothing changes.
suspend fun choose(app: XenonApp, source: Source) {
    if (app.providers.isEmpty()) app.loadModels()
    val name = source.model.ifEmpty { app.firstModelOf(source.provider) ?: return }
    app.useModel(Model(source.provider, name, "", source.device.ifEmpty { source.name }))
}
