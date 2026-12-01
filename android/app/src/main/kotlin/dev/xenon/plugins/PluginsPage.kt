package dev.xenon.plugins

import androidx.compose.foundation.ExperimentalFoundationApi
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
import dev.xenon.chat.toolName
import dev.xenon.design.Look.Space
import dev.xenon.design.PageScaffold
import dev.xenon.design.tryTo
import dev.xenon.shared.R

// The programs xenon wrote to run here, each with what it uses and a switch;
// Remove is on a long press.
@Composable
fun PluginsPage(plugins: Plugins, back: () -> Unit) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var failed by remember { mutableStateOf<String?>(null) }
    fun tryTo(action: suspend () -> Unit) {
        failed = null
        scope.tryTo(context, { failed = it }, action)
    }
    LaunchedEffect(Unit) { tryTo { plugins.load() } }
    PageScaffold(stringResource(R.string.plugins_title), back) { padding ->
        LazyColumn(contentPadding = padding) {
            items(plugins.list, key = { it.name }) { plugin ->
                PluginRow(plugin, turn = { on -> tryTo { plugins.setOn(plugin, on) } }, remove = { tryTo { plugins.remove(plugin) } })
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

// Its title, what it does, what it uses and why its last run failed; a tap
// turns it on or off.
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PluginRow(plugin: Plugin, turn: (Boolean) -> Unit, remove: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Box {
        ListItem(
            headlineContent = { Text(plugin.title) },
            Modifier.combinedClickable(role = Role.Switch, onLongClick = { menu = true }) { turn(!plugin.on) },
            supportingContent = {
                Column {
                    Text(plugin.about)
                    Text(stringResource(R.string.plugins_uses, plugin.tools.joinToString(", ") { toolName(it) }))
                    if (plugin.problem.isNotEmpty()) {
                        Text(stringResource(R.string.plugins_failed, plugin.problem), color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            trailingContent = { Switch(plugin.on, onCheckedChange = null) },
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
