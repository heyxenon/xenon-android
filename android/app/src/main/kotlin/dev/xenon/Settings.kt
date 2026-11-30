package dev.xenon

import android.content.Context
import dev.xenon.plugins.hasMotionSensor
import dev.xenon.tools.Tools
import org.json.JSONArray
import org.json.JSONObject

// Model is the model the agent thinks with, and the key to reach it; providerName is for people.
data class Model(val provider: String, val name: String, val key: String, val providerName: String = provider)

// settings describes this phone to Xenon.
fun settings(context: Context, tools: Tools, model: Model?, thinkOn: String?): JSONObject =
    context.joinSettings("phone", "android").put("tools", JSONArray(tools.names))
        .put("model", who(model, thinkOn))
        .put("libs", context.applicationInfo.nativeLibraryDir) // llama-server for local models
        .put("hears", JSONArray(hears(context)))

// hears is what Heard and NoticeListener tell plugins of on this phone.
private fun hears(context: Context): List<String> {
    val always = listOf("notice", "notice_removed", "power", "screen", "place", "bluetooth", "focus")
    return if (context.hasMotionSensor()) always + "motion" else always
}

// who is who answers, as Go's model call and settings take it: {} when nothing does.
fun who(model: Model?, thinkOn: String?): JSONObject {
    val who = JSONObject()
    if (model != null) {
        who.put("provider", model.provider).put("name", model.name)
        // An account's model, such as ChatGPT's, signs in instead of a key.
        if (model.key.isNotEmpty()) who.put("key", model.key)
    }
    if (thinkOn != null) who.put("thinkOn", thinkOn)
    return who
}
