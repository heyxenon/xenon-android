package dev.xenon.model

import androidx.annotation.StringRes
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import dev.xenon.design.Look.Space
import dev.xenon.design.said
import dev.xenon.said
import dev.xenon.shared.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

// LocalModels finds a model to run on this phone on Hugging Face: search, then pick a
// quantization, or paste a URL or org/repo:QUANT.
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LocalModels(call: (name: String, args: String) -> String, source: String, onSource: (String) -> Unit) {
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

// AddModelFile copies a GGUF model file on this phone, and its mmproj file if it has one, picked
// together, into Go's models; onAdded gets the model's name.
@Composable
fun AddModelFile(sources: Sources, onAdded: suspend (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var copying by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf<String?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { picked ->
        if (picked.isEmpty()) return@rememberLauncherForActivityResult
        failed = null
        copying = true
        scope.launch {
            try {
                onAdded(sources.addFile(context.contentResolver, picked))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failed = context.said(e.message.orEmpty())
            } finally {
                copying = false
            }
        }
    }
    OutlinedButton({ pick.launch(arrayOf("*/*")) }, enabled = !copying) { Text(stringResource(R.string.model_add_file)) }
    if (copying) {
        Text(stringResource(R.string.model_copying), style = MaterialTheme.typography.labelLarge)
        LinearProgressIndicator({ sources.adding }, Modifier.fillMaxWidth())
    }
    failed?.let { Text(it, color = MaterialTheme.colorScheme.error) }
}
