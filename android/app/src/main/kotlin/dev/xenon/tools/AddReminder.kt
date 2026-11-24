package dev.xenon.tools

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.provider.CalendarContract.Events
import android.provider.CalendarContract.Reminders
import dev.xenon.access.Permission
import dev.xenon.calendar.insertEvent
import dev.xenon.calendar.localTimeFormat
import dev.xenon.calendar.parseLocalTime
import org.json.JSONObject

// AddReminder adds a reminder as a calendar event that alerts when it starts.
class AddReminder(private val context: Context) : Tool {
    override val name = "add_reminder"

    // Finding a calendar to write to reads the calendar list.
    override val needs = listOf(
        Permission(Manifest.permission.READ_CALENDAR, "your calendar"),
        Permission(Manifest.permission.WRITE_CALENDAR, "your calendar"),
    )

    override fun run(args: JSONObject): JSONObject {
        val title = args.getString("title")
        val start = parseLocalTime(args.getString("start"))
        val event = context.insertEvent(title, start, start)
        val alert = ContentValues().apply {
            put(Reminders.EVENT_ID, event)
            put(Reminders.MINUTES, 0)
            put(Reminders.METHOD, Reminders.METHOD_ALERT)
        }
        if (context.contentResolver.insert(Reminders.CONTENT_URI, alert) == null) {
            // An event that never alerts isn't a reminder, so it goes too.
            context.contentResolver.delete(ContentUris.withAppendedId(Events.CONTENT_URI, event), null, null)
            error("The calendar didn't take the reminder.")
        }
        return JSONObject().put("title", title).put("start", localTimeFormat.format(start))
    }
}
