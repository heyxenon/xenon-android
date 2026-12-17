package dev.xenon.tools.calendar

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import dev.xenon.access.Permission
import dev.xenon.shared.R
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

// CalendarAccess is what every calendar tool needs. Reading and writing go
// together, so the person is asked once, not again when xenon first adds an event.
val CalendarAccess = listOf(
    Permission(
        Manifest.permission.READ_CALENDAR,
        R.string.access_your_calendar,
        R.string.access_needs_calendar
    ),
    Permission(
        Manifest.permission.WRITE_CALENDAR,
        R.string.access_your_calendar,
        R.string.access_needs_calendar
    )
)

// The calendar tools take and give local times as 2026-11-02 15:30.
val localTimeFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

// localTime gives a calendar time, in milliseconds, as a local time.
fun localTime(millis: Long): String =
    localTimeFormat.format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))

// utcDate gives a day-long event's date, which the calendar keeps at midnight UTC.
fun utcDate(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate().toString()

// parseLocalTime reads a local time such as 2026-11-02 15:30.
fun parseLocalTime(text: String): ZonedDateTime = try {
    LocalDateTime.parse(text, localTimeFormat).atZone(ZoneId.systemDefault())
} catch (_: DateTimeParseException) {
    error("The time $text isn't like 2026-11-02 15:30.")
}

// insertEvent adds an event to the person's calendar and returns its id.
fun Context.insertEvent(title: String, start: ZonedDateTime, end: ZonedDateTime): Long {
    val event = ContentValues().apply {
        put(Events.CALENDAR_ID, writableCalendar())
        put(Events.TITLE, title)
        put(Events.DTSTART, start.toInstant().toEpochMilli())
        put(Events.DTEND, end.toInstant().toEpochMilli())
        put(Events.EVENT_TIMEZONE, start.zone.id)
    }
    val added =
        contentResolver.insert(Events.CONTENT_URI, event)
            ?: error("The calendar didn't take the event.")
    return ContentUris.parseId(added)
}

// writableCalendar is the calendar new events go in: the primary one the
// person can write to, or else any they can.
private fun Context.writableCalendar(): Long {
    val writable = "${Calendars.VISIBLE} = 1 AND " +
        "${Calendars.CALENDAR_ACCESS_LEVEL} >= ${Calendars.CAL_ACCESS_CONTRIBUTOR}"
    contentResolver.query(
        Calendars.CONTENT_URI,
        arrayOf(Calendars._ID),
        writable,
        null,
        "${Calendars.IS_PRIMARY} DESC"
    ).use { rows ->
        if (rows == null || !rows.moveToFirst()) error("This phone has no calendar to add to.")
        return rows.getLong(0)
    }
}
