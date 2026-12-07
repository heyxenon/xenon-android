package dev.xenon.tools

import android.content.Context
import dev.xenon.access.Gate
import dev.xenon.access.InFront
import dev.xenon.shared.R
import dev.xenon.tools.apps.OpenApp
import dev.xenon.tools.clock.SetAlarm
import dev.xenon.tools.clock.SetTimer
import dev.xenon.tools.device.DeviceState
import dev.xenon.tools.device.Vibrate
import dev.xenon.tools.sensors.HeartRate
import dev.xenon.tools.sensors.Steps

// Tools are the tools this watch offers, one per line in alphabetical order.
class Tools(context: Context, gate: Gate) : AppTools(gate) {
    // Android lets the app start other apps' screens only while it's in front.
    private val startsScreens = InFront(R.string.access_open_xenon_on_watch)

    override val all = listOf(
        DeviceState(context),
        HeartRate(context),
        OpenApp(context, startsScreens),
        SetAlarm(context, startsScreens),
        SetTimer(context, startsScreens),
        Steps(context),
        Vibrate(context),
    )
}
