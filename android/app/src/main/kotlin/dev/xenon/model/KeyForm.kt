package dev.xenon.model

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import dev.xenon.Model
import dev.xenon.XenonApp
import dev.xenon.design.Picker
import dev.xenon.design.tryTo
import dev.xenon.models
import dev.xenon.shared.R

// KeyForm is a cloud service's model and its API key, which Go keeps. The
// key stays out of saved state, so it's never written to disk.
@Composable
fun KeyForm(app: XenonApp, picked: () -> Unit) {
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
        val model =
            Model(chosen.getString("id"), modelId ?: return, typed, chosen.getString("name"))
        failed = null
        // Go's reason, such as a key that doesn't work.
        scope.tryTo(context, { failed = it }) {
            app.useModel(model)
            key.clearText()
            picked()
        }
    }
    Picker(
        stringResource(R.string.model_provider),
        providers.map { it.getString("name") },
        providers.indexOf(provider)
    ) {
        providerId = providers[it].getString("id")
        modelId = providers[it].models().firstOrNull()?.getString("id")
    }
    if (provider != null) {
        Picker(
            stringResource(R.string.model_label),
            models.map { it.getString("name") },
            models.indexOfFirst { it.getString("id") == modelId }
        ) {
            modelId = models[it].getString("id")
        }
        KeyEntry(key, keySaved, modelId != null && (typed.isNotEmpty() || keySaved), ::save)
    }
    failed?.let { Text(it, color = MaterialTheme.colorScheme.error) }
}

// KeyEntry is the field for an API key, which an empty field keeps while Go has one saved, and Save.
@Composable
fun KeyEntry(
    key: TextFieldState,
    keySaved: Boolean,
    canSave: Boolean,
    save: () -> Unit,
    placeholder: Int = R.string.model_key_paste
) {
    OutlinedSecureTextField(
        key,
        Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.model_key)) },
        placeholder = {
            Text(stringResource(if (keySaved) R.string.model_key_empty_keeps else placeholder))
        }
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        Button(save, enabled = canSave) { Text(stringResource(R.string.common_save)) }
    }
}
