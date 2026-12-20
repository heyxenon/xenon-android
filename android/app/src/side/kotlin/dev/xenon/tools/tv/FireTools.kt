package dev.xenon.tools.tv

import dev.xenon.tools.Tool
import org.json.JSONObject

// FirePress presses the TV remote's buttons, in order.
class FirePress(private val tv: FireTv) : Tool {
    override val name = "press"

    override fun run(args: JSONObject): JSONObject {
        tv.control()
        val keys = args.getJSONArray("keys")
        for (i in 0 until keys.length()) tv.remote.press(keys.getString(i))
        if (args.optBoolean("quick")) return JSONObject()
        return tv.shown()
    }
}

// FireType types with the TV's own keyboard.
class FireType(private val tv: FireTv) : Tool {
    override val name = "type"

    override fun run(args: JSONObject): JSONObject {
        tv.control()
        tv.remote.type(args.getString("text"))
        return tv.shown()
    }
}

// FireScreen is the TV's picture; Fire OS lets no app read another's elements.
class FireScreen(private val tv: FireTv) : Tool {
    override val name = "screen"

    override fun run(args: JSONObject): JSONObject {
        tv.see()
        return JSONObject().put("picture", tv.screen.picture())
    }
}
