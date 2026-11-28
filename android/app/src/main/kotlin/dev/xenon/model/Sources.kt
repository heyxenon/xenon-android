package dev.xenon.model

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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

    // adding is how much of a model file Go has copied, from 0 to 1, as its event "adding" tells.
    var adding by mutableFloatStateOf(0f)
        private set

    fun onAdding(body: String) {
        val copy = JSONObject(body)
        adding = (copy.getDouble("copied") / maxOf(copy.getDouble("total"), 1.0)).toFloat().coerceAtMost(1f)
    }

    // addFile copies the GGUF model file picked, and its mmproj file if picked too, into this phone's
    // models and returns the model's name. Go reads each from a file descriptor and closes it.
    suspend fun addFile(resolver: ContentResolver, picked: List<Uri>): String {
        adding = 0f
        return withContext(Dispatchers.IO) {
            val files = JSONArray()
            for (uri in picked) {
                val fd = resolver.openFileDescriptor(uri, "r")?.detachFd() ?: continue
                files.put(JSONObject().put("name", resolver.displayName(uri)).put("fd", fd))
            }
            JSONObject(call("source.addFile", JSONObject().put("files", files).toString())).getString("model")
        }
    }

    // It fails for the source in use.
    suspend fun remove(source: Source) {
        withContext(Dispatchers.IO) { call("source.remove", JSONObject().put("id", source.id).toString()) }
    }
}

// displayName is the name the picker shows for a file, e.g. "Qwen3-8B-Q4_K_M.gguf".
private fun ContentResolver.displayName(uri: Uri): String =
    query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
        ?: uri.lastPathSegment.orEmpty()
