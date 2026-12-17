package dev.xenon.model

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import dev.xenon.XenonApp
import dev.xenon.design.Picker
import dev.xenon.design.tryTo
import dev.xenon.shared.R
import org.json.JSONObject

// EndpointForm is a server of the person's own: a preset to fill it in, its URL, protocol,
// model and key. Go checks the server and keeps the key. The model is chosen from the
// ones the server lists, else typed.
@Composable
fun EndpointForm(app: XenonApp, picked: () -> Unit) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var failed by remember { mutableStateOf<String?>(null) }
    var presets by remember { mutableStateOf(emptyList<Preset>()) }
    var preset by rememberSaveable { mutableStateOf(-1) } // -1 is a custom server
    var name by rememberSaveable { mutableStateOf("") }
    var url by rememberSaveable { mutableStateOf("") }
    var protocol by rememberSaveable { mutableStateOf("openai") }
    var model by rememberSaveable { mutableStateOf("") }
    var listed by remember { mutableStateOf(emptyList<String>()) }
    val key = rememberTextFieldState()
    val typed = key.text.toString().trim()
    // Go keeps the key of each server listed, so an empty field keeps it.
    val keySaved =
        name.isNotEmpty() && app.sources.list.any { it.kind == "endpoint" && it.name == name }
    LaunchedEffect(Unit) { presets = app.endpoints.presets() }

    fun form() = JSONObject().put("name", name).put("url", url).put("protocol", protocol)
        .put("model", model).put(
            "key",
            typed
        )

    fun find() {
        failed = null
        scope.tryTo(context, { failed = it }) {
            listed = app.endpoints.models(form())
            if (model !in listed) model = listed.firstOrNull() ?: model
        }
    }

    fun save() {
        failed = null
        scope.tryTo(context, { failed = it }) {
            app.useModel(app.endpoints.add(form()))
            key.clearText()
            picked()
        }
    }
    val custom = stringResource(R.string.model_endpoint_custom)
    Picker(
        stringResource(R.string.model_endpoint_preset),
        listOf(custom) + presets.map { it.name },
        preset + 1
    ) {
        preset = it - 1
        val chosen = presets.getOrNull(preset)
        name = chosen?.name.orEmpty()
        url = chosen?.url.orEmpty()
        protocol = chosen?.protocol ?: protocol
        listed = emptyList()
    }
    OutlinedTextField(
        name,
        { name = it },
        Modifier.fillMaxWidth(),
        singleLine = true,
        label = { Text(stringResource(R.string.model_endpoint_name)) }
    )
    OutlinedTextField(
        url,
        {
            url = it
            listed = emptyList()
        },
        Modifier.fillMaxWidth(),
        singleLine = true,
        label = { Text(stringResource(R.string.model_endpoint_url_label)) }
    )
    Picker(
        stringResource(R.string.model_endpoint_protocol_label),
        listOf("OpenAI", "Anthropic"),
        if (protocol == "openai") 0 else 1
    ) {
        protocol = if (it == 0) "openai" else "anthropic"
        listed = emptyList()
    }
    if (listed.isEmpty()) {
        OutlinedTextField(
            model,
            { model = it },
            Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text(stringResource(R.string.model_endpoint_model)) }
        )
    } else {
        Picker(
            stringResource(R.string.model_endpoint_model),
            listed,
            listed.indexOf(model).coerceAtLeast(0)
        ) { model = listed[it] }
    }
    TextButton(::find, enabled = url.isNotBlank()) {
        Text(stringResource(R.string.model_endpoint_find))
    }
    KeyEntry(
        key,
        keySaved,
        canSave = url.isNotBlank(),
        ::save,
        R.string.model_endpoint_key_optional
    )
    failed?.let { Text(it, color = MaterialTheme.colorScheme.error) }
}
