package dev.xenon.plugins

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import dev.xenon.chat.toolName
import dev.xenon.design.Look.Space
import dev.xenon.shared.R

// reviewedSwitch is what a plugin's switch does: off at once, on only after
// Review, as a store build turns on only the code or prompt the person saw.
@Composable
fun reviewedSwitch(
    plugins: Plugins,
    at: DevicePlugins,
    plugin: Plugin,
    tryTo: (suspend () -> Unit) -> Unit
): (Boolean) -> Unit {
    var reviewing by remember { mutableStateOf(false) }
    if (reviewing) {
        Review(plugin, close = { reviewing = false }) {
            reviewing = false
            tryTo { plugins.setOn(at, plugin, true) }
        }
    }
    return { on -> if (on) reviewing = true else tryTo { plugins.setOn(at, plugin, false) } }
}

// Review shows what a plugin does before it goes on: what sets it off, its
// code or prompt, and the tools it may use, saying so when they type and tap
// on other devices.
@Composable
private fun Review(plugin: Plugin, close: () -> Unit, turnOn: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = close,
        title = { Text(stringResource(R.string.plugins_review_title, plugin.title)) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Space.s)
            ) {
                Text(plugin.triggers.joinToString(" · ") { context.getString(triggerWord(it)) })
                val code = plugin.code.isNotEmpty()
                Heading(if (code) R.string.plugins_review_code else R.string.plugins_review_prompt)
                Text(
                    if (code) plugin.code else plugin.prompt,
                    fontFamily = if (code) FontFamily.Monospace else null,
                    style = MaterialTheme.typography.bodySmall
                )
                Heading(R.string.plugins_review_tools)
                Text(plugin.tools.joinToString(", ") { toolName(it) })
                if (plugin.tools.any { it.startsWith("bluetooth_") || it == "use_device" }) {
                    Text(stringResource(R.string.plugins_review_presses))
                }
                Text(
                    stringResource(R.string.plugins_review_changed),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = turnOn) { Text(stringResource(R.string.common_turn_on)) }
        },
        dismissButton = {
            TextButton(onClick = close) { Text(stringResource(R.string.common_cancel)) }
        }
    )
}

@Composable
private fun Heading(@StringRes title: Int) =
    Text(stringResource(title), style = MaterialTheme.typography.titleSmall)
