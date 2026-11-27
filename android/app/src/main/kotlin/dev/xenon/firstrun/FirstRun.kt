package dev.xenon.firstrun

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import dev.xenon.model.Accounts
import dev.xenon.said
import dev.xenon.shared.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

// The first run is two screens: join the network, then who answers. It ends
// once who answers is settled, which leads on to the permissions.
@Composable
fun FirstRun(app: XenonApp, otherWays: () -> Unit) {
    val (error, link, name) = app.network
    when {
        error != null -> JoinFailed(error, app::rejoin)
        link != null && name == null -> SignIn(link)
        name == null -> Joining()
        else -> Opening {
            Title(stringResource(R.string.model_who_answers))
            WhoAnswers(app, otherWays, app::welcome)
        }
    }
}

// ChatGPT comes first, as most people already pay for it.
@Composable
private fun WhoAnswers(app: XenonApp, otherWays: () -> Unit, settle: () -> Unit) {
    val scope = rememberCoroutineScope()
    val name = app.accounts.list.find { it.provider == Accounts.CHATGPT }?.name
    var failed by rememberSaveable { mutableStateOf<String?>(null) }
    var elsewhere by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { runCatching { app.accounts.load() } }
    if (elsewhere) {
        Elsewhere(app, back = { elsewhere = false }, settle)
        return
    }
    if (name != null && app.accounts.signingIn != null) {
        Busy(stringResource(R.string.account_waiting_for, name))
        OutlinedButton(onClick = { scope.launch { runCatching { app.accounts.cancel(Accounts.CHATGPT) } } }) {
            Text(stringResource(R.string.common_cancel))
        }
        return
    }
    if (name != null) failed?.let { why ->
        Text(stringResource(R.string.account_sign_in_failed, name), color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
        if (why.isNotEmpty()) Quiet(said(why))
    }
    if (name != null) Button(
        onClick = {
            failed = null
            scope.launch {
                try {
                    val account = app.accounts.signIn(Accounts.CHATGPT)
                    val model = account.email.takeIf { it.isNotEmpty() }?.let { app.accounts.firstModel(Accounts.CHATGPT) }
                    if (model == null) {
                        failed = account.problem
                    } else {
                        app.useModel(model)
                        settle()
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    failed = e.message.orEmpty()
                }
            }
        },
        Modifier.fillMaxWidth(),
    ) { Text(stringResource(if (failed != null) R.string.common_try_again else R.string.account_continue_with, name)) }
    OutlinedButton(onClick = otherWays, Modifier.fillMaxWidth()) { Text(stringResource(R.string.start_other_ways)) }
    OutlinedButton(onClick = { elsewhere = true }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.start_join_other)) }
    TextButton(onClick = settle) { Text(stringResource(R.string.start_later)) }
}

// Elsewhere lists the devices that answer with a model of their own, for this phone to think on.
@Composable
private fun Elsewhere(app: XenonApp, back: () -> Unit, settle: () -> Unit) {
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

@Composable
private fun Quiet(words: String) {
    Text(words, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
}
