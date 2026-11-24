package dev.xenon.tools

import dev.xenon.access.Gate
import org.json.JSONObject

// AppTools runs the tools an app lists, each once the gate lets it through.
abstract class AppTools(private val gate: Gate) {
    protected abstract val all: List<Tool>

    val names get() = all.map { it.name }

    fun run(name: String, args: JSONObject): JSONObject {
        val tool = all.firstOrNull { it.name == name } ?: error("There is no tool named $name.")
        gate.require(tool.needs)
        return tool.run(args)
    }

    // answer runs the call in a "tool" event and returns what goes back in
    // call("result"): the tool's result, or why it failed.
    fun answer(event: String): String {
        val call = JSONObject(event)
        val answer = JSONObject().put("id", call.getString("id"))
        runCatching { run(call.getString("name"), call.optJSONObject("arguments") ?: JSONObject()) }
            .onSuccess { answer.put("result", it) }
            .onFailure { answer.put("error", it.message ?: it.toString()) }
        return answer.toString()
    }
}
