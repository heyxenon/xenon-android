package dev.xenon.tools

import android.Manifest
import android.content.Context
import android.provider.CalendarContract.Instances
import dev.xenon.access.Permission
import dev.xenon.calendar.localTime
import dev.xenon.calendar.utcDate
import java.time.Duration
import org.json.JSONArray
import org.json.JSONObject

class ListEvents(private val context: Context) : Tool {
    override val name = "list_events"
    override val needs = listOf(Permission(Manifest.permission.READ_CALENDAR, "your calendar"))

    override fun run(args: JSONObject): JSONObject {
        val now = System.currentTimeMillis()
        val until = now + Duration.ofDays(args.optLong("days", 7)).toMillis()
        val columns = arrayOf(Instances.TITLE, Instances.BEGIN, Instances.END, Instances.ALL_DAY)
        val events = JSONArray()
        Instances.query(context.contentResolver, columns, now, until).use { rows ->
            val titleColumn = rows.getColumnIndexOrThrow(Instances.TITLE)
            val beginColumn = rows.getColumnIndexOrThrow(Instances.BEGIN)
            val endColumn = rows.getColumnIndexOrThrow(Instances.END)
            val allDayColumn = rows.getColumnIndexOrThrow(Instances.ALL_DAY)
            while (rows.moveToNext()) {
                val begin = rows.getLong(beginColumn)
                val end = rows.getLong(endColumn)
                val allDay = rows.getInt(allDayColumn) == 1
                val event = JSONObject().put("title", rows.getString(titleColumn).orEmpty()).put("all_day", allDay)
                if (allDay) {
                    // A day-long event ends at the next midnight, so its last day is a moment before.
                    event.put("start", utcDate(begin)).put("end", utcDate(end - 1))
                } else {
                    event.put("start", localTime(begin)).put("end", localTime(end))
                }
                events.put(event)
            }
        }
        return JSONObject().put("events", events)
    }
}
