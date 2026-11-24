package dev.xenon.tools

import android.Manifest
import android.content.Context
import dev.xenon.access.Permission
import dev.xenon.calendar.insertEvent
import dev.xenon.calendar.localTimeFormat
import dev.xenon.calendar.parseLocalTime
import org.json.JSONObject

class AddEvent(private val context: Context) : Tool {
    override val name = "add_event"

    // Finding a calendar to write to reads the calendar list.
    override val needs = listOf(
        Permission(Manifest.permission.READ_CALENDAR, "your calendar"),
        Permission(Manifest.permission.WRITE_CALENDAR, "your calendar"),
    )

    override fun run(args: JSONObject): JSONObject {
        val title = args.getString("title")
        val start = parseLocalTime(args.getString("start"))
        val minutes = args.optInt("minutes", 60)
        context.insertEvent(title, start, start.plusMinutes(minutes.toLong()))
        return JSONObject().put("title", title).put("start", localTimeFormat.format(start)).put("minutes", minutes)
    }
}
