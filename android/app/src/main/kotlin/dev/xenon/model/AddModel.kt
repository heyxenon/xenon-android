package dev.xenon.model

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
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

// AddModelPage adds a way to answer: an account, a cloud provider's key, or a
// model on this phone; done follows once it answers.
@Composable
fun AddModelPage(app: XenonApp, back: () -> Unit, done: () -> Unit) {
    PageScaffold(stringResource(R.string.model_add), back) { padding ->
        Column(Modifier.padding(padding).padding(horizontal = Space.l, vertical = Space.s), verticalArrangement = Arrangement.spacedBy(Space.l)) {
            AccountSignIn(app, Accounts.CHATGPT, done)
            ModelForm(app::call, app::hasKey, app.sources, { model -> app.useModel(model); done() }, Modifier)
        }
    }
}

// The key stays out of saved state, so it's never written to disk.
@Composable
private fun ModelForm(
    call: (name: String, args: String) -> String,
    hasKey: (String) -> Boolean,
    sources: Sources,
    onPicked: suspend (Model) -> Unit,
    modifier: Modifier,
) {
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
    // An empty key keeps the one Go saved for the provider, if there is one.
    val kept = provider?.let { hasKey(it.getString("id")) } == true
    val typed = key.text.toString().trim()
    val picked = if (provider != null && name != null && (typed.isNotEmpty() || kept || !needsKey)) {
        Model(provider.getString("id"), name, if (needsKey) typed else "", provider.getString("name"))
    } else {
        null
    }
    Column(
        modifier.imePadding().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(Space.l),
    ) {
        Choice(stringResource(R.string.model_provider), providers, provider) {
            providerId = it.getString("id")
            modelId = null
        }
        Choice(stringResource(R.string.model_label), models, model) {
            modelId = it.getString("id")
            source = ""
        }
        if (local) {
            LocalModels(call, source) { source = it }
            AddModelFile(sources) { added -> onPicked(Model(LOCAL, added, "", provider?.getString("name").orEmpty())) }
        }
        if (needsKey) {
            OutlinedSecureTextField(
                key,
                Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.model_key)) },
                placeholder = if (kept) ({ Text(stringResource(R.string.model_key_empty_keeps)) }) else null,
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

private fun JSONArray.objects() = List(length()) { getJSONObject(it) }
