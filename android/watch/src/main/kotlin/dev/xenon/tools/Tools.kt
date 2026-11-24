package dev.xenon.tools

import android.content.Context
import dev.xenon.access.Gate
import dev.xenon.tools.apps.OpenApp
import dev.xenon.tools.clock.SetAlarm
import dev.xenon.tools.clock.SetTimer
import dev.xenon.tools.device.DeviceState
import dev.xenon.tools.device.Vibrate
import dev.xenon.tools.sensors.HeartRate
import dev.xenon.tools.sensors.Steps

// Tools are the tools this watch offers, one per line in alphabetical order.
class Tools(context: Context, gate: Gate) : AppTools(gate) {
    override val all = listOf(
        DeviceState(context),
        HeartRate(context),
        OpenApp(context),
        SetAlarm(context),
        SetTimer(context),
        Steps(context),
        Vibrate(context),
    )
}
