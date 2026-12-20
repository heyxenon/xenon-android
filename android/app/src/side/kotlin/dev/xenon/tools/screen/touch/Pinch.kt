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
        screen.acting()
        val at = screen.pixels(args.getInt("x"), args.getInt("y"))
        val out = args.getString("direction") == "out"
        // points are where the gesture touches: a swipe's ends, a pinch's centre.
        screen.failIfTapsRow("pinch", listOf(at))
        val millis =
            if (args.has("seconds")) {
                (args.getDouble("seconds") * 1000).toLong()
            } else {
                ScreenService.SWIPE_MS
            }
        screen.cursor.pinch(at, out, millis)
        screen.pinch(at, out, millis)
        return screen.looked(
            "Pinched ${args.getString("direction")} at ${args.getInt("x")}, ${args.getInt("y")}"
        )
    }
}
