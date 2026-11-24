package dev.xenon.tools

import dev.xenon.accessibility.ScreenAccess
import dev.xenon.accessibility.ScreenService
import org.json.JSONObject

class Swipe : Tool {
    override val name = "swipe"
    override val needs = listOf(ScreenAccess)

    // run swipes across the middle half of the screen, away from the edges
    // that open the system's own gestures.
    override fun run(args: JSONObject): JSONObject {
        val screen = ScreenService.ready()
        when (args.getString("direction")) {
            "up" -> screen.swipe(screen.pixels(500, 750), screen.pixels(500, 250))
            "down" -> screen.swipe(screen.pixels(500, 250), screen.pixels(500, 750))
            "left" -> screen.swipe(screen.pixels(750, 500), screen.pixels(250, 500))
            "right" -> screen.swipe(screen.pixels(250, 500), screen.pixels(750, 500))
            else -> error("The direction is up, down, left or right.")
        }
        return screen.settled().json()
    }
}
