package dev.xenon.tools

import dev.xenon.accessibility.ScreenAccess
import dev.xenon.accessibility.ScreenService
import org.json.JSONObject

class TapAt : Tool {
    override val name = "tap_at"
    override val needs = listOf(ScreenAccess)

    override fun run(args: JSONObject): JSONObject {
        val screen = ScreenService.ready()
        val at = screen.pixels(args.getInt("x"), args.getInt("y"))
        val held = (args.optDouble("seconds", 0.0) * 1000).toLong()
        screen.tap(at, held)
        return screen.settled().json()
    }
}
