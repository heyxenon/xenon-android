package dev.xenon.plugins

import android.content.Context
import android.text.format.DateUtils
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import dev.xenon.permissions.exactAlarms
import dev.xenon.permissions.locationNeeds
import dev.xenon.permissions.nearbyDevices
import dev.xenon.shared.R
import dev.xenon.tools.notices.NoticeListener
import java.time.Instant

@StringRes
fun triggerWord(trigger: When) = if (trigger.at.isNotEmpty()) {
    R.string.plugins_on_time
} else {
    when ("${trigger.on}.${trigger.state}") {
        "notice." -> R.string.plugins_on_notice
        "notice_removed." -> R.string.plugins_on_notice_removed
        "reply." -> R.string.plugins_on_reply
        "signal." -> R.string.plugins_on_signal
        "motion." -> R.string.plugins_on_motion
        "screen.locked" -> R.string.plugins_on_screen_locked
        "screen.unlocked" -> R.string.plugins_on_screen_unlocked
        "power.plugged" -> R.string.plugins_on_power_plugged
        "power.unplugged" -> R.string.plugins_on_power_unplugged
        "power.low" -> R.string.plugins_on_power_low
        "power.okay" -> R.string.plugins_on_power_okay
        "place.enter" -> R.string.plugins_on_place_enter
        "place.exit" -> R.string.plugins_on_place_exit
        "bluetooth.connected" -> R.string.plugins_on_bluetooth_connected
        "bluetooth.gone" -> R.string.plugins_on_bluetooth_gone
        "focus.on" -> R.string.plugins_on_focus_on
        "focus.off" -> R.string.plugins_on_focus_off
        "presence.came" -> R.string.plugins_on_presence_came
        "presence.went" -> R.string.plugins_on_presence_went
        else -> R.string.plugins_on_run
    }
}

@StringRes
fun outcomeWord(outcome: String) = when (outcome) {
    "late" -> R.string.plugins_run_late

    "skipped" -> R.string.plugins_run_skipped

    "failed" -> R.string.plugins_run_failed

    "refused" -> R.string.plugins_run_refused

    // "ran", or an outcome this app doesn't know yet, followed by its why
    else -> R.string.plugins_run_ran
}

@DrawableRes
fun glyph(plugin: Plugin): Int {
    val first = plugin.triggers.firstOrNull() ?: return R.drawable.icon_plugins
    return when {
        first.at.isNotEmpty() -> R.drawable.icon_clock
        first.on == "place" -> R.drawable.icon_pin
        first.on in listOf("notice", "notice_removed") -> R.drawable.icon_notifications
        first.on == "screen" -> R.drawable.icon_lock
        first.on == "power" -> R.drawable.icon_battery
        first.on == "presence" -> R.drawable.icon_devices
        else -> R.drawable.icon_plugins
    }
}

// needed is the title of the permission a trigger waits for, while it's off.
@StringRes
fun needed(context: Context, trigger: When): Int? {
    val (title, accesses) = when {
        trigger.at.isNotEmpty() -> R.string.permissions_exact_alarms to exactAlarms(context)

        trigger.on in listOf("notice", "notice_removed", "focus") ->
            R.string.permissions_notices to listOf(NoticeListener.access(context))

        trigger.on == "place" ->
            R.string.permissions_location_always to locationNeeds(always = true)

        trigger.on == "bluetooth" -> R.string.permissions_nearby_devices to nearbyDevices()

        else -> return null
    }
    return title.takeIf { accesses.any { !it.granted(context) } }
}

fun shortTime(context: Context, time: Instant) = DateUtils.formatDateTime(
    context,
    time.toEpochMilli(),
    DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_ALL
)

// lacking is the title of a permission this phone lacks for the plugin; only this phone's can be seen.
@StringRes
fun lacking(context: Context, at: DevicePlugins, plugin: Plugin) =
    if (at.here) plugin.triggers.firstNotNullOfOrNull { needed(context, it) } else null

// summary is the one line under a plugin: what holds it, what it lacks, how its last run went, else what sets it off.
fun summary(context: Context, paused: Boolean, lacking: Int?, plugin: Plugin) = when {
    paused -> context.getString(R.string.plugins_paused)

    lacking != null -> context.getString(R.string.plugins_summary_needs, context.getString(lacking))

    plugin.problem.isNotEmpty() -> plugin.ran?.let {
        context.getString(R.string.plugins_summary_failed, shortTime(context, it))
    }
        ?: context.getString(R.string.plugins_summary_couldnt_run)

    else -> plugin.triggers.joinToString(" · ") { context.getString(triggerWord(it)) }
}
