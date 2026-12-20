package dev.xenon.tools

import dev.xenon.tools.screen.ScreenAccess
import dev.xenon.tools.screen.ScreenService
import dev.xenon.tools.screen.read.ScreenContent
import dev.xenon.tools.screen.touch.Tap
import org.json.JSONObject

// Each step but wait_for is the tool of the same name, given its one argument.
class Do(private val tools: AppTools) : Tool {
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
        // The steps are meant for the app in front now, or the one an open_app
        // step opens. Another app that comes to the front, by the person or by
        // a step, stops the run before it acts there.
        var front = screen.frontPackage()
        for (i in 0 until steps.length()) {
            val now = screen.frontPackage()
            if (now != front) {
                val app = if (now.isEmpty()) "another app" else screen.appName(now)
                return stopped(screen, "Step ${i + 1} stopped: $app came to the front.")
            }
            val step = steps.getJSONObject(i)
            val kind = step.keys().next()
            val failure =
                runCatching { take(screen, kind, step.getString(kind), tapped[i]) }
                    .exceptionOrNull()
            // A stopped call ends at once instead of failing its step.
            if (failure is InterruptedException) throw failure
            if (failure != null) return stopped(screen, "Step ${i + 1}, $kind: ${failure.message}")
            if (kind == "open_app") front = screen.frontPackage()
        }
        return screen.looked("Took all ${steps.length()} steps")
    }

    // stopped returns the screen as the run left it, with why it stopped.
    private fun stopped(screen: ScreenService, failure: String): JSONObject =
        screen.look(JSONObject().put("failure", failure))

    // take takes one step. A tap step taps the element its ref named, or else
    // the one its label names now.
    private fun take(
        screen: ScreenService,
        kind: String,
        value: String,
        tapping: ScreenContent.Element?
    ) {
        if (kind == "wait_for") {
            screen.waitFor(value)
            return
        }
        if (kind == "tap") {
            Tap.press(screen, tapping ?: screen.element(value))
            screen.settled()
            return
        }
        val argument = arguments[kind] ?: error("$kind is not a step on Android.")
        screen.withoutPictures { tools.run(kind, JSONObject().put(argument, value)) }
    }

    private companion object {
        val arguments =
            mapOf(
                "type" to "text",
                "press_key" to "key",
                "swipe" to "direction",
                "open_app" to "app"
            )
    }
}
