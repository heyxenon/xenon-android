package dev.xenon.model

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import dev.xenon.Model
import dev.xenon.XenonApp
import dev.xenon.design.Look.Space
import dev.xenon.design.PageScaffold
import dev.xenon.design.said
import dev.xenon.said
import dev.xenon.shared.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

// LOCAL is the provider of models that run on this phone; they need no key.
const val LOCAL = "local"

@Composable
fun ModelPage(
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
        if (local) LocalModels(call, source) { source = it }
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

private fun JSONArray.objects() = List(length()) { getJSONObject(it) }
