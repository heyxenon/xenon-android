package dev.xenon.plugins

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.xenon.XenonApp
import dev.xenon.chat.Chats
import dev.xenon.design.Heading
import dev.xenon.design.Look.Space
import dev.xenon.design.PageScaffold
import dev.xenon.design.tryTo
import dev.xenon.said
import dev.xenon.shared.R
import kotlinx.coroutines.launch

// Every device's plugins, this phone's first, as a card each, under Pause all. A plugin's row has its switch; a tap opens it.
// label names a device as the Devices page does.
@Composable
fun PluginsPage(
    plugins: Plugins,
    chats: Chats,
    label: (device: String) -> String,
    back: () -> Unit,
    openPermissions: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var failed by remember { mutableStateOf<String?>(null) }
    var opened by rememberSaveable { mutableStateOf<String?>(null) }

    fun attempt(action: suspend () -> Unit) {
        failed = null
        scope.tryTo(context, { failed = it }, action)
    }
    // Each of Go's "plugins" events loads every device's again, as it opens too.
    LaunchedEffect(plugins.told) { attempt { plugins.loadEverywhere() } }
    val shown =
        plugins.everywhere.firstNotNullOfOrNull { at ->
            at.plugins.firstOrNull { key(at, it) == opened }?.let { at to it }
        }
    if (shown != null) {
        val (at, plugin) = shown
        val seeChats =
            chats.list.firstOrNull {
                at.here && plugin.prompt.isNotEmpty() && it.title == plugin.title
            }
        return PluginPage(
            plugins,
            at,
            plugin,
            failed,
            ::attempt,
            ask = {
                chats.startWith(it)
                back()
            },
            seeChats = seeChats?.let { chat ->
                {
                    scope.launch { chats.show(chat.id) }
                    back()
                }
            },
            openPermissions = openPermissions
        ) { opened = null }
    }
    PageScaffold(stringResource(R.string.plugins_title), back) { padding ->
        LazyColumn(contentPadding = padding) {
            item { PauseAll(plugins.paused) { on -> attempt { plugins.pause(on) } } }
            for (at in plugins.everywhere.filter {
                it.plugins.isNotEmpty() || it.problem.isNotEmpty()
            }) {
                val name = if (at.here) XenonApp.own.label else label(at.device)
                item(key = at.device) {
                    DeviceCard(plugins, at, name, ::attempt) { opened = key(at, it) }
                }
            }
            if (plugins.everywhere.all { it.plugins.isEmpty() }) {
                item {
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.plugins_none)) },
                        supportingContent = { Text(stringResource(R.string.plugins_none_how)) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                    )
                }
            }
            failed?.let {
                item {
                    Text(it, Modifier.padding(Space.l), color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

private fun key(at: DevicePlugins, plugin: Plugin) = "${at.device}/${plugin.name}"

// Pause all stops the plugins on every device, but for Run now.
@Composable
private fun PauseAll(paused: Boolean, pause: (Boolean) -> Unit) = Card {
    ListItem(
        headlineContent = { Text(stringResource(R.string.plugins_pause_all)) },
        Modifier.toggleable(paused, role = Role.Switch, onValueChange = pause),
        supportingContent =
            if (paused) ({ Text(stringResource(R.string.plugins_paused_all)) }) else null,
        trailingContent = { Switch(paused, onCheckedChange = null) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
    )
}

// The device's name over its plugins, or over why they can't be listed.
@Composable
private fun DeviceCard(
    plugins: Plugins,
    at: DevicePlugins,
    name: String,
    tryTo: (suspend () -> Unit) -> Unit,
    open: (Plugin) -> Unit
) {
    val context = LocalContext.current
    Heading(name)
    val why = context.said(at.problem)
    if (why.isNotEmpty()) {
        Text(
            why,
            Modifier.padding(horizontal = Space.l),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    if (at.plugins.isEmpty()) return
    Card {
        for (plugin in at.plugins) PluginRow(plugins, at, plugin, tryTo) { open(plugin) }
    }
}

// What a plugin is called, whether it thinks, and one line of how it stands; the switch turns it on or off.
@Composable
private fun PluginRow(
    plugins: Plugins,
    at: DevicePlugins,
    plugin: Plugin,
    tryTo: (suspend () -> Unit) -> Unit,
    open: () -> Unit
) {
    val context = LocalContext.current
    val lacking = lacking(context, at, plugin)
    val needsFix = lacking != null || plugin.problem.isNotEmpty()
    val switch = reviewedSwitch(plugins, at, plugin, tryTo)
    ListItem(
        headlineContent = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(Space.s),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(plugin.title, Modifier.weight(1f, fill = false))
                if (plugin.prompt.isNotEmpty()) Thinks()
            }
        },
        Modifier.clickable(onClick = open),
        supportingContent = {
            Text(
                summary(context, plugins.paused, lacking, plugin),
                color = if (needsFix &&
                    !plugins.paused
                ) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        },
        leadingContent = { Badge(glyph(plugin), needsFix) },
        trailingContent = {
            Switch(plugin.on, onCheckedChange = switch)
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
    )
}

@Composable
private fun Thinks() = Text(
    stringResource(R.string.plugins_thinks),
    Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape).padding(
        horizontal = Space.s
    ),
    style = MaterialTheme.typography.labelSmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant
)

// The trigger's icon, ringed in red while something needs fixing.
@Composable
internal fun Badge(icon: Int, needsFix: Boolean, size: Int = 40) {
    val ring = if (needsFix) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline
    Box(
        Modifier.size(size.dp).background(
            MaterialTheme.colorScheme.surfaceContainerHigh,
            CircleShape
        ).border(2.dp, ring, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(painterResource(icon), null, Modifier.size((size / 2).dp))
    }
}

// Card groups rows like the Model page's lists, on a surface of their own.
@Composable
internal fun Card(content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.padding(horizontal = Space.l).fillMaxWidth().clip(RoundedCornerShape(16.dp))
        .background(
            MaterialTheme.colorScheme.surfaceContainerHigh
        ),
    content = content
)
