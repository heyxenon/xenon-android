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

    // calls are what else Go may ask this app by name, such as the play
    // build's "files.open", which reaches a file outside Go's paths.
    protected open val calls: Map<String, (JSONObject) -> JSONObject> = emptyMap()

    val names get() = all.map { it.name }

    fun run(name: String, args: JSONObject): JSONObject {
        val tool = all.firstOrNull { it.name == name } ?: error("There is no tool named $name.")
        gate.require(tool.needs)
        return tool.run(args)
    }

    // answer runs the call in a "tool" event and returns what goes back in
    // call("result"): the tool's result, or why it failed. Go also asks for
    // the state of accesses as "granted", the person a yes or no question as
    // "ask", and a notice shown as "notify"; none is one of the tools.
    fun answer(event: String): String {
        val call = JSONObject(event)
        val name = call.getString("name")
        val args = call.optJSONObject("arguments") ?: JSONObject()
        val answer = JSONObject().put("id", call.getString("id"))
        runCatching {
            when (name) {
                "granted" -> granted(args.getJSONArray("accesses"))

                "ask" -> JSONObject().put(
                    "yes",
                    ask(
                        args.getJSONObject("question").toString(),
                        args.getJSONObject("yes").toString()
                    )
                )

                "notify" -> JSONObject().put("posted", notify(args))

                in calls -> calls.getValue(name)(args)

                else -> run(name, args)
            }
        }
            .onSuccess { answer.put("result", it) }
            .onFailure { answer.put("error", it.message ?: it.toString()) }
        return answer.toString()
    }

    // accessesNamed are the app's accesses Go names what, such as both
    // calendar permissions for "your calendar", or its files for "files".
    fun accessesNamed(what: String): List<Access> = (
        listOfNotNull(accesses[what]) + all.flatMap {
            it.needs
        }.filter { gate.name(it) == what }
        ).distinctBy { (it as? Permission)?.name ?: it }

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
    protected open fun ask(question: String, yes: String): Boolean =
        error("xenon can't ask the person on this device.")

    // notify shows Go's notice and reports whether Android shows it; only an
    // app that posts notices can.
    protected open fun notify(notice: JSONObject): Boolean =
        error("xenon can't show notices on this device.")
}
