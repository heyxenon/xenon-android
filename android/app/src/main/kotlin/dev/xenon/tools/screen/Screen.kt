package dev.xenon.tools.screen

import dev.xenon.tools.Tool
import org.json.JSONObject

class Screen : Tool {
    override val name = "screen"
    override val needs = listOf(ScreenAccess)

    override fun run(args: JSONObject): JSONObject = ScreenService.ready().read().json()
}
