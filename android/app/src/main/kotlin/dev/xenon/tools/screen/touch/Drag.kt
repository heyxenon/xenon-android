package dev.xenon.tools.screen.touch

import dev.xenon.tools.Tool
import dev.xenon.tools.screen.ScreenAccess
import dev.xenon.tools.screen.ScreenService
import org.json.JSONObject

class Drag : Tool {
    override val name = "drag"
    override val needs = listOf(ScreenAccess)

    override fun run(args: JSONObject): JSONObject {
        val screen = ScreenService.ready()
        val from = screen.pixels(args.getInt("from_x"), args.getInt("from_y"))
        val to = screen.pixels(args.getInt("to_x"), args.getInt("to_y"))
        // A drag that doesn't move is a tap.
        if (from == to) error("A drag needs two different points.")
        if (args.has("seconds")) {
            screen.swipe(from, to, (args.getDouble("seconds") * 1000).toLong())
        } else {
            screen.swipe(from, to)
        }
        return screen.settled().json()
    }
}
