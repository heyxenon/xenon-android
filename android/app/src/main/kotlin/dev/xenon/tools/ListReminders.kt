package dev.xenon.tools

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.provider.CalendarContract.Instances
import dev.xenon.access.Permission
import dev.xenon.calendar.localTime
import dev.xenon.calendar.utcDate
import java.time.Duration
import org.json.JSONArray
import org.json.JSONObject

// ListReminders lists the calendar events that alert, as add_reminder adds them.
class ListReminders(private val context: Context) : Tool {
    override val name = "list_reminders"
    override val needs = listOf(Permission(Manifest.permission.READ_CALENDAR, "your calendar"))

    override fun run(args: JSONObject): JSONObject {
        val limit = args.optInt("limit", 10)
        val now = System.currentTimeMillis()
        val nextYear = Instances.CONTENT_URI.buildUpon().apply {
            ContentUris.appendId(this, now)
            ContentUris.appendId(this, now + Duration.ofDays(366).toMillis())
        }.build()
        val columns = arrayOf(Instances.TITLE, Instances.BEGIN, Instances.ALL_DAY)
        val reminders = JSONArray()
        context.contentResolver.query(nextYear, columns, "${Instances.HAS_ALARM} = 1", null, Instances.BEGIN)?.use { rows ->
            val titleColumn = rows.getColumnIndexOrThrow(Instances.TITLE)
            val beginColumn = rows.getColumnIndexOrThrow(Instances.BEGIN)
            val allDayColumn = rows.getColumnIndexOrThrow(Instances.ALL_DAY)
            while (reminders.length() < limit && rows.moveToNext()) {
                val begin = rows.getLong(beginColumn)
                val allDay = rows.getInt(allDayColumn) == 1
                val reminder = JSONObject().put("title", rows.getString(titleColumn).orEmpty())
                if (allDay) {
                    reminder.put("start", utcDate(begin))
                } else {
                    reminder.put("start", localTime(begin))
                }
                reminders.put(reminder)
            }
        }
        return JSONObject().put("reminders", reminders)
    }
}
