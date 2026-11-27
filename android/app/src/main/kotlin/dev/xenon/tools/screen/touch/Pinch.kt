package dev.xenon.tools.screen.touch

import dev.xenon.tools.Tool
import dev.xenon.tools.screen.ScreenAccess
import dev.xenon.tools.screen.ScreenService
import dev.xenon.tools.screen.guard.failIfTapsRow
import org.json.JSONObject

class Pinch : Tool {
    override val name = "pinch"
    override val needs = listOf(ScreenAccess)

    override fun run(args: JSONObject): JSONObject {
        val screen = ScreenService.ready()
        val at = screen.pixels(args.getInt("x"), args.getInt("y"))
        val out = args.getString("direction") == "out"
        // points are where the gesture touches: a swipe's ends, a pinch's centre.
        screen.failIfTapsRow("pinch", listOf(at))
        if (args.has("seconds")) {
            screen.pinch(at, out, (args.getDouble("seconds") * 1000).toLong())
        } else {
            screen.pinch(at, out)
        }
        return screen.settled().json()
    }
}
