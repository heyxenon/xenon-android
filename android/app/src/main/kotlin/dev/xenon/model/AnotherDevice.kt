package dev.xenon.model

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import dev.xenon.XenonApp
import dev.xenon.design.said
import dev.xenon.firstrun.Quiet
import dev.xenon.said
import dev.xenon.shared.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

// AnotherDevice lists the devices that answer with a model of their own, for this phone to think on.
@Composable
fun AnotherDevice(app: XenonApp, back: () -> Unit, settle: () -> Unit) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var failed by rememberSaveable { mutableStateOf<String?>(null) }
    val answering = app.network.peers.filter { it.online && it.model.isNotEmpty() }
    if (answering.isEmpty()) Quiet(stringResource(R.string.start_none_answers))
    for (peer in answering) {
        OutlinedButton(
            onClick = {
                failed = null
                scope.launch {
                    try {
                        app.thinkOn(peer.name)
                        settle()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        failed = context.said(e.message.orEmpty())
                    }
                }
            },
            Modifier.fillMaxWidth(),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.start_use_ai_on, peer.label))
                Text(peer.model, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
    failed?.let { Text(it, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center) }
    OutlinedButton(onClick = back) { Text(stringResource(R.string.common_back)) }
}
