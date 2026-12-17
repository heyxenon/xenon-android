package dev.xenon.plugins

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import dev.xenon.chat.toolName
import dev.xenon.design.Look.Space
import dev.xenon.design.PageScaffold
import dev.xenon.said
import dev.xenon.shared.R

private const val RUNS_PAGE = 10

// A plugin on its own page: what it does, a card to fix what it lacks or how it failed, its switch, when it ran and comes next, its last runs, and Run now, Change and Remove.
// ask starts a new chat with the words drafted, and seeChats is null when there are no chats of the plugin to see.
@Composable
internal fun PluginPage(
    plugins: Plugins,
    at: DevicePlugins,
    plugin: Plugin,
    failed: String?,
    tryTo: (suspend () -> Unit) -> Unit,
    ask: (String) -> Unit,
    seeChats: (() -> Unit)?,
    openPermissions: () -> Unit,
    back: () -> Unit
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val lacking = lacking(context, at, plugin)
    var removing by remember { mutableStateOf(false) }
    PageScaffold(plugin.title, back) { padding ->
        Column(
            Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(Space.l),
            verticalArrangement = Arrangement.spacedBy(Space.l)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(Space.m),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Badge(glyph(plugin), lacking != null || plugin.problem.isNotEmpty(), size = 56)
                Text(plugin.about, style = MaterialTheme.typography.titleMedium)
            }
            if (lacking != null) {
                Fix(
                    stringResource(R.string.plugins_needs, stringResource(lacking)),
                    stringResource(R.string.permissions_title),
                    openPermissions
                )
            } else if (plugin.problem.isNotEmpty()) {
                Fix(
                    stringResource(R.string.plugins_failed, context.said(plugin.problem)),
                    stringResource(R.string.plugins_fix_in_chat)
                ) { ask(resources.getString(R.string.plugins_fix_ask, plugin.title)) }
            }
            failed?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Card {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.plugins_on)) },
                    Modifier.toggleable(plugin.on, role = Role.Switch) { on ->
                        tryTo { plugins.setOn(at, plugin, on) }
                    },
                    supportingContent = if (plugins.paused) {
                        (
                            {
                                Text(stringResource(R.string.plugins_paused_all))
                            }
                            )
                    } else {
                        null
                    },
                    trailingContent = { Switch(plugin.on, onCheckedChange = null) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                )
            }
            Facts(context, plugin)
            Runs(plugins, at, plugin, tryTo)
            seeChats?.let { see ->
                Card {
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.plugins_see_chats)) },
                        Modifier.clickable(role = Role.Button, onClick = see),
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                Button({ tryTo { plugins.run(at, plugin) } }) {
                    Text(stringResource(R.string.plugins_run_now))
                }
                OutlinedButton(
                    { ask(resources.getString(R.string.plugins_change_ask, plugin.title)) }
                ) { Text(stringResource(R.string.plugins_change)) }
            }
            TextButton({
                removing = true
            }) {
                Text(
                    stringResource(R.string.common_remove),
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
    if (removing) {
        AlertDialog(
            onDismissRequest = { removing = false },
            title = { Text(stringResource(R.string.plugins_remove_ask, plugin.title)) },
            text = { Text(stringResource(R.string.plugins_remove_text)) },
            confirmButton = {
                TextButton({
                    removing = false
                    tryTo { plugins.remove(at, plugin) }
                    back()
                }) {
                    Text(
                        stringResource(R.string.common_remove),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton({ removing = false }) { Text(stringResource(R.string.common_cancel)) }
            }
        )
    }
}

@Composable
private fun Fix(message: String, action: String, fix: () -> Unit) = Card {
    Column(Modifier.padding(Space.l), verticalArrangement = Arrangement.spacedBy(Space.m)) {
        Text(
            message,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.error
        )
        Button(fix, Modifier.align(Alignment.End)) { Text(action) }
    }
}

// What sets it off, what it does, when it last ran and comes next.
@Composable
private fun Facts(context: Context, plugin: Plugin) = Card {
    Column(Modifier.padding(Space.l), verticalArrangement = Arrangement.spacedBy(Space.s)) {
        Fact(plugin.triggers.joinToString(" · ") { context.getString(triggerWord(it)) })
        Fact(
            if (plugin.prompt.isNotEmpty()) {
                "“${plugin.prompt}”"
            } else {
                stringResource(
                    R.string.plugins_uses,
                    plugin.tools.joinToString(", ") { toolName(it) }
                )
            }
        )
        plugin.ran?.let { Fact(stringResource(R.string.plugins_ran, shortTime(context, it))) }
        plugin.next?.let { Fact(stringResource(R.string.plugins_next, shortTime(context, it))) }
    }
}

@Composable
private fun Fact(text: String) = Text(
    text,
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant
)

// Runs loads the plugin's last runs as it opens and when plugins change: ten, newest first, and Older runs shows ten more.
@Composable
private fun Runs(
    plugins: Plugins,
    at: DevicePlugins,
    plugin: Plugin,
    tryTo: (suspend () -> Unit) -> Unit
) {
    val context = LocalContext.current
    var runs by remember { mutableStateOf<List<Ran>?>(null) }
    var shown by rememberSaveable { mutableIntStateOf(RUNS_PAGE) }
    LaunchedEffect(plugins.told) { tryTo { runs = plugins.runs(at, plugin) } }
    val all = runs ?: return
    Card {
        Column(Modifier.padding(Space.l), verticalArrangement = Arrangement.spacedBy(Space.s)) {
            Text(stringResource(R.string.plugins_runs), style = MaterialTheme.typography.labelLarge)
            if (all.isEmpty()) Fact(stringResource(R.string.plugins_never_ran))
            for (ran in all.take(shown)) {
                Column {
                    Text(stringResource(outcomeWord(ran.outcome), shortTime(context, ran.at)))
                    if (ran.why.isNotEmpty()) Fact(context.said(ran.why))
                    if (ran.tools.isNotEmpty()) {
                        Fact(
                            stringResource(
                                R.string.plugins_uses,
                                ran.tools.joinToString(", ") { toolName(it) }
                            )
                        )
                    }
                }
            }
            if (all.size >
                shown
            ) {
                TextButton({ shown += RUNS_PAGE }) {
                    Text(stringResource(R.string.plugins_older_runs))
                }
            }
        }
    }
}
