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
        return screen.withPicture(screen.read())
    }
}

// withPicture is what the screen tool returns for content: its elements, and a picture when Android gives one.
fun ScreenService.withPicture(content: ScreenContent): JSONObject {
    val json = content.json()
    picture()?.let { json.put("picture", it) }
    return json
}
