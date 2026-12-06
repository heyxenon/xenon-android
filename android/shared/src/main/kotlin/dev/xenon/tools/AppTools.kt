package dev.xenon.tools

import dev.xenon.access.Access
import dev.xenon.access.Gate
import dev.xenon.access.Permission
import org.json.JSONArray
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
    // call("result"): the tool's result, or why it failed. Go also asks the
    // gate for an access as "allow", for the state of accesses as "granted",
    // and the person a yes or no question as "ask"; none is one of the tools.
    fun answer(event: String): String {
        val call = JSONObject(event)
        val name = call.getString("name")
        val args = call.optJSONObject("arguments") ?: JSONObject()
        val answer = JSONObject().put("id", call.getString("id"))
        runCatching {
            when (name) {
                "allow" -> allow(args.getString("access"))
                "granted" -> granted(args.getJSONArray("accesses"))
                "ask" -> JSONObject().put("yes", ask(args.getJSONObject("question").toString(), args.getJSONObject("yes").toString()))
                else -> run(name, args)
            }
        }
            .onSuccess { answer.put("result", it) }
            .onFailure { answer.put("error", it.message ?: it.toString()) }
        return answer.toString()
    }

    // accessesNamed are the app's accesses Go names what, such as both
    // calendar permissions for "your calendar".
    fun accessesNamed(what: String): List<Access> =
        (all.flatMap { it.needs } + accesses.values).filter { it.what == what }.distinctBy { (it as? Permission)?.name ?: it }

    // allow answers {} once the access is granted, and otherwise fails as the gate does.
    private fun allow(name: String): JSONObject {
        val access = accesses[name] ?: error("xenon can't give access to $name on this device.")
        gate.require(listOf(access))
        return JSONObject()
    }

    // granted answers whether each access Go names is allowed, leaving out those this app doesn't have.
    private fun granted(names: JSONArray): JSONObject {
        val answer = JSONObject()
        for (i in 0 until names.length()) {
            val what = names.getString(i)
            val named = accessesNamed(what)
            if (named.isNotEmpty()) answer.put(what, gate.allows(named))
        }
        return answer
    }

    // ask waits for the person to answer question, Go's words, with Cancel or
    // yes; only an app with a screen to ask on can.
    protected open fun ask(question: String, yes: String): Boolean = error("xenon can't ask the person on this device.")
}
