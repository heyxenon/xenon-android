package dev.xenon.calendar

import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

// The calendar tools take and give local times as 2026-11-02 15:30.
val localTimeFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

// localTime gives a calendar time, in milliseconds, as a local time.
fun localTime(millis: Long): String = localTimeFormat.format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))

// utcDate gives a day-long event's date, which the calendar keeps at midnight UTC.
fun utcDate(millis: Long): String = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate().toString()
