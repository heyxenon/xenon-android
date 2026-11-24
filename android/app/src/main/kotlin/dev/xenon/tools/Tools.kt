package dev.xenon.tools

import android.content.Context
import dev.xenon.access.Access
import dev.xenon.access.Gate
import org.json.JSONObject

// Tool is one tool this app runs. Go describes it to the model, in
// shared/libxenon/tools/<name>.jsonc.
interface Tool {
    val name: String

    // needs is what the tool can't run without; Tools checks it first.
    val needs: List<Access> get() = emptyList()

    // run returns the tool's result, or throws if it can't run.
    fun run(args: JSONObject): JSONObject
}

// Tools are the tools this app offers, one per line in alphabetical order.
class Tools(context: Context, private val gate: Gate) {
    private val all = listOf(
        ActOnNotice(context),
        AddEvent(context),
        AddReminder(context),
        DeviceState(context),
        Do(this),
        Drag(),
        ListApps(context),
        ListEvents(context),
        ListReminders(context),
        OpenApp(context),
        Pinch(),
        PressKey(),
        ReadNotices(context),
        Ring(context),
        RingStop(context),
        Screen(),
        SetTimer(context),
        Swipe(),
        Tap(),
        TapAt(),
        Type(),
    ).associateBy { it.name }
    val names = all.keys.toList()

    fun run(name: String, args: JSONObject): JSONObject {
        val tool = all[name] ?: error("There is no tool named $name.")
        gate.require(tool.needs)
        return tool.run(args)
    }
}
