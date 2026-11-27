package dev.xenon.tools.screen.read

import dev.xenon.tools.Tool
import dev.xenon.tools.screen.ScreenAccess
import dev.xenon.tools.screen.ScreenService
import org.json.JSONObject

class Screen : Tool {
    override val name = "screen"
    override val needs = listOf(ScreenAccess)

    override fun run(args: JSONObject): JSONObject {
        val screen = ScreenService.ready()
        val content = screen.read().json()
        screen.picture()?.let { content.put("picture", it) }
        return content
    }
}
