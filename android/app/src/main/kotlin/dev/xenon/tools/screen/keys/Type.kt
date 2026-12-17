package dev.xenon.tools.screen.keys

import dev.xenon.tools.Tool
import dev.xenon.tools.screen.ScreenAccess
import dev.xenon.tools.screen.ScreenService
import dev.xenon.tools.screen.read.centreNow
import org.json.JSONObject

class Type : Tool {
    override val name = "type"
    override val needs = listOf(ScreenAccess)

    override fun run(args: JSONObject): JSONObject {
        val screen = ScreenService.ready()
        screen.acting()
        val field = screen.focusedField()
        screen.cursor.type(field.centreNow())
        val text = args.getString("text")
        val typed = screen.typeInto(field, text, args.optBoolean("clear"))
        val checked =
            typed.holds?.let { "the field holds “$it”" }
                ?: "a password's characters can't be read back"
        return screen.looked("Typed “$text”; ${typed.how}", checked)
    }
}
