package dev.xenon.tools.device

import android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN
import android.os.Build
import dev.xenon.devices.failure
import dev.xenon.tools.Tool
import dev.xenon.tools.screen.ScreenAccess
import dev.xenon.tools.screen.ScreenService
import org.json.JSONObject

// LockScreen locks the phone through xenon's accessibility service, as only it may without device admin.
class LockScreen : Tool {
    override val name = "lock_screen"
    override val needs = listOf(ScreenAccess)

    override fun run(args: JSONObject): JSONObject {
        if (Build.VERSION.SDK_INT <
            Build.VERSION_CODES.P
        ) {
            throw failure("tools.lock_needs_android_9")
        }
        val screen = ScreenService.current ?: throw failure("tools.turn_on_accessibility")
        if (!screen.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)) {
            throw failure(
                "tools.lock_refused"
            )
        }
        return JSONObject()
    }
}
