package dev.xenon.model

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import dev.xenon.Peer
import dev.xenon.XenonApp
import dev.xenon.design.Look.Space
import dev.xenon.design.tryTo
import dev.xenon.shared.R

// AnotherDevice lists the network's devices, to think on one that answers.
@Composable
fun AnotherDevice(app: XenonApp) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var failed by remember { mutableStateOf<String?>(null) }

    fun use(peer: Peer) {
        failed = null
        scope.tryTo(context, { failed = it }) { app.thinkOn(peer.name) }
    }
    val devices = devices(app)
    if (devices.isNotEmpty()) {
        Group(null) {
            Rows(devices) { peer ->
                val answers = peer.model.isNotEmpty()
                val detail = when {
                    !peer.online -> stringResource(R.string.devices_status_offline)
                    answers -> app.modelName(peer.model)
                    else -> stringResource(R.string.model_none)
                }
                val mark = if (peer.name == app.thinkingOn) ChoiceMark.Chosen else ChoiceMark.None
                ChoiceRow(
                    peer.label,
                    detail,
                    mark,
                    device = peer.kind,
                    online = peer.online,
                    enabled = peer.online && answers
                ) { use(peer) }
            }
        }
    }
    val quiet = Modifier.padding(horizontal = Space.l, vertical = Space.s)
    if (devices.isEmpty()) {
        Text(
            stringResource(R.string.devices_alone),
            quiet,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    failed?.let { Text(it, quiet, color = MaterialTheme.colorScheme.error) }
    Caption(stringResource(R.string.model_another_about))
}

// Every device running xenon online, those that answer first, and the one
// thought on even while it's offline.
private fun devices(app: XenonApp) = app.network.peers
    .filter { (it.online && it.platform.isNotEmpty()) || it.name == app.thinkingOn }
    .sortedBy { it.model.isEmpty() }
