package dev.xenon.tools

import android.content.Context
import dev.xenon.access.Gate
import dev.xenon.filesAccess
import dev.xenon.flavorCalls
import dev.xenon.flavorTools
import dev.xenon.plugins.PluginNotice
import dev.xenon.startsScreens
import dev.xenon.tools.apps.ListApps
import dev.xenon.tools.calendar.AddEvent
import dev.xenon.tools.calendar.AddReminder
import dev.xenon.tools.calendar.ListEvents
import dev.xenon.tools.calendar.ListReminders
import dev.xenon.tools.clock.SetAlarm
import dev.xenon.tools.clock.SetTimer
import dev.xenon.tools.device.DeviceState
import dev.xenon.tools.device.DoNotDisturb
import dev.xenon.tools.device.Vibrate
import dev.xenon.tools.location.WhereAmI
import dev.xenon.tools.media.Media
import dev.xenon.tools.notices.ActOnNotice
import dev.xenon.tools.notices.ReadNotices
import dev.xenon.tools.ring.Ring
import dev.xenon.tools.ring.RingStop
import org.json.JSONObject

// Tools are the tools this app offers, one per line in alphabetical order,
// then the build's own (Flavor.kt).
// asks shows Go's yes or no question to the person and waits for the answer.
class Tools(
    private val context: Context,
    gate: Gate,
    private val asks: (question: String, yes: String) -> Boolean
) : AppTools(gate) {
    override val all = listOf(
        ActOnNotice(context),
        AddEvent(context),
        AddReminder(context),
        DeviceState(context),
        DoNotDisturb(context),
        ListApps(context),
        ListEvents(context),
        ListReminders(context),
        Media(context),
        ReadNotices(context),
        Ring(context),
        RingStop(context),
        SetAlarm(context, startsScreens),
        SetTimer(context, startsScreens),
        Vibrate(context),
        WhereAmI(context)
    ) + flavorTools(context)

    override val accesses = filesAccess(context)?.let { mapOf("files" to it) }.orEmpty()

    override val calls = flavorCalls(context)

    override fun ask(question: String, yes: String) = asks(question, yes)

    override fun notify(notice: JSONObject) = PluginNotice.show(context, notice)
}
