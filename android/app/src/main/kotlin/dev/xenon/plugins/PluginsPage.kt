package dev.xenon.plugins

import android.content.Context
import android.text.format.DateUtils
import androidx.annotation.StringRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import dev.xenon.chat.toolName
import dev.xenon.design.Heading
import dev.xenon.design.Look.Space
import dev.xenon.design.PageScaffold
import dev.xenon.design.tryTo
import dev.xenon.permissions.exactAlarms
import dev.xenon.permissions.locationAlways
import dev.xenon.permissions.nearbyDevices
import dev.xenon.said
import dev.xenon.shared.R
import dev.xenon.tools.notices.NoticeListener
import java.time.Instant

// Every device's plugins, this phone's first, each with a switch. A tap shows a plugin's last runs; Run now and Remove are on a long press.
// label names a device as the Devices page does.
@Composable
fun PluginsPage(plugins: Plugins, label: (device: String) -> String, back: () -> Unit, openPermissions: () -> Unit) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var failed by remember { mutableStateOf<String?>(null) }
    fun attempt(action: suspend () -> Unit) {
        failed = null
        scope.tryTo(context, { failed = it }, action)
    }
    // Each of Go's "plugins" events loads every device's again, as it opens too.
    LaunchedEffect(plugins.told) { attempt { plugins.loadEverywhere() } }
    PageScaffold(stringResource(R.string.plugins_title), back) { padding ->
        LazyColumn(contentPadding = padding) {
            item { PauseAll(plugins.paused) { on -> attempt { plugins.pause(on) } } }
            for (at in plugins.everywhere.filter { it.plugins.isNotEmpty() || !it.online || it.problem.isNotEmpty() }) {
                val name = label(at.device)
                item(key = at.device) { DeviceHeading(at, name) }
                items(at.plugins, key = { "${at.device}/${it.name}" }) { plugin ->
                    PluginRow(plugins, at, name, plugin, ::attempt, openPermissions)
                }
            }
            if (plugins.everywhere.all { it.plugins.isEmpty() }) {
                item {
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.plugins_none)) },
                        supportingContent = { Text(stringResource(R.string.plugins_none_how)) },
                    )
                }
            }
            failed?.let { item { Text(it, Modifier.padding(horizontal = Space.l), color = MaterialTheme.colorScheme.error) } }
        }
    }
}

// Pause all stops the plugins on every device, but for Run now.
@Composable
private fun PauseAll(paused: Boolean, pause: (Boolean) -> Unit) {
    ListItem(
        headlineContent = { Text(stringResource(R.string.plugins_pause_all)) },
        Modifier.toggleable(paused, role = Role.Switch, onValueChange = pause),
        trailingContent = { Switch(paused, onCheckedChange = null) },
    )
}

// The device's name, and why its plugins can't be listed, if they can't.
@Composable
private fun DeviceHeading(at: DevicePlugins, name: String) {
    val context = LocalContext.current
    Heading(name)
    val why = if (!at.online) stringResource(R.string.plugins_away, name) else context.said(at.problem)
    if (why.isNotEmpty()) Text(why, Modifier.padding(horizontal = Space.l), color = MaterialTheme.colorScheme.onSurfaceVariant)
}

// What the plugin does, what sets it off, how its last run went and what it
// waits for; a tap opens its last runs, and the switch turns it on or off.
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PluginRow(plugins: Plugins, at: DevicePlugins, device: String, plugin: Plugin, tryTo: (suspend () -> Unit) -> Unit, openPermissions: () -> Unit) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    var menu by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf(false) }
    Box {
        ListItem(
            headlineContent = { Text(plugin.title) },
            Modifier.combinedClickable(onLongClick = { menu = true }) { open = !open },
            supportingContent = {
                Column {
                    Text(kindLine(plugins.paused, device.takeIf { !at.here }, plugin).joinToString(" · "))
                    Text(plugin.about)
                    if (plugin.prompt.isNotEmpty()) {
                        Text("“${plugin.prompt}”", maxLines = 3, overflow = TextOverflow.Ellipsis)
                    } else {
                        Text(stringResource(R.string.plugins_uses, plugin.tools.joinToString(", ") { toolName(it) }))
                    }
                    Text(plugin.ran?.let { stringResource(R.string.plugins_ran, shortTime(context, it)) } ?: stringResource(R.string.plugins_never_ran))
                    if (plugin.problem.isNotEmpty()) {
                        Text(stringResource(R.string.plugins_failed, context.said(plugin.problem)), color = colors.error)
                    }
                    // Only this phone's permissions can be seen and opened here.
                    if (at.here) {
                        plugin.triggers.mapNotNull { needed(context, it) }.distinct().forEach { permission ->
                            Text(
                                stringResource(R.string.plugins_needs, stringResource(permission)),
                                Modifier.clickable(role = Role.Button, onClick = openPermissions),
                                color = colors.primary,
                            )
                        }
                    }
                    if (open) Runs(plugins, at, plugin, tryTo)
                }
            },
            trailingContent = { Switch(plugin.on, onCheckedChange = { on -> tryTo { plugins.setOn(at, plugin, on) } }) },
        )
        DropdownMenu(menu, { menu = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.plugins_run_now)) },
                onClick = {
                    menu = false
                    tryTo { plugins.run(at, plugin) }
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.common_remove), color = colors.error) },
                onClick = {
                    menu = false
                    tryTo { plugins.remove(at, plugin) }
                },
            )
        }
    }
}

// kindLine is whether all are paused, the device it is on elsewhere, whether it thinks or runs code, and what sets it off.
@Composable
private fun kindLine(paused: Boolean, elsewhere: String?, plugin: Plugin) = listOfNotNull(
    stringResource(R.string.plugins_paused).takeIf { paused },
    elsewhere?.let { stringResource(R.string.plugins_on_device, it) },
    stringResource(if (plugin.prompt.isNotEmpty()) R.string.plugins_thinks else R.string.plugins_runs_code),
) + plugin.triggers.map { stringResource(triggerWord(it)) }

// Runs loads the plugin's last runs as it opens: one line each, newest first, with why and the tools it used.
@Composable
private fun Runs(plugins: Plugins, at: DevicePlugins, plugin: Plugin, tryTo: (suspend () -> Unit) -> Unit) {
    val context = LocalContext.current
    var runs by remember { mutableStateOf<List<Ran>?>(null) }
    LaunchedEffect(Unit) { tryTo { runs = plugins.runs(at, plugin) } }
    Text(stringResource(R.string.plugins_runs), Modifier.padding(top = Space.s), style = MaterialTheme.typography.labelLarge)
    val shown = runs ?: return
    if (shown.isEmpty()) Text(stringResource(R.string.plugins_never_ran))
    for (ran in shown) {
        Text(stringResource(outcomeWord(ran.outcome), shortTime(context, ran.at)), Modifier.padding(top = Space.xs))
        if (ran.why.isNotEmpty()) Text(context.said(ran.why))
        if (ran.tools.isNotEmpty()) Text(stringResource(R.string.plugins_uses, ran.tools.joinToString(", ") { toolName(it) }))
    }
}

@StringRes
private fun outcomeWord(outcome: String) = when (outcome) {
    "ran" -> R.string.plugins_run_ran
    "late" -> R.string.plugins_run_late
    "skipped" -> R.string.plugins_run_skipped
    "failed" -> R.string.plugins_run_failed
    "refused" -> R.string.plugins_run_refused
    else -> R.string.plugins_run_ran // an outcome this app doesn't know yet, followed by its why
}

@StringRes
private fun triggerWord(trigger: When) = if (trigger.at.isNotEmpty()) R.string.plugins_on_time else when (trigger.on) {
    "notice" -> R.string.plugins_on_notice
    "notice_removed" -> R.string.plugins_on_notice_removed
    "reply" -> R.string.plugins_on_reply
    "signal" -> R.string.plugins_on_signal
    "motion" -> R.string.plugins_on_motion
    "presence" -> R.string.plugins_on_presence
    "power" -> R.string.plugins_on_power
    "screen" -> R.string.plugins_on_screen
    "place" -> R.string.plugins_on_place
    "bluetooth" -> R.string.plugins_on_bluetooth
    "focus" -> R.string.plugins_on_focus
    else -> R.string.plugins_on_run
}

// needed is the title of the permission a trigger waits for, while it's off.
@StringRes
private fun needed(context: Context, trigger: When): Int? {
    val (title, accesses) = when {
        trigger.at.isNotEmpty() -> R.string.permissions_exact_alarms to exactAlarms(context)
        trigger.on in listOf("notice", "notice_removed", "focus") -> R.string.permissions_notices to listOf(NoticeListener.access(context))
        trigger.on == "place" -> R.string.permissions_location_always to locationAlways()
        trigger.on == "bluetooth" -> R.string.permissions_nearby_devices to nearbyDevices()
        else -> return null
    }
    return title.takeIf { accesses.any { !it.granted(context) } }
}

private fun shortTime(context: Context, time: Instant) =
    DateUtils.formatDateTime(context, time.toEpochMilli(), DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_ALL)
