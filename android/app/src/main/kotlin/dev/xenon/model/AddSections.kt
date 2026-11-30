package dev.xenon.model

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import dev.xenon.Model
import dev.xenon.XenonApp
import dev.xenon.design.Look.Space
import dev.xenon.design.tryTo
import dev.xenon.said
import dev.xenon.shared.R
import kotlinx.coroutines.launch

// AddSections is the ways to add a model, each opening on its own: signing in
// to ChatGPT until it's signed in, a cloud service's API key, or a model to
// download and run on this phone.
@Composable
fun AddSections(app: XenonApp) {
    var sheet by rememberSaveable { mutableStateOf<AddSheet?>(null) }
    val close = { sheet = null }
    val chatGPT = app.accounts.list.find { it.provider == Accounts.CHATGPT && it.email.isEmpty() }
    Group(stringResource(R.string.model_add_model)) {
        if (chatGPT != null) {
            SignInRow(app, chatGPT)
            RowDivider()
        }
        ChoiceRow(stringResource(R.string.model_use_key), null, ChoiceMark.None, icon = R.drawable.icon_key, trailing = { Chevron() }) {
            sheet = AddSheet.Key
        }
        RowDivider()
        ChoiceRow(stringResource(R.string.model_download), null, ChoiceMark.None, icon = R.drawable.icon_download, trailing = { Chevron() }) {
            sheet = AddSheet.Download
        }
    }
    when (sheet) {
        AddSheet.Key -> Sheet(stringResource(R.string.model_use_key), close) {
            Column(Modifier.padding(horizontal = Space.l), verticalArrangement = Arrangement.spacedBy(Space.m)) { KeyForm(app, close) }
        }
        AddSheet.Download -> Sheet(stringResource(R.string.model_download), close) { DownloadList(app) }
        null -> {}
    }
}

private enum class AddSheet { Key, Download }

@Composable
private fun Chevron() = Icon(painterResource(R.drawable.icon_chevron_right), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)

// Sheet is a way to add a model, over the page.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Sheet(title: String, close: () -> Unit, content: @Composable () -> Unit) {
    ModalBottomSheet(close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Text(title, Modifier.padding(start = Space.l, end = Space.l, bottom = Space.m), style = MaterialTheme.typography.titleLarge)
        Column(Modifier.verticalScroll(rememberScrollState()).imePadding().padding(bottom = Space.xl)) { content() }
    }
}

// SignInRow signs in to ChatGPT with its plan in the browser, which needs no
// key, then answers with its first model.
@Composable
private fun SignInRow(app: XenonApp, account: Account) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var cancelled by remember { mutableStateOf(false) }
    var failed by rememberSaveable { mutableStateOf<String?>(null) }
    fun signIn() {
        failed = null
        cancelled = false
        scope.tryTo(context, { if (!cancelled) failed = it }) {
            val signedIn = app.accounts.signIn(account.provider)
            val model = signedIn.email.takeIf { it.isNotEmpty() }?.let { firstModel(app, account.provider) }
            if (model != null) {
                app.useModel(model)
            } else if (!cancelled) {
                failed = signedIn.problem.ifEmpty { null }?.let { context.said(it) } ?: context.getString(R.string.account_sign_in_failed, account.name)
            }
        }
    }
    val signingIn = app.accounts.signingIn != null
    ChoiceRow(
        stringResource(R.string.account_sign_in_with, account.name),
        if (signingIn) stringResource(R.string.account_waiting_for, account.name) else failed,
        ChoiceMark.None,
        icon = R.drawable.icon_person,
        failed = !signingIn && failed != null,
        enabled = !signingIn,
        trailing = {
            if (signingIn) {
                TextButton({
                    cancelled = true
                    scope.launch { runCatching { app.accounts.cancel(account.provider) } }
                }) { Text(stringResource(R.string.common_cancel)) }
            } else {
                Chevron()
            }
        },
        onClick = ::signIn,
    )
}

// The first model the account's plan offers, which Go lists only once it's signed in.
private suspend fun firstModel(app: XenonApp, provider: String): Model? {
    app.loadModels()
    val first = firstModelOf(app, provider) ?: return null
    return Model(provider, first, "", app.providers.first { it.getString("id") == provider }.getString("name"))
}
