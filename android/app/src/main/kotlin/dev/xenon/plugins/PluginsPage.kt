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
import dev.xenon.design.Look.Space
import dev.xenon.design.PageScaffold
import dev.xenon.design.tryTo
import dev.xenon.permissions.locationAlways
import dev.xenon.permissions.nearbyDevices
import dev.xenon.said
import dev.xenon.shared.R
import dev.xenon.tools.notices.NoticeListener
import java.time.Instant

// The programs xenon wrote to run here, each with a switch; Run now and Remove are on a long press.
@Composable
fun PluginsPage(plugins: Plugins, back: () -> Unit, openPermissions: () -> Unit) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var failed by remember { mutableStateOf<String?>(null) }
    fun attempt(action: suspend () -> Unit) {
        failed = null
        scope.tryTo(context, { failed = it }, action)
    }
    LaunchedEffect(Unit) { attempt { plugins.load() } }
    PageScaffold(stringResource(R.string.plugins_title), back) { padding ->
        LazyColumn(contentPadding = padding) {
            items(plugins.list, key = { it.name }) { plugin ->
                PluginRow(
                    plugin,
                    turn = { on -> attempt { plugins.setOn(plugin, on) } },
                    run = { attempt { plugins.run(plugin) } },
                    remove = { attempt { plugins.remove(plugin) } },
                    openPermissions = openPermissions,
                )
            }
            if (plugins.list.isEmpty()) {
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

// What the plugin does, what sets it off, how its last run went and what it waits for; a tap turns it on or off.
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PluginRow(plugin: Plugin, turn: (Boolean) -> Unit, run: () -> Unit, remove: () -> Unit, openPermissions: () -> Unit) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    var menu by remember { mutableStateOf(false) }
    Box {
        ListItem(
            headlineContent = { Text(plugin.title) },
            Modifier.combinedClickable(role = Role.Switch, onLongClick = { menu = true }) { turn(!plugin.on) },
            supportingContent = {
                Column {
                    Text(plugin.about)
                    val how = stringResource(if (plugin.prompt.isNotEmpty()) R.string.plugins_thinks else R.string.plugins_runs_code)
                    Text((listOf(how) + plugin.triggers.map { stringResource(triggerWord(it)) }).joinToString(" · "))
                    if (plugin.prompt.isNotEmpty()) {
                        Text("“${plugin.prompt}”", maxLines = 3, overflow = TextOverflow.Ellipsis)
                    } else {
                        Text(stringResource(R.string.plugins_uses, plugin.tools.joinToString(", ") { toolName(it) }))
                    }
                    Text(plugin.ran?.let { stringResource(R.string.plugins_ran, shortTime(context, it)) } ?: stringResource(R.string.plugins_never_ran))
                    if (plugin.problem.isNotEmpty()) {
                        Text(stringResource(R.string.plugins_failed, context.said(plugin.problem)), color = colors.error)
                    }
                    plugin.triggers.mapNotNull { needed(context, it.on) }.distinct().forEach { permission ->
                        Text(
                            stringResource(R.string.plugins_needs, stringResource(permission)),
                            Modifier.clickable(role = Role.Button, onClick = openPermissions),
                            color = colors.primary,
                        )
                    }
                }
            },
            trailingContent = { Switch(plugin.on, onCheckedChange = null) },
        )
        DropdownMenu(menu, { menu = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.plugins_run_now)) },
                onClick = {
                    menu = false
                    run()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.common_remove), color = colors.error) },
                onClick = {
                    menu = false
                    remove()
                },
            )
        }
    }
}

@StringRes
private fun triggerWord(trigger: When) = if (trigger.at.isNotEmpty()) R.string.plugins_on_time else when (trigger.on) {
    "notice" -> R.string.plugins_on_notice
    "notice_removed" -> R.string.plugins_on_notice_removed
    "reply" -> R.string.plugins_on_reply
    "power" -> R.string.plugins_on_power
    "screen" -> R.string.plugins_on_screen
    "place" -> R.string.plugins_on_place
    "bluetooth" -> R.string.plugins_on_bluetooth
    "focus" -> R.string.plugins_on_focus
    else -> R.string.plugins_on_run
}

// needed is the title of the permission an event waits for, while it's off.
@StringRes
private fun needed(context: Context, on: String): Int? {
    val (title, accesses) = when (on) {
        "notice", "notice_removed", "focus" -> R.string.permissions_notices to listOf(NoticeListener.access(context))
        "place" -> R.string.permissions_location_always to locationAlways()
        "bluetooth" -> R.string.permissions_nearby_devices to nearbyDevices()
        else -> return null
    }
    return title.takeIf { accesses.any { !it.granted(context) } }
}

private fun shortTime(context: Context, time: Instant) =
    DateUtils.formatDateTime(context, time.toEpochMilli(), DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_ALL)
