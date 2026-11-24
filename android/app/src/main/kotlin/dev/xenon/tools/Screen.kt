package dev.xenon.tools

import dev.xenon.accessibility.ScreenAccess
import dev.xenon.accessibility.ScreenService
import org.json.JSONObject

class Screen : Tool {
    override val name = "screen"
    override val needs = listOf(ScreenAccess)

    override fun run(args: JSONObject): JSONObject = ScreenService.ready().read().json()
}
