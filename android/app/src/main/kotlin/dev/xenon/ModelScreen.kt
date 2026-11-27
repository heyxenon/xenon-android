package dev.xenon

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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.xenon.design.Look.Space
import dev.xenon.design.PageScaffold
import dev.xenon.shared.R
import org.json.JSONArray
import org.json.JSONObject

@Composable
fun ModelScreen(
    call: (name: String, args: String) -> String,
    back: (() -> Unit)?,
    onPicked: (Model) -> Unit,
) {
    PageScaffold(stringResource(R.string.model_title), back) { padding ->
        ModelForm(call, onPicked, Modifier.padding(padding))
    }
}

// The key stays out of saved state, so it's never written to disk.
@Composable
private fun ModelForm(call: (name: String, args: String) -> String, onPicked: (Model) -> Unit, modifier: Modifier) {
    val providers = remember { JSONArray(call("models", "{}")).objects() }
    var providerId by rememberSaveable { mutableStateOf<String?>(null) }
    var modelId by rememberSaveable { mutableStateOf<String?>(null) }
    val key = rememberTextFieldState()
    val provider = providers.find { it.getString("id") == providerId }
    val models = provider?.getJSONArray("models")?.objects().orEmpty()
    val model = models.find { it.getString("id") == modelId }
    // An account's provider, such as ChatGPT, signs in instead of taking a key.
    val needsKey = provider?.optString("api_key").orEmpty().isNotEmpty()
    val picked = if (provider != null && model != null && (key.text.isNotBlank() || !needsKey)) {
        Model(provider.getString("id"), model.getString("id"), if (needsKey) key.text.toString() else "")
    } else {
        null
    }
    Column(
        modifier.imePadding().verticalScroll(rememberScrollState()).padding(horizontal = Space.l, vertical = Space.s),
        verticalArrangement = Arrangement.spacedBy(Space.l),
    ) {
        Text(stringResource(R.string.model_about), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Choice(stringResource(R.string.model_provider), providers, provider) {
            providerId = it.getString("id")
            modelId = null
        }
        Choice(stringResource(R.string.model_label), models, model) { modelId = it.getString("id") }
        if (needsKey) {
            OutlinedSecureTextField(
                key,
                Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.model_key)) },
                supportingText = { Text(stringResource(R.string.model_key_kept_phone)) },
            )
        }
        Button(onClick = { picked?.let(onPicked) }, Modifier.align(Alignment.End), enabled = picked != null) {
            Text(stringResource(R.string.common_save))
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
            chosen?.getString("name").orEmpty(),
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
                    text = { Text(option.getString("name")) },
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

private fun JSONArray.objects() = List(length()) { getJSONObject(it) }
