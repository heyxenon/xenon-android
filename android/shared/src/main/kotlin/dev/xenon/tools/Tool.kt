package dev.xenon.tools

import dev.xenon.access.Access
import org.json.JSONObject

// Tool is one tool an app runs. Go describes it to the model, in
// shared/libxenon/tools/catalogue/<size>/<name>.jsonc.
interface Tool {
    val name: String

    // needs is what the tool can't run without; AppTools checks it first.
    val needs: List<Access> get() = emptyList()

    // run returns the tool's result, or throws if it can't run.
    fun run(args: JSONObject): JSONObject
}
