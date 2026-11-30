package dev.xenon.model

import android.text.format.Formatter
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.xenon.Model
import dev.xenon.XenonApp
import dev.xenon.design.Look.Space
import dev.xenon.design.Picker
import dev.xenon.design.XenonTheme
import dev.xenon.design.said
import dev.xenon.design.tryTo
import dev.xenon.models
import dev.xenon.said
import dev.xenon.shared.R
import kotlinx.coroutines.launch
import org.json.JSONObject

// AddGroup is the ways to add a model, each opening on its own: signing in
// to ChatGPT until it's signed in, a cloud service's API key, or a model to
// download and run on this phone.
@Composable
fun AddGroup(app: XenonApp) {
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

// DownloadList is the models xenon offers to run on this phone that aren't
// here yet. One tap answers with it, which downloads and starts it; its row
// shows how far along it is, then it moves to Your models.
@Composable
private fun DownloadList(app: XenonApp) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var failed by remember { mutableStateOf<String?>(null) }
    fun tryTo(action: suspend () -> Unit) {
        failed = null
        scope.tryTo(context, { failed = it }, action)
    }
    val here = app.sources.list.filter { it.kind == LOCAL && !it.notDownloaded }.map { it.model }
    val pending = app.local?.takeIf { it.notDownloaded }
    Rows(offered(app).filter { it.getString("id") !in here }) { model ->
        val id = model.getString("id")
        DownloadRow(
            app,
            model,
            pending?.takeIf { it.model == id },
            download = { tryTo { app.useModel(Model(LOCAL, id, "", model.getString("name"))) } },
            cancel = { tryTo { app.runModel(false) } },
        )
    }
    failed?.let { Text(it, Modifier.padding(horizontal = Space.l, vertical = Space.s), color = MaterialTheme.colorScheme.error) }
    Text(
        stringResource(R.string.model_local_about),
        Modifier.padding(horizontal = Space.l, vertical = Space.s),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

// DownloadRow is a model to download, what it's good for and its size; while
// source downloads it, how far along it is, or why it failed.
@Composable
private fun DownloadRow(app: XenonApp, model: JSONObject, source: Source?, download: () -> Unit, cancel: () -> Unit) {
    val name = model.getString("name")
    val downloading = source?.state == "starting"
    ListItem(
        headlineContent = { Text(name) },
        Modifier.clickable(enabled = !downloading, onClick = download),
        leadingContent = { Icon(painterResource(R.drawable.icon_chip), null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
        supportingContent = {
            when {
                downloading -> Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    LinearProgressIndicator(
                        { source.downloaded / 100f },
                        Modifier.fillMaxWidth().padding(top = Space.xs),
                        color = XenonTheme.colors.link,
                        gapSize = 0.dp,
                        drawStopIndicator = {},
                    )
                    Text(stringResource(R.string.model_downloading_short, source.downloaded))
                }
                source?.state == "failed" -> Text(said(source.why), color = MaterialTheme.colorScheme.error)
                else -> Text(withSize(app, model.getString("id"), model.optString("about")))
            }
        },
        trailingContent = {
            if (downloading) {
                IconButton(cancel) { Icon(painterResource(R.drawable.icon_close), stringResource(R.string.common_cancel)) }
            } else {
                IconButton(download) {
                    Icon(painterResource(R.drawable.icon_download), stringResource(R.string.model_download_named, name), tint = XenonTheme.colors.link)
                }
            }
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}

// The models xenon offers to run on this phone, with their size and what they're good for.
private fun offered(app: XenonApp) = app.providers.find { it.getString("id") == LOCAL }?.models().orEmpty()

// withSize follows text with the size of the model id offered here, if it has one.
@Composable
fun withSize(app: XenonApp, id: String, text: String): String {
    val size = offered(app).find { it.getString("id") == id }?.optLong("size") ?: 0
    if (size == 0L) return text
    // A no-break space keeps "6.2 GB" on one line.
    return stringResource(R.string.model_with_size, text, Formatter.formatShortFileSize(LocalContext.current, size).replace(' ', '\u00A0'))
}

// LOCAL is Go's provider for the models that run on this phone.
private const val LOCAL = "local"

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
