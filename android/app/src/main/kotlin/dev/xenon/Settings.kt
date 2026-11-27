package dev.xenon

import android.content.Context
import dev.xenon.tools.Tools
import org.json.JSONArray
import org.json.JSONObject

// Model is the model the agent thinks with, and the key to reach it.
data class Model(val provider: String, val name: String, val key: String)

// settings describes this phone to Xenon.
fun settings(context: Context, tools: Tools, model: Model?): JSONObject {
    val settings = context.joinSettings("phone", "android").put("tools", JSONArray(tools.names))
        .put("libs", context.applicationInfo.nativeLibraryDir) // llama.cpp for local models
    if (model != null) {
        val picked = JSONObject().put("provider", model.provider).put("name", model.name)
        // An account's model, such as ChatGPT's, signs in instead of a key.
        if (model.key.isNotEmpty()) picked.put("key", model.key)
        settings.put("model", picked)
    }
    return settings
}
