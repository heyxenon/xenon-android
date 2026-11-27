package dev.xenon.model

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

// Source is one way this phone can answer, as Go lists it: a model on this
// phone, an account signed in, or a cloud provider with a saved key.
data class Source(
    val id: String,
    val kind: String, // "local", "account" or "cloud"
    val provider: String,
    val name: String,
    val email: String,
    val model: String, // for an account or a provider, the model in use, or ""
    val state: String, // "ready", "loading" or "failed"
    val why: String,
    val inUse: Boolean,
) {
    constructor(json: JSONObject) : this(
        json.getString("id"),
        json.getString("kind"),
        json.getString("provider"),
        json.getString("name"),
        json.optString("email"),
        json.optString("model"),
        json.optString("state"),
        json.optString("why"),
        json.optBoolean("inUse"),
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
        withContext(Dispatchers.IO) { call("source.remove", JSONObject().put("id", source.id).toString()) }
    }
}
