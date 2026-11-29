package dev.xenon.devices

import android.icu.text.ListFormatter
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.xenon.XenonApp
import dev.xenon.design.Look.Space
import dev.xenon.shared.R

// Shown puts who controls or watches this phone above content, each with its Stop.
@Composable
fun Shown(app: XenonApp, content: @Composable () -> Unit) {
    val by = XenonApp.own.controlledBy
    val watchers = XenonApp.watchers
    if (by.isEmpty() && watchers.isEmpty()) return content()
    Column(Modifier.fillMaxSize()) {
        Surface(color = MaterialTheme.colorScheme.secondaryContainer) {
            Column(Modifier.statusBarsPadding()) {
                if (by.isNotEmpty()) Shown(stringResource(R.string.control_controlled_by, app.network.labelOf(by)), stringResource(R.string.common_stop), app::stopControl)
                if (watchers.isNotEmpty()) {
                    val devices = ListFormatter.getInstance().format(watchers)
                    Shown(stringResource(R.string.share_showing_phone, devices), stringResource(R.string.share_stop_showing), app::stopShowing)
                }
            }
        }
        Box(Modifier.weight(1f).consumeWindowInsets(WindowInsets.statusBars)) { content() }
    }
}

@Composable
private fun Shown(text: String, stop: String, onStop: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = Space.l, end = Space.s), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        TextButton(onStop) { Text(stop) }
    }
}
