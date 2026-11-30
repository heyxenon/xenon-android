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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import dev.xenon.design.XenonTheme
import dev.xenon.design.said
import dev.xenon.design.tryTo
import dev.xenon.models
import dev.xenon.shared.R

private enum class Tab { Here, Another }

// ModelPage is where this phone's chats are answered: on this phone, with
// one of its models, or on another device of the network. The tab shown
// first is where they're answered now. In onboarding it ends with Later, or
// Continue once something answers.
@Composable
fun ModelPage(app: XenonApp, back: (() -> Unit)?, onboarding: (() -> Unit)? = null) {
    var tab by rememberSaveable { mutableStateOf(if (app.thinkingOn == null) Tab.Here else Tab.Another) }
    LaunchedEffect(Unit) {
        runCatching { app.loadModels() }
        runCatching { app.sources.load() }
        runCatching { app.accounts.load() } // first run shows this page before the chats load them
    }
    val bottomBar = @Composable {
        if (onboarding != null) {
            Row(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = Space.l, vertical = Space.m),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                TextButton(onboarding) { Text(stringResource(R.string.start_later)) }
                Button(onboarding, enabled = app.answers) { Text(stringResource(R.string.common_continue)) }
            }
        }
    }
    PageScaffold(stringResource(R.string.model_label), back, bottomBar) { padding ->
        Column(Modifier.padding(padding).imePadding().verticalScroll(rememberScrollState())) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = Space.l, vertical = Space.s)) {
                SegmentedButton(tab == Tab.Here, { tab = Tab.Here }, SegmentedButtonDefaults.itemShape(0, 2)) {
                    Text(stringResource(R.string.devices_this_device))
                }
                SegmentedButton(tab == Tab.Another, { tab = Tab.Another }, SegmentedButtonDefaults.itemShape(1, 2)) {
                    Text(stringResource(R.string.model_another_device))
                }
            }
            when (tab) {
                Tab.Here -> ThisDevice(app)
                Tab.Another -> AnotherDevice(app)
            }
        }
    }
}

// This phone's models, a tap to answer with one, Start or Stop on the row of
// the model on this phone in use, and Remove on a long press.
// Add a model opens the ways to add one in place, and they show from the
// start while there's none.
@Composable
private fun ThisDevice(app: XenonApp) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var adding by rememberSaveable { mutableStateOf(false) }
    var failed by remember { mutableStateOf<String?>(null) }
    fun tryTo(action: suspend () -> Unit) {
        failed = null
        scope.tryTo(context, { failed = it }, action)
    }
    val sources = app.sources.list
    for (source in sources) {
        SourceRow(
            app,
            source,
            use = { tryTo { use(app, source) } },
            remove = { tryTo { app.sources.remove(source) } },
            trailing = if (source == app.local) ({ StartStop(source, whileRunning = true) { start -> tryTo { app.runModel(start) } } }) else null,
        )
    }
    failed?.let { Text(it, Modifier.padding(horizontal = Space.l), color = MaterialTheme.colorScheme.error) }
    if (sources.isNotEmpty() && !adding) {
        TextButton({ adding = true }, Modifier.padding(horizontal = Space.s)) {
            Text(stringResource(R.string.model_add_model), color = XenonTheme.colors.link)
        }
    }
    if (adding || sources.isEmpty()) {
        AddSections(app, cancel = if (sources.isEmpty()) null else ({ adding = false })) { adding = false }
    }
}

// SourceRow is one source, with Remove in its long-press menu; Go refuses to remove the one in use.
@Composable
private fun SourceRow(app: XenonApp, source: Source, use: () -> Unit, remove: () -> Unit, trailing: (@Composable () -> Unit)?) {
    var menu by remember { mutableStateOf(false) }
    Box {
        ChoiceRow(
            source.name,
            detail(app, source),
            mark(app, source),
            failed = source.state == "failed",
            onLongClick = if (source.inUse) null else ({ menu = true }),
            trailing = trailing,
            onClick = use,
        )
        DropdownMenu(menu, { menu = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.common_remove), color = MaterialTheme.colorScheme.error) },
                onClick = {
                    menu = false
                    remove()
                },
            )
        }
    }
}

// A check on the one answering, only while this phone answers.
private fun mark(app: XenonApp, source: Source) =
    if (source.state == "ready" && source.inUse && app.thinkingOn == null) ChoiceMark.Chosen else ChoiceMark.None

// StartStop starts the model on this phone while it is stopped or failed,
// and stops it while it starts, which cancels a download, and while it runs
// too where whileRunning.
@Composable
fun StartStop(source: Source, whileRunning: Boolean, run: (start: Boolean) -> Unit) {
    when {
        source.state == "stopped" || source.state == "failed" -> Button({ run(true) }) { Text(stringResource(R.string.common_start)) }
        source.state == "starting" && source.downloaded > 0 -> TextButton({ run(false) }) { Text(stringResource(R.string.common_cancel)) }
        source.state == "starting" || whileRunning -> TextButton({ run(false) }) { Text(stringResource(R.string.common_stop)) }
    }
}

// Why it failed, how a model on this phone starts or that it runs here, the
// account's email, or the model a provider answers with.
@Composable
private fun detail(app: XenonApp, source: Source) = when {
    source.state == "failed" -> said(source.why)
    source.state == "starting" && source.downloaded > 0 -> stringResource(R.string.model_downloading, source.downloaded)
    source.state == "starting" -> stringResource(R.string.model_starting)
    source.state == "stopped" -> stringResource(R.string.model_stopped)
    source.kind == "local" -> stringResource(R.string.model_on_this_phone)
    source.email.isNotEmpty() -> source.email
    source.kind == "cloud" && source.model.isNotEmpty() -> app.modelName(source.model)
    else -> null
}

// The one in use only brings the chats back here.
private suspend fun use(app: XenonApp, source: Source) {
    when {
        !source.inUse -> choose(app, source)
        app.thinkingOn != null -> app.thinkOn(null)
    }
}

// choose has source answer: an account or a provider with the model it used
// last, else its default, and Go's saved key.
private suspend fun choose(app: XenonApp, source: Source) {
    val name = source.model.ifEmpty {
        app.pickedModel()?.takeIf { it.provider == source.provider }?.name ?: defaultModel(app, source.provider)
    }
    app.useModel(Model(source.provider, name, "", source.name))
}

private fun defaultModel(app: XenonApp, provider: String): String {
    val listed = app.providers.first { it.getString("id") == provider }
    return listed.optString("default_large_model_id").ifEmpty { listed.models().first().getString("id") }
}
