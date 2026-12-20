package dev.xenon.model

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

// Source is one way this phone can answer, as Go lists it: an account signed
// in, a cloud provider with a saved key, a model downloaded here, or the
// model in use, which may run on this phone, or a model another of the
// person's devices lends.
data class Source(
    val id: String,
    val kind: String, // "account", "cloud", "endpoint", "local" or "device"
    val provider: String,
    val name: String,
    val email: String,
    val device: String, // the lending device's label, for a "device" source
    // the name the call "model" takes; for an account or a provider, the one in use, else the one it used last, or ""
    val model: String,
    // "ready" or "failed"; a local model also "starting" or "stopped"; a lent one also "busy", "offline" or "notlent"
    val state: String,
    val why: String,
    val inUse: Boolean,
    val downloaded: Int, // the percent of a local model downloaded, while it starts
    // a model xenon offers, in use but not downloaded yet
    val notDownloaded: Boolean
) {
    constructor(json: JSONObject) : this(
        json.getString("id"),
        json.getString("kind"),
        json.getString("provider"),
        json.getString("name"),
        json.optString("email"),
        json.optString("device"),
        json.optString("model"),
        json.optString("state"),
        json.optString("why"),
        json.optBoolean("inUse"),
        json.optInt("downloaded"),
        json.optBoolean("notDownloaded")
    )
}

// Sources is Go's list of sources, which its event "sources" refreshes.
class Sources(private val call: (name: String, args: String) -> String) {
    var list by mutableStateOf(emptyList<Source>())
        private set

    suspend fun load() {
        onEvent(withContext(Dispatchers.IO) { call("sources", "{}") })
    }

    fun onEvent(body: String) {
        val listed = JSONArray(body)
        list = List(listed.length()) { Source(listed.getJSONObject(it)) }
    }

    // It fails for the source in use.
    suspend fun remove(source: Source) {
        withContext(Dispatchers.IO) {
            call("source.remove", JSONObject().put("id", source.id).toString())
        }
    }

    // Whether this device lends its model to the person's other devices.
    suspend fun lending() = withContext(Dispatchers.IO) {
        JSONObject(call("lending", "{}")).getBoolean("on")
    }

    suspend fun lend(on: Boolean) {
        withContext(Dispatchers.IO) { call("lending.set", JSONObject().put("on", on).toString()) }
    }
}
