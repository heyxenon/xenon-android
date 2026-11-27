package dev.xenon.model

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import dev.xenon.Model
import dev.xenon.XenonApp
import dev.xenon.design.Look.Space
import dev.xenon.design.PageScaffold
import dev.xenon.design.said
import dev.xenon.said
import dev.xenon.shared.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

// LOCAL is the provider of models that run on this phone; they need no key.
const val LOCAL = "local"

@Composable
fun ModelScreen(
    call: (name: String, args: String) -> String,
    saved: String?,
    back: (() -> Unit)?,
    status: Status = Status(),
    savedKey: (provider: String) -> String? = { null },
    onPicked: suspend (Model) -> Unit,
) {
    PageScaffold(stringResource(R.string.model_label), back) { padding ->
        ModelForm(call, saved, status, savedKey, onPicked, Modifier.padding(padding))
    }
}

/** Status is Go's word for who answers, such as model.loading, and why the model chosen last failed. */
data class Status(val word: String? = null, val failed: String? = null) {
    val loading get() = word?.let { JSONObject(it).optString("word") } == "model.loading"
}

// whoAnswers says who answers for people: the device thought on, "ChatGPT ·
// person@example.com", or "Anthropic · claude-opus-5-5".
@Composable
fun whoAnswers(app: XenonApp): String? {
    app.thinkingOn?.let { device ->
        return stringResource(R.string.start_use_ai_on, app.network.peers.find { it.name == device }?.label ?: device)
    }
    val model = app.model ?: return null
    val account = app.accounts.list.find { it.provider == model.provider && it.email.isNotEmpty() }
    if (account != null) return stringResource(R.string.model_saved_account, account.name, account.email)
    val provider = if (model.provider == LOCAL) stringResource(R.string.model_on_this_phone) else app.providerNames[model.provider] ?: model.providerName
    return stringResource(R.string.model_saved, provider, model.name)
}

// The key stays out of saved state, so it's never written to disk.
@Composable
private fun ModelForm(call: (name: String, args: String) -> String, saved: String?, status: Status, savedKey: (String) -> String?, onPicked: suspend (Model) -> Unit, modifier: Modifier) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var failed by remember { mutableStateOf<String?>(null) }
    val providers = remember { JSONArray(call("models", "{}")).objects() }
    var providerId by rememberSaveable { mutableStateOf<String?>(null) }
    var modelId by rememberSaveable { mutableStateOf<String?>(null) }
    var source by rememberSaveable { mutableStateOf("") } // a local model from Hugging Face, e.g. org/repo:Q4_0
    val key = rememberTextFieldState()
    val provider = providers.find { it.getString("id") == providerId }
    val models = provider?.getJSONArray("models")?.objects().orEmpty()
    val model = models.find { it.getString("id") == modelId }
    val local = providerId == LOCAL
    val name = if (local && source.isNotBlank()) source.trim() else model?.getString("id")
    // An account's provider, such as ChatGPT, signs in instead of taking a key.
    val needsKey = provider?.optString("api_key").orEmpty().isNotEmpty()
    // An empty key keeps the one saved for the provider, if there is one.
    val kept = provider?.let { savedKey(it.getString("id")) }
    val typed = key.text.toString().ifBlank { kept.orEmpty() }
    val picked = if (provider != null && name != null && (typed.isNotBlank() || !needsKey)) {
        Model(provider.getString("id"), name, if (needsKey) typed else "", provider.getString("name"))
    } else {
        null
    }
    Column(
        modifier.imePadding().verticalScroll(rememberScrollState()).padding(horizontal = Space.l, vertical = Space.s),
        verticalArrangement = Arrangement.spacedBy(Space.l),
    ) {
        if (saved != null) {
            Column {
                Text(stringResource(R.string.model_who_answers), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(saved, style = MaterialTheme.typography.titleMedium)
                Answering(status)
            }
        }
        Choice(stringResource(R.string.model_provider), providers, provider) {
            providerId = it.getString("id")
            modelId = null
        }
        Choice(stringResource(R.string.model_label), models, model) {
            modelId = it.getString("id")
            source = ""
        }
        if (local) HuggingFace(call, source) { source = it }
        if (needsKey) {
            OutlinedSecureTextField(
                key,
                Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.model_key)) },
                placeholder = if (kept != null) ({ Text(stringResource(R.string.model_key_empty_keeps)) }) else null,
            )
        }
        // Go refuses a model it can't use, such as one with a wrong key, and keeps the one before.
        failed?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(
            onClick = {
                val model = picked ?: return@Button
                failed = null
                scope.launch {
                    try {
                        onPicked(model)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        failed = context.said(e.message.orEmpty())
                    }
                }
            },
            Modifier.align(Alignment.End),
            enabled = picked != null,
        ) {
            Text(stringResource(if (local) R.string.model_use_local else R.string.common_save))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Choice(label: String, options: List<JSONObject>, chosen: JSONObject?, onChoose: (JSONObject) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val enabled = options.isNotEmpty()
    ExposedDropdownMenuBox(expanded = open, onExpandedChange = { open = it && enabled }) {
        OutlinedTextField(
            chosen?.name().orEmpty(),
            onValueChange = {},
            Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled),
            enabled = enabled,
            readOnly = true,
            singleLine = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = open) },
        )
        ExposedDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            for (option in options) {
                DropdownMenuItem(
                    text = { Text(option.name()) },
                    onClick = {
                        onChoose(option)
                        open = false
                    },
                    contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding,
                )
            }
        }
    }
}

// name is a provider's or model's name for people; Go names this phone's own provider in English.
@Composable
private fun JSONObject.name() = if (optString("id") == LOCAL) stringResource(R.string.model_on_this_phone) else getString("name")

// Answering shows the model loading, as a local one can take minutes to download, or why it couldn't be used.
@Composable
private fun Answering(status: Status) {
    if (status.loading) {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s), verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(Space.l), strokeWidth = 2.dp)
            Text(stringResource(R.string.model_loading), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    status.failed?.let { Text(said(it), color = MaterialTheme.colorScheme.error) }
}

// HuggingFace finds a model to run on this phone: search, then pick a
// quantization, or paste a URL or org/repo:QUANT.
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HuggingFace(call: (name: String, args: String) -> String, source: String, onSource: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    var repos by remember { mutableStateOf(emptyList<String>()) }
    var repo by remember { mutableStateOf<String?>(null) }
    var quants by remember { mutableStateOf(emptyList<String>()) }
    var finding by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf<String?>(null) }
    suspend fun find(name: String, args: JSONObject, @StringRes failure: Int): List<String> {
        finding = true
        return try {
            val found = JSONArray(withContext(Dispatchers.IO) { call(name, args.toString()) })
            failed = null
            List(found.length()) { found.getString(it) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failed = context.getString(failure, context.said(e.message.orEmpty()))
            emptyList()
        } finally {
            finding = false
        }
    }
    val search = {
        if (query.isNotBlank()) {
            scope.launch {
                repo = null
                quants = emptyList()
                repos = find("search_models", JSONObject().put("query", query.trim()), R.string.model_search_failed)
                if (repos.isEmpty() && failed == null) failed = context.getString(R.string.model_local_none_found)
            }
        }
    }
    OutlinedTextField(
        query,
        { query = it },
        Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.model_search_hf)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { search() }),
        trailingIcon = { TextButton({ search() }, enabled = query.isNotBlank()) { Text(stringResource(R.string.common_search)) } },
    )
    if (finding) LinearProgressIndicator(Modifier.fillMaxWidth())
    failed?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    Column {
        for (found in repos) {
            ListItem(
                headlineContent = { Text(found) },
                Modifier.clickable {
                    repo = found
                    scope.launch { quants = find("quants", JSONObject().put("repo", found), R.string.model_quants_failed) }
                },
                trailingContent = { if (found == repo) Icon(painterResource(R.drawable.icon_check), null) },
            )
        }
    }
    if (quants.isNotEmpty()) {
        Text(stringResource(R.string.model_quant), style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            for (quant in quants) {
                FilterChip(source == quant, { onSource(quant) }, label = { Text(quant.substringAfterLast(':')) })
            }
        }
    }
    OutlinedTextField(source, onSource, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.model_source)) }, singleLine = true)
}

private fun JSONArray.objects() = List(length()) { getJSONObject(it) }
