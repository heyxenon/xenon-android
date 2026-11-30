package dev.xenon.plugins

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.time.Instant
import java.time.OffsetDateTime
import java.util.concurrent.Executors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

// When is one thing that sets a plugin off: a schedule, at, or an event it is on, such as "place" with its circle.
data class When(val at: String, val on: String, val lat: Double, val lon: Double, val metres: Double) {
    constructor(json: JSONObject) : this(
        json.optString("at"),
        json.optString("on"),
        json.optDouble("lat", 0.0),
        json.optDouble("lon", 0.0),
        json.optDouble("metres", 0.0),
    )
}

// Plugin is one of the programs xenon wrote to run on this phone, as Go lists it: code that uses only its tools, or a prompt it thinks about.
data class Plugin(
    val name: String,
    val title: String,
    val about: String,
    val triggers: List<When>,
    val tools: List<String>,
    val prompt: String,
    val on: Boolean,
    val ran: Instant?,
    val problem: String,
) {
    constructor(json: JSONObject) : this(
        json.getString("name"),
        json.getString("title"),
        json.getString("about"),
        json.getJSONArray("when").let { triggers -> List(triggers.length()) { When(triggers.getJSONObject(it)) } },
        json.optJSONArray("tools")?.let { tools -> List(tools.length()) { tools.getString(it) } }.orEmpty(),
        json.optString("prompt"),
        json.optBoolean("on"),
        json.optString("ran").ifEmpty { null }?.let { OffsetDateTime.parse(it).toInstant() },
        json.optString("problem"),
    )
}

// Plugins is Go's list of plugins, which its event "plugins" refreshes; changed hears each new list.
class Plugins(private val call: (name: String, args: String) -> String, private val changed: (List<Plugin>) -> Unit) {
    var list by mutableStateOf(emptyList<Plugin>())
        private set

    // One thread tells Go what the phone heard, so it hears it in order.
    private val telling = Executors.newSingleThreadExecutor()

    suspend fun load() {
        onEvent(withContext(Dispatchers.IO) { call("plugins", "{}") })
    }

    fun onEvent(body: String) {
        val listed = JSONArray(body)
        list = List(listed.length()) { Plugin(listed.getJSONObject(it)) }
        changed(list)
    }

    suspend fun setOn(plugin: Plugin, on: Boolean) {
        withContext(Dispatchers.IO) { call("plugin.on", JSONObject().put("name", plugin.name).put("on", on).toString()) }
    }

    suspend fun run(plugin: Plugin) {
        withContext(Dispatchers.IO) { call("plugin.run", JSONObject().put("name", plugin.name).toString()) }
    }

    suspend fun remove(plugin: Plugin) {
        withContext(Dispatchers.IO) { call("plugin.remove", JSONObject().put("name", plugin.name).toString()) }
    }

    // Before Go starts there's no one to tell, so the error is dropped.
    fun event(heard: JSONObject) {
        telling.execute { runCatching { call("plugin.event", heard.toString()) } }
    }

    // answer tells Go the person's answer to a plugin's notice: the button pressed or the text typed.
    fun answer(answer: JSONObject) {
        telling.execute { runCatching { call("plugin.answer", answer.toString()) } }
    }
}
