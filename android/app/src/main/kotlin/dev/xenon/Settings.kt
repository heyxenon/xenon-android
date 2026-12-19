package dev.xenon

import android.content.Context
import dev.xenon.plugins.hears
import dev.xenon.tools.AppTools
import org.json.JSONArray
import org.json.JSONObject

// Model is the model the agent thinks with, and the key to reach it; providerName is for people.
data class Model(
    val provider: String,
    val name: String,
    val key: String,
    val providerName: String = provider
)

// settings describes this phone or TV to Xenon. A TV has no browser to sign in with, so it joins with a code.
fun settings(context: Context, tools: AppTools, model: Model?, thinkOn: String?): JSONObject =
    context.joinSettings(
        if (context.isTv) "tv" else "phone",
        if (context.isTv) "androidtv" else "android"
    )
        .put("tools", JSONArray(tools.names))
        .put("joinWithCode", context.isTv)
        .put("model", who(model, thinkOn))
        .put("libs", context.applicationInfo.nativeLibraryDir) // llama-server for local models
        .put("hears", JSONArray(context.hears()))
        .put("noticeReply", true) // a notice here can take a typed reply
        .put("scheme", BuildConfig.SCHEME) // the sign-in page's way back to this build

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
