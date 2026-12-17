package dev.xenon.model

import dev.xenon.Model
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

// Preset is a server xenon fills the form in for, such as Ollama.
data class Preset(val name: String, val url: String, val protocol: String)

// Endpoint is a server the person runs that speaks the OpenAI or Anthropic API; Go checks and keeps it.
class Endpoints(private val call: (name: String, args: String) -> String) {
    suspend fun presets(): List<Preset> {
        val listed = JSONArray(xenon("endpoint.presets", JSONObject()))
        return List(listed.length()) {
            listed.getJSONObject(it).let { p ->
                Preset(p.getString("name"), p.getString("url"), p.getString("protocol"))
            }
        }
    }

    // The models the server lists, none when it doesn't. It throws Go's reason for a wrong URL or key.
    suspend fun models(form: JSONObject): List<String> {
        val listed = JSONArray(xenon("endpoint.models", form))
        return List(listed.length()) { listed.getString(it) }
    }

    // It checks the server and keeps it, then answers with the model to use, as {"provider","model","name"}.
    suspend fun add(form: JSONObject): Model = JSONObject(xenon("endpoint.add", form)).let {
        Model(it.getString("provider"), it.getString("model"), "", it.getString("name"))
    }

    private suspend fun xenon(name: String, args: JSONObject): String =
        withContext(Dispatchers.IO) { call(name, args.toString()) }
}
