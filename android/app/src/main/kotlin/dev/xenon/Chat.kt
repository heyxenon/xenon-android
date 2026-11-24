package dev.xenon

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import bind.Xenon
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

// One chat per launch. TODO: chat list, history, voice.
class Chat(private val xenon: Xenon) {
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
            xenon.call("ask", JSONObject().put("chat", id).put("text", text).toString())
        } catch (e: Exception) {
            turn.error = e.message
            turn.done = true
        }
    }

    fun stop() {
        xenon.call("stop", "{}")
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

@Composable
fun ChatScreen(chat: Chat, modifier: Modifier, onChangeModel: () -> Unit) {
    var text by remember { mutableStateOf("") }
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
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(text, { text = it }, Modifier.weight(1f), placeholder = { Text("Message") })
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
fun ModelPicker(xenon: Xenon, onPicked: (provider: String, model: String, key: String) -> Unit) {
    val providers = remember { JSONArray(xenon.call("models", "{}")).objects() }
    var provider by remember { mutableStateOf<JSONObject?>(null) }
    var model by remember { mutableStateOf<JSONObject?>(null) }
    var key by remember { mutableStateOf("") }
    var source by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Model", style = MaterialTheme.typography.titleMedium)
        Pick("Provider", providers, provider) {
            provider = it
            model = null
        }
        provider?.let { Pick("Model", it.getJSONArray("models").objects(), model) { model = it } }
        val local = provider?.getString("id") == LOCAL
        if (local) {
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
