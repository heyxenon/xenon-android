package dev.xenon.model

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import dev.xenon.XenonApp
import dev.xenon.design.said
import dev.xenon.firstrun.Busy
import dev.xenon.firstrun.Quiet
import dev.xenon.said
import dev.xenon.shared.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

// AccountSignIn is "Continue with" an account, such as ChatGPT: it signs in
// in the browser, has the account's first model answer, then calls done.
@Composable
fun AccountSignIn(app: XenonApp, provider: String, done: () -> Unit) {
    val scope = rememberCoroutineScope()
    val name = app.accounts.list.find { it.provider == provider }?.name
    var failed by rememberSaveable { mutableStateOf<String?>(null) }
    if (name != null && app.accounts.signingIn != null) {
        Busy(stringResource(R.string.account_waiting_for, name))
        OutlinedButton(onClick = { scope.launch { runCatching { app.accounts.cancel(provider) } } }) {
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
                    val account = app.accounts.signIn(provider)
                    val model = account.email.takeIf { it.isNotEmpty() }?.let { app.accounts.firstModel(provider) }
                    if (model == null) {
                        failed = account.problem
                    } else {
                        app.useModel(model)
                        done()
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
}
