package dev.xenon.tools

import android.content.Context
import dev.xenon.access.Gate
import dev.xenon.plugins.PluginNotice
import dev.xenon.tools.apps.ListApps
import dev.xenon.tools.apps.OpenApp
import dev.xenon.tools.calendar.AddEvent
import dev.xenon.tools.calendar.AddReminder
import dev.xenon.tools.calendar.ListEvents
import dev.xenon.tools.calendar.ListReminders
import dev.xenon.tools.clock.SetAlarm
import dev.xenon.tools.clock.SetTimer
import dev.xenon.tools.device.DeviceState
import dev.xenon.tools.device.DoNotDisturb
import dev.xenon.tools.device.LockScreen
import dev.xenon.tools.device.Vibrate
import dev.xenon.tools.files.filesAccess
import dev.xenon.tools.location.WhereAmI
import dev.xenon.tools.media.Media
import dev.xenon.tools.notices.ActOnNotice
import dev.xenon.tools.notices.ReadNotices
import dev.xenon.tools.ring.Ring
import dev.xenon.tools.ring.RingStop
import dev.xenon.tools.screen.ScreenAccess
import dev.xenon.tools.screen.keys.PressKey
import dev.xenon.tools.screen.keys.Type
import dev.xenon.tools.screen.read.Screen
import dev.xenon.tools.screen.touch.Drag
import dev.xenon.tools.screen.touch.Pinch
import dev.xenon.tools.screen.touch.Swipe
import dev.xenon.tools.screen.touch.Tap
import dev.xenon.tools.screen.touch.TapAt
import org.json.JSONObject

// Tools are the tools this app offers, one per line in alphabetical order.
// asks shows Go's yes or no question to the person and waits for the answer.
class Tools(
    private val context: Context,
    gate: Gate,
    private val asks: (question: String, yes: String) -> Boolean
) : AppTools(gate) {
    // A running accessibility service lets the app start other apps' screens
    // from the background.
    private val startsScreens = ScreenAccess

    override val all = listOf(
        ActOnNotice(context),
        AddEvent(context),
        AddReminder(context),
        DeviceState(context),
        Do(this),
        DoNotDisturb(context),
        Drag(),
        ListApps(context),
        ListEvents(context),
        ListReminders(context),
        LockScreen(),
        Media(context),
        OpenApp(context),
        Pinch(),
        PressKey(),
        ReadNotices(context),
        Ring(context),
        RingStop(context),
        Screen(),
        SetAlarm(context, startsScreens),
        SetTimer(context, startsScreens),
        Swipe(),
        Tap(),
        TapAt(),
        Type(),
        Vibrate(context),
        WhereAmI(context)
    )

    override val accesses = mapOf(
        "files" to filesAccess(context)
    )

    override fun ask(question: String, yes: String) = asks(question, yes)

    override fun notify(notice: JSONObject) = PluginNotice.show(context, notice)
}
