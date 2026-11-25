package dev.xenon.watch

import dev.xenon.DeviceApp
import dev.xenon.access.Gate
import dev.xenon.joinSettings
import dev.xenon.tools.Tools
import org.json.JSONArray

// WatchApp is the watch's DeviceApp.
class WatchApp : DeviceApp() {
    override val gate = Gate(this, MainActivity::class.java)

    // Some tools read the app's context as they're made, which it has only
    // once the app starts.
    override val tools by lazy { Tools(this, gate) }

    override fun deviceSettings() = joinSettings("watch", "wearos").put("tools", JSONArray(tools.names))
}
