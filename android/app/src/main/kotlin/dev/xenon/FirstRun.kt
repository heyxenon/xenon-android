package dev.xenon

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import dev.xenon.design.Look.Space
import dev.xenon.design.XenonTheme
import dev.xenon.design.said
import dev.xenon.shared.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

// The network and who answers are on one screen; it ends once both are settled.
@Composable
fun FirstRun(app: XenonApp, otherWays: () -> Unit) {
    var settled by rememberSaveable { mutableStateOf(app.answers) }
    val joined = app.network.name != null
    LaunchedEffect(settled, joined) { if (settled && joined) app.welcome() }
    Opening {
        Text(stringResource(R.string.join_about_phone), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        TheNetwork(app.network, app::rejoin)
        HorizontalDivider(Modifier.padding(vertical = Space.s))
        if (settled) Settled(app) else WhoAnswers(app, otherWays) { settled = true }
    }
}

@Composable
private fun TheNetwork(network: Network, tryAgain: () -> Unit) {
    val (error, link, name) = network
    when {
        name != null -> Done(stringResource(R.string.devices_this, name))
        error != null -> {
            Text(stringResource(R.string.join_couldnt), style = MaterialTheme.typography.titleMedium)
            Quiet(said(error))
            OutlinedButton(onClick = tryAgain) { Text(stringResource(R.string.common_try_again)) }
        }
        link != null -> SignInHere(link)
        else -> Busy(stringResource(R.string.join_joining))
    }
}

// Signing in happens in the browser, so once it opens the screen says it waits for it.
@Composable
private fun SignInHere(link: String) {
    val browser = LocalUriHandler.current
    var opened by rememberSaveable { mutableStateOf(false) }
    Quiet(stringResource(R.string.join_how))
    Button(onClick = {
        browser.openUri(link)
        opened = true
    }) { Text(stringResource(R.string.join_sign_in)) }
    if (opened) Busy(stringResource(R.string.join_waiting))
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
    Quiet(stringResource(R.string.start_cloud_line))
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

// Settled shows who answers, while the network may still be joining.
@Composable
private fun Settled(app: XenonApp) {
    val saved = whoAnswers(app)
    if (saved != null) Done(saved) else Quiet(stringResource(R.string.model_nothing_answers))
}

@Composable
private fun Done(words: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
        Icon(painterResource(R.drawable.icon_check), null, Modifier.size(Space.l + Space.xs), tint = XenonTheme.colors.ok)
        Text(words, textAlign = TextAlign.Center)
    }
}

@Composable
private fun Quiet(words: String) {
    Text(words, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
}
