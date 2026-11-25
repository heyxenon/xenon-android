package dev.xenon.tools.calendar

import android.content.Context
import dev.xenon.tools.Tool
import org.json.JSONObject

class AddEvent(private val context: Context) : Tool {
    override val name = "add_event"

    // Finding a calendar to write to reads the calendar list.
    override val needs = listOf(ReadCalendar, WriteCalendar)

    override fun run(args: JSONObject): JSONObject {
        val title = args.getString("title")
        val start = parseLocalTime(args.getString("start"))
        val minutes = args.optInt("minutes", 60)
        context.insertEvent(title, start, start.plusMinutes(minutes.toLong()))
        return JSONObject().put("title", title).put("start", localTimeFormat.format(start)).put("minutes", minutes)
    }
}
