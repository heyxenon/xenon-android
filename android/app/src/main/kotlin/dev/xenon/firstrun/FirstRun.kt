package dev.xenon.firstrun

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import dev.xenon.XenonApp
import dev.xenon.model.AccountSignIn
import dev.xenon.model.Accounts
import dev.xenon.model.AnotherDevice
import dev.xenon.shared.R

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
    var elsewhere by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { runCatching { app.accounts.load() } }
    if (elsewhere) {
        AnotherDevice(app, back = { elsewhere = false }, settle)
        return
    }
    AccountSignIn(app, Accounts.CHATGPT, settle)
    OutlinedButton(onClick = otherWays, Modifier.fillMaxWidth()) { Text(stringResource(R.string.start_other_ways)) }
    OutlinedButton(onClick = { elsewhere = true }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.start_join_other)) }
    TextButton(onClick = settle) { Text(stringResource(R.string.start_later)) }
}

@Composable
fun Quiet(words: String) {
    Text(words, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
}
