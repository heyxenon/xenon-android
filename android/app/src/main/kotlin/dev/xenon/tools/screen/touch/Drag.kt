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
        screen.acting()
        val from = screen.pixels(args.getInt("from_x"), args.getInt("from_y"))
        val to = screen.pixels(args.getInt("to_x"), args.getInt("to_y"))
        // A drag that doesn't move is a tap.
        if (from == to) error("A drag needs two different points.")
        val millis =
            if (args.has("seconds")) {
                (args.getDouble("seconds") * 1000).toLong()
            } else {
                ScreenService.SWIPE_MS
            }
        screen.cursor.drag(from, to, millis)
        screen.swipe(from, to, millis)
        return screen.looked(
            "Dragged from ${args.getInt("from_x")}, ${args.getInt("from_y")} to ${args.getInt(
                "to_x"
            )}, ${args.getInt("to_y")}"
        )
    }
}
