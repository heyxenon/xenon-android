package dev.xenon

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import dev.xenon.access.Gate
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

// One chat per launch. TODO: chat list, history, voice.
class Chat(private val call: (name: String, args: String) -> String) {
    class Turn(val text: String) {
        var thought by mutableStateOf("")
        var reply by mutableStateOf("")
        var error by mutableStateOf<String?>(null)
        var done by mutableStateOf(false)
    }

    private val id = UUID.randomUUID().toString()
    val turns = mutableStateListOf<Turn>()
    val answering get() = turns.lastOrNull()?.done == false

    fun ask(text: String) {
        val turn = Turn(text)
        turns += turn
        try {
            call("ask", JSONObject().put("chat", id).put("text", text).toString())
        } catch (e: Exception) {
            turn.error = e.message
            turn.done = true
        }
    }

    fun stop() {
        call("stop", "{}")
    }

    fun onEvent(topic: String, body: String) {
        val turn = turns.lastOrNull() ?: return
        val json = JSONObject(body)
        when (topic) {
            "step" -> {
                val parts = json.getJSONArray("parts")
                for (i in 0 until parts.length()) {
                    val part = parts.getJSONObject(i)
                    val text = part.optString("text")
                    if (part.optBoolean("thought")) turn.thought += text else turn.reply += text
                }
            }
            "done" -> {
                turn.error = json.optString("error").ifEmpty { null }
                turn.done = true
            }
        }
    }
}

// While focusInput is set, the message box takes the focus and the keyboard
// opens, and onFocused then clears it.
@Composable
fun ChatScreen(chat: Chat, gate: Gate, focusInput: Boolean, onFocused: () -> Unit, modifier: Modifier, onChangeModel: () -> Unit) {
    var text by remember { mutableStateOf("") }
    val messageBox = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(focusInput) {
        if (focusInput) {
            messageBox.requestFocus()
            // The box may have the focus already, with the keyboard put away.
            keyboard?.show()
            onFocused()
        }
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(chat.turns) { turn ->
                Column {
                    Text(turn.text, fontWeight = FontWeight.Bold)
                    if (turn.thought.isNotEmpty()) {
                        Text(turn.thought, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(turn.reply)
                    turn.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            }
            if (gate.missing.isNotEmpty() && !chat.answering) {
                item { Button(onClick = { gate.continued(); chat.ask("Continue.") }) { Text("Continue") } }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(text, { text = it }, Modifier.weight(1f).focusRequester(messageBox), placeholder = { Text("Message") })
            if (chat.answering) {
                Button(onClick = chat::stop) { Text("Stop") }
            } else {
                Button(onClick = { chat.ask(text.trim()); text = "" }, enabled = text.isNotBlank()) { Text("Send") }
            }
        }
        TextButton(onClick = onChangeModel) { Text("Change model") }
    }
}

// LOCAL is the provider for models that run on this device; they need no key.
const val LOCAL = "local"

@Composable
fun ModelPicker(call: (name: String, args: String) -> String, onPicked: (provider: String, model: String, key: String) -> Unit) {
    val providers = remember { JSONArray(call("models", "{}")).objects() }
    var provider by remember { mutableStateOf<JSONObject?>(null) }
    var model by remember { mutableStateOf<JSONObject?>(null) }
    var key by remember { mutableStateOf("") }
    var source by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var repos by remember { mutableStateOf(listOf<String>()) }
    var quants by remember { mutableStateOf(listOf<String>()) }
    var failure by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    suspend fun find(call: String, args: JSONObject): List<String> = try {
        val found = JSONArray(withContext(Dispatchers.IO) { xenon.call(call, args.toString()) })
        failure = null
        List(found.length()) { found.getString(it) }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        failure = e.message ?: "Couldn't reach Hugging Face."
        emptyList()
    }
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Model", style = MaterialTheme.typography.titleMedium)
        Pick("Provider", providers, provider) {
            provider = it
            model = null
        }
        provider?.let { Pick("Model", it.getJSONArray("models").objects(), model) { model = it } }
        val local = provider?.getString("id") == LOCAL
        if (local) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(query, { query = it }, Modifier.weight(1f), placeholder = { Text("Search Hugging Face") }, singleLine = true)
                Button(
                    onClick = {
                        scope.launch {
                            quants = emptyList()
                            repos = find("search_models", JSONObject().put("query", query.trim()))
                        }
                    },
                    enabled = query.isNotBlank(),
                ) { Text("Search") }
            }
            failure?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            for (repo in repos) {
                TextButton(onClick = {
                    scope.launch { quants = find("quants", JSONObject().put("repo", repo)) }
                }) { Text(repo) }
            }
            for (quant in quants) {
                TextButton(onClick = { source = quant }) { Text(quant) }
            }
            OutlinedTextField(source, { source = it }, Modifier.fillMaxWidth(), placeholder = { Text("Or a Hugging Face URL or org/repo:QUANT") }, singleLine = true)
        } else {
            OutlinedTextField(key, { key = it }, Modifier.fillMaxWidth(), placeholder = { Text("API key") }, visualTransformation = PasswordVisualTransformation())
        }
        val name = if (local && source.isNotBlank()) source.trim() else model?.getString("id")
        val ready = name != null && (local || key.isNotBlank())
        Button(onClick = { onPicked(provider!!.getString("id"), name!!, if (local) "" else key) }, enabled = ready) { Text("Save") }
    }
}

@Composable
private fun Pick(label: String, options: List<JSONObject>, picked: JSONObject?, onPick: (JSONObject) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }) { Text(picked?.getString("name") ?: label) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            for (option in options) {
                DropdownMenuItem(text = { Text(option.getString("name")) }, onClick = {
                    onPick(option)
                    open = false
                })
            }
        }
    }
}

private fun JSONArray.objects() = List(length()) { getJSONObject(it) }
