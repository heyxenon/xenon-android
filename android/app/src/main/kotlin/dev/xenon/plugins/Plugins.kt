package dev.xenon.plugins

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

// Plugin is one of the programs xenon wrote to run on this phone, as Go lists
// it: tools are the only tools it may use, and problem is why its last run failed.
data class Plugin(
    val name: String,
    val title: String,
    val about: String,
    val tools: List<String>,
    val on: Boolean,
    val problem: String,
) {
    constructor(json: JSONObject) : this(
        json.getString("name"),
        json.getString("title"),
        json.getString("about"),
        json.optJSONArray("tools")?.let { tools -> List(tools.length()) { tools.getString(it) } }.orEmpty(),
        json.optBoolean("on"),
        json.optString("problem"),
    )
}

// Plugins is Go's list of plugins, which its event "plugins" refreshes.
class Plugins(private val call: (name: String, args: String) -> String) {
    var list by mutableStateOf(emptyList<Plugin>())
        private set

    suspend fun load() {
        onEvent(withContext(Dispatchers.IO) { call("plugins", "{}") })
    }

    fun onEvent(body: String) {
        val listed = JSONArray(body)
        list = List(listed.length()) { Plugin(listed.getJSONObject(it)) }
    }

    suspend fun setOn(plugin: Plugin, on: Boolean) {
        withContext(Dispatchers.IO) { call("plugin.on", JSONObject().put("name", plugin.name).put("on", on).toString()) }
    }

    suspend fun remove(plugin: Plugin) {
        withContext(Dispatchers.IO) { call("plugin.remove", JSONObject().put("name", plugin.name).toString()) }
    }
}
