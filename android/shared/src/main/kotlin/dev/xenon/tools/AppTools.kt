package dev.xenon.tools

import dev.xenon.access.Access
import dev.xenon.access.Gate
import org.json.JSONObject

// AppTools runs the tools an app lists, each once the gate lets it through.
abstract class AppTools(private val gate: Gate) {
    protected abstract val all: List<Tool>

    // accesses are what Go may ask this app's gate for by name, such as
    // "files" before it reads outside xenon's folder.
    protected open val accesses: Map<String, Access> = emptyMap()

    val names get() = all.map { it.name }

    fun run(name: String, args: JSONObject): JSONObject {
        val tool = all.firstOrNull { it.name == name } ?: error("There is no tool named $name.")
        gate.require(tool.needs)
        return tool.run(args)
    }

    // answer runs the call in a "tool" event and returns what goes back in
    // call("result"): the tool's result, or why it failed. Go asks for an
    // access the same way, as the call "allow", which isn't one of the tools.
    fun answer(event: String): String {
        val call = JSONObject(event)
        val name = call.getString("name")
        val args = call.optJSONObject("arguments") ?: JSONObject()
        val answer = JSONObject().put("id", call.getString("id"))
        runCatching { if (name == "allow") allow(args.getString("access")) else run(name, args) }
            .onSuccess { answer.put("result", it) }
            .onFailure { answer.put("error", it.message ?: it.toString()) }
        return answer.toString()
    }

    // allow answers {} once the access is granted, and otherwise fails as the
    // gate does, having asked the person.
    private fun allow(name: String): JSONObject {
        val access = accesses[name] ?: error("xenon can't give access to $name on this device.")
        gate.require(listOf(access))
        return JSONObject()
    }
}
