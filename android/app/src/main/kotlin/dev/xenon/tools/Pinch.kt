package dev.xenon.tools

import dev.xenon.accessibility.ScreenAccess
import dev.xenon.accessibility.ScreenService
import org.json.JSONObject

class Pinch : Tool {
    override val name = "pinch"
    override val needs = listOf(ScreenAccess)

    override fun run(args: JSONObject): JSONObject {
        val screen = ScreenService.ready()
        val at = screen.pixels(args.getInt("x"), args.getInt("y"))
        val out = args.getString("direction") == "out"
        if (args.has("seconds")) {
            screen.pinch(at, out, (args.getDouble("seconds") * 1000).toLong())
        } else {
            screen.pinch(at, out)
        }
        return screen.settled().json()
    }
}
