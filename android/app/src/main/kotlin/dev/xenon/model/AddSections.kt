package dev.xenon.model

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import dev.xenon.Model
import dev.xenon.XenonApp
import dev.xenon.design.Busy
import dev.xenon.design.Heading
import dev.xenon.design.Look.Space
import dev.xenon.design.Picker
import dev.xenon.design.tryTo
import dev.xenon.models
import dev.xenon.said
import dev.xenon.shared.R
import kotlinx.coroutines.launch

// AddSections are the ways to add a model, each its own section: a ChatGPT
// plan until it's signed in, a model to run on this phone, or a cloud
// service's API key. cancel closes them, when there's a model already.
@Composable
fun AddSections(app: XenonApp, cancel: (() -> Unit)?, picked: () -> Unit) {
    if (cancel != null) Top(cancel)
    val chatGPT = app.accounts.list.find { it.provider == Accounts.CHATGPT && it.email.isEmpty() }
    if (chatGPT != null) {
        Section(null) { AccountButton(app, chatGPT, picked) }
        Or()
    }
    OnThisPhone(app, picked)
    Section(stringResource(R.string.model_key)) { KeyForm(app, picked) }
}

// The models xenon offers to run on this phone that aren't here yet: one tap
// answers with it, which downloads and starts it, and its row in the list
// above shows how far along it is.
@Composable
private fun OnThisPhone(app: XenonApp, picked: () -> Unit) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var failed by remember { mutableStateOf<String?>(null) }
    val here = app.sources.list.filter { it.kind == LOCAL }.map { it.model }
    val models = app.providers.find { it.getString("id") == LOCAL }?.models().orEmpty().filter { it.getString("id") !in here }
    if (models.isEmpty()) return
    Heading(stringResource(R.string.model_download))
    for (model in models) {
        ChoiceRow(model.getString("name"), null, ChoiceMark.None) {
            failed = null
            scope.tryTo(context, { failed = it }) {
                app.useModel(Model(LOCAL, model.getString("id"), "", model.getString("name")))
                picked()
            }
        }
    }
    Text(
        stringResource(R.string.model_local_about),
        Modifier.padding(horizontal = Space.l),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    failed?.let { Text(it, Modifier.padding(horizontal = Space.l), color = MaterialTheme.colorScheme.error) }
}

// LOCAL is Go's provider for the models that run on this phone.
private const val LOCAL = "local"

// Add a model, with Cancel.
@Composable
private fun Top(cancel: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = Space.l, end = Space.s, top = Space.l), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.model_add_model), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        TextButton(cancel) { Text(stringResource(R.string.common_cancel)) }
    }
}

@Composable
private fun Section(title: String?, content: @Composable ColumnScope.() -> Unit) {
    if (title != null) Heading(title)
    Column(Modifier.padding(horizontal = Space.l, vertical = Space.s), verticalArrangement = Arrangement.spacedBy(Space.m), content = content)
}

// A line with "or" in its middle, between two ways.
@Composable
private fun Or() {
    Row(
        Modifier.padding(horizontal = Space.l, vertical = Space.s),
        horizontalArrangement = Arrangement.spacedBy(Space.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HorizontalDivider(Modifier.weight(1f))
        Text(stringResource(R.string.common_or), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        HorizontalDivider(Modifier.weight(1f))
    }
}

// Continue with ChatGPT: signs in with its plan in the browser, which needs
// no key, then answers with its first model.
@Composable
private fun AccountButton(app: XenonApp, account: Account, picked: () -> Unit) {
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
                picked()
            } else if (!cancelled) {
                failed = signedIn.problem.ifEmpty { null }?.let { context.said(it) } ?: context.getString(R.string.account_sign_in_failed, account.name)
            }
        }
    }
    if (app.accounts.signingIn != null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Busy(stringResource(R.string.account_waiting_for, account.name))
            Spacer(Modifier.weight(1f))
            TextButton({
                cancelled = true
                scope.launch { runCatching { app.accounts.cancel(account.provider) } }
            }) { Text(stringResource(R.string.common_cancel)) }
        }
    } else {
        Button(::signIn, Modifier.fillMaxWidth()) { Text(stringResource(R.string.account_continue_with, account.name)) }
    }
    failed?.let { Text(it, color = MaterialTheme.colorScheme.error) }
}

// KeyForm is a cloud service's model and its API key, which Go keeps. The
// key stays out of saved state, so it's never written to disk.
@Composable
private fun KeyForm(app: XenonApp, picked: () -> Unit) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var failed by remember { mutableStateOf<String?>(null) }
    // Accounts have their own row.
    val providers = app.providers.filter { it.optString("api_key").isNotEmpty() }
    var providerId by rememberSaveable { mutableStateOf<String?>(null) }
    var modelId by rememberSaveable { mutableStateOf<String?>(null) }
    val key = rememberTextFieldState()
    val provider = providers.find { it.getString("id") == providerId }
    val models = provider?.models().orEmpty()
    // Go keeps a key for each provider listed as a cloud source, so an empty field keeps it.
    val keySaved = app.sources.list.any { it.kind == "cloud" && it.provider == providerId }
    val typed = key.text.toString().trim()
    fun save() {
        val chosen = provider ?: return
        val model = Model(chosen.getString("id"), modelId ?: return, typed, chosen.getString("name"))
        failed = null
        // Go's reason, such as a key that doesn't work.
        scope.tryTo(context, { failed = it }) {
            app.useModel(model)
            key.clearText()
            picked()
        }
    }
    Picker(stringResource(R.string.model_provider), providers.map { it.getString("name") }, providers.indexOf(provider)) {
        providerId = providers[it].getString("id")
        modelId = providers[it].models().firstOrNull()?.getString("id")
    }
    if (provider != null) {
        Picker(stringResource(R.string.model_label), models.map { it.getString("name") }, models.indexOfFirst { it.getString("id") == modelId }) {
            modelId = models[it].getString("id")
        }
        OutlinedSecureTextField(
            key,
            Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.model_key)) },
            placeholder = { Text(stringResource(if (keySaved) R.string.model_key_empty_keeps else R.string.model_key_paste)) },
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Button(::save, enabled = modelId != null && (typed.isNotEmpty() || keySaved)) { Text(stringResource(R.string.common_save)) }
        }
    }
    failed?.let { Text(it, color = MaterialTheme.colorScheme.error) }
}

// The first model the account's plan offers, which Go lists only once it's signed in.
private suspend fun firstModel(app: XenonApp, provider: String): Model? {
    app.loadModels()
    val listed = app.providers.find { it.getString("id") == provider } ?: return null
    val first = listed.models().firstOrNull() ?: return null
    return Model(provider, first.getString("id"), "", listed.getString("name"))
}
