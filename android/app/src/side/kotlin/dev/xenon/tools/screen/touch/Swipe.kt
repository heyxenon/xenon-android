package dev.xenon.tools.screen.touch

import dev.xenon.tools.Tool
import dev.xenon.tools.screen.ScreenAccess
import dev.xenon.tools.screen.ScreenService
import dev.xenon.tools.screen.guard.failIfTapsRow
import org.json.JSONObject

class Swipe : Tool {
    override val name = "swipe"
    override val needs = listOf(ScreenAccess)

    // run swipes across the middle half of the screen, away from the edges
    // that open the system's own gestures.
    override fun run(args: JSONObject): JSONObject {
        val screen = ScreenService.ready()
        screen.acting()
        val direction = args.getString("direction")
        val (from, to) = when (direction) {
            "up" -> screen.pixels(500, 750) to screen.pixels(500, 250)
            "down" -> screen.pixels(500, 250) to screen.pixels(500, 750)
            "left" -> screen.pixels(750, 500) to screen.pixels(250, 500)
            "right" -> screen.pixels(250, 500) to screen.pixels(750, 500)
            else -> error("direction is up, down, left or right.")
        }
        if (direction == "left" ||
            direction == "right"
        ) {
            screen.failIfTapsRow("sideways swipe", listOf(from, to))
        }
        screen.cursor.drag(from, to, ScreenService.SWIPE_MS)
        screen.swipe(from, to)
        return screen.looked("Swiped $direction")
    }
}
