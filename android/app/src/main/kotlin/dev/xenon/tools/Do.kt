package dev.xenon.tools

import dev.xenon.tools.screen.ScreenAccess
import dev.xenon.tools.screen.ScreenContent
import dev.xenon.tools.screen.ScreenService
import dev.xenon.tools.screen.Tap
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
        // Each step reads the screen again, which numbers its refs anew, so the
        // refs that tap steps name are found first, on the screen the model read.
        val tapped = mutableMapOf<Int, ScreenContent.Element>()
        for (i in 0 until steps.length()) {
            val ref = steps.getJSONObject(i).optString("tap")
            if (ScreenContent.isRef(ref)) tapped[i] = screen.element(ref)
        }
        for (i in 0 until steps.length()) {
            val step = steps.getJSONObject(i)
            val kind = step.keys().next()
            val failure = runCatching { take(screen, kind, step.getString(kind), tapped[i]) }.exceptionOrNull()
            if (failure != null) return screen.settled().json().put("failure", "Step ${i + 1}, $kind: ${failure.message}")
        }
        return screen.settled().json()
    }

    // take takes one step. A tap step taps the element its ref named, or else
    // the one its label names now.
    private fun take(screen: ScreenService, kind: String, value: String, tapping: ScreenContent.Element?) {
        if (kind == "wait_for") {
            screen.waitFor(value)
            return
        }
        if (kind == "tap") {
            Tap.press(screen, value, tapping ?: screen.element(value))
            screen.settled()
            return
        }
        val argument = arguments[kind] ?: error("$kind is not a step on Android.")
        tools.run(kind, JSONObject().put(argument, value))
    }

    private companion object {
        val arguments = mapOf("type" to "text", "press_key" to "key", "swipe" to "direction", "open_app" to "app")
    }
}
