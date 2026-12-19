package dev.xenon.tools.screen.touch

import dev.xenon.tools.Tool
import dev.xenon.tools.screen.ScreenAccess
import dev.xenon.tools.screen.ScreenService
import org.json.JSONObject

class TapAt : Tool {
    override val name = "tap_at"
    override val needs = listOf(ScreenAccess)

    override fun run(args: JSONObject): JSONObject {
        val screen = ScreenService.ready()
        screen.acting()
        val at = screen.pixels(args.getInt("x"), args.getInt("y"))
        val held = (args.optDouble("seconds", 0.0) * 1000).toLong()
        screen.cursor.tap(at, held)
        screen.tap(at, held)
        val holding = if (held > 0) " for $held ms" else ""
        return screen.looked("Tapped ${args.getInt("x")}, ${args.getInt("y")}$holding")
    }
}
