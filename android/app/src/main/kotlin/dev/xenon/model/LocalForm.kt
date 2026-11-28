package dev.xenon.model

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import dev.xenon.Model
import dev.xenon.XenonApp
import dev.xenon.design.Look.Space
import dev.xenon.design.Picker
import dev.xenon.said
import dev.xenon.shared.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

// LocalForm is a model to download and run on this phone: one field that
// searches Hugging Face, or takes a model written out as a link or
// org/repo:QUANT; then a file of the chosen repo.
@Composable
fun LocalForm(app: XenonApp, picked: () -> Unit) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    var repos by remember { mutableStateOf(emptyList<String>()) }
    var repo by remember { mutableStateOf<String?>(null) }
    var quants by remember { mutableStateOf(emptyList<String>()) }
    var quant by remember { mutableStateOf("") }
    var finding by remember { mutableStateOf(false) }
    var using by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf<String?>(null) }
    // A link or org/repo:QUANT, rather than words to search for.
    val written = "://" in query || ':' in query && '/' in query
    val source = quant.ifEmpty { query.trim().takeIf { written } }
    suspend fun find(name: String, args: JSONObject, @StringRes failure: Int): List<String> {
        finding = true
        return try {
            val found = JSONArray(withContext(Dispatchers.IO) { app.call(name, args.toString()) })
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
    fun search() {
        failed = null
        repo = null
        quants = emptyList()
        quant = ""
        if (written || query.isBlank()) return
        scope.launch {
            repos = find("search_models", JSONObject().put("query", query.trim()), R.string.model_search_failed).take(6)
            if (repos.isEmpty() && failed == null) failed = context.getString(R.string.model_local_none_found)
        }
    }
    fun listQuants(found: String) {
        failed = null
        repo = found
        scope.launch {
            quants = find("quants", JSONObject().put("repo", found), R.string.model_quants_failed)
            quant = quants.firstOrNull().orEmpty()
        }
    }
    // Go lists the model as loading while it downloads, so the form clears.
    fun use(source: String) {
        failed = null
        using = true
        scope.launch {
            try {
                app.useModel(Model(LOCAL, source, ""))
                query = ""
                repos = emptyList()
                repo = null
                quants = emptyList()
                quant = ""
                picked()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failed = context.said(e.message.orEmpty())
            } finally {
                using = false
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
    )
    if (finding) LinearProgressIndicator(Modifier.fillMaxWidth())
    for (found in repos) {
        ChoiceRow(found, null, if (found == repo) ChoiceMark.Chosen else ChoiceMark.None) { listQuants(found) }
    }
    if (quants.isNotEmpty()) {
        Picker(stringResource(R.string.model_quant), quants.map { it.substringAfterLast(':') }, quants.indexOf(quant)) { quant = quants[it] }
    }
    if (source != null) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.s, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
            if (using) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
            Button({ use(source) }, enabled = !using) { Text(stringResource(R.string.model_use_local)) }
        }
    }
    failed?.let { Text(it, color = MaterialTheme.colorScheme.error) }
}
