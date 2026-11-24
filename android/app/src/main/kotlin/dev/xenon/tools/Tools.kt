package dev.xenon.tools

import android.content.Context
import org.json.JSONObject

// Tool is one tool this app runs. Go describes it to the model, in
// shared/libxenon/tools/<name>.jsonc.
interface Tool {
    val name: String

    // run returns the tool's result, or throws if it can't run.
    fun run(args: JSONObject): JSONObject
}

// Tools are the tools this app offers, one per line in alphabetical order.
class Tools(context: Context) {
    private val all = listOf(
        DeviceState(context),
        ListApps(context),
        OpenApp(context),
        SetTimer(context),
    ).associateBy { it.name }
    val names = all.keys.toList()

    fun run(name: String, args: JSONObject): JSONObject = (all[name] ?: error("no tool named $name")).run(args)
}
