package dev.xenon.tools

import dev.xenon.accessibility.ScreenAccess
import dev.xenon.accessibility.ScreenService
import org.json.JSONObject

// Each step but wait_for is the tool of the same name, given its one argument.
class Do(private val tools: Tools) : Tool {
    override val name = "do"
    override val needs = listOf(ScreenAccess)

    // run takes the steps in order. A failed step ends the run, and the screen
    // comes back with what failed.
    override fun run(args: JSONObject): JSONObject {
        val screen = ScreenService.ready()
        val steps = args.getJSONArray("steps")
        for (i in 0 until steps.length()) {
            val step = steps.getJSONObject(i)
            val kind = step.keys().next()
            val failure = runCatching { take(screen, kind, step.getString(kind)) }.exceptionOrNull()
            if (failure != null) return screen.settled().json().put("failure", "Step ${i + 1}, $kind: ${failure.message}")
        }
        return screen.settled().json()
    }

    private fun take(screen: ScreenService, kind: String, value: String) {
        if (kind == "wait_for") {
            screen.waitFor(value)
            return
        }
        val argument = arguments[kind] ?: error("$kind is not a step on Android.")
        tools.run(kind, JSONObject().put(argument, value))
    }

    private companion object {
        val arguments = mapOf("tap" to "ref", "type" to "text", "press_key" to "key", "swipe" to "direction", "open_app" to "app")
    }
}
