package dev.xenon.accessibility

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.Intent
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import dev.xenon.access.Setting

// ScreenAccess is what every screen tool needs: this service switched on.
val ScreenAccess = Setting(
    Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
    "screen control. On a sideloaded build, Settings may block it until the person taps " +
        "Allow restricted settings in Xenon's App info",
) { ScreenService.running }

// ScreenService reads the screen and touches it for the screen tools.
class ScreenService : AccessibilityService() {
    override fun onServiceConnected() {
        service = this
    }

    override fun onUnbind(intent: Intent?): Boolean {
        service = null
        return super.onUnbind(intent)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) = Unit

    override fun onInterrupt() = Unit

    // read reads the app in front.
    fun read(): ScreenContent {
        val root = rootInActiveWindow ?: error("The screen can't be read right now. Try again.")
        return ScreenContent.read(root)
    }

    companion object {
        @Volatile private var service: ScreenService? = null

        val running get() = service != null

        // ready returns the service once the screen is unlocked. The gate has
        // already checked that it's running.
        fun ready(): ScreenService {
            val service = checkNotNull(service)
            if (service.getSystemService(KeyguardManager::class.java).isKeyguardLocked) error("The screen is locked. Ask the person to unlock it.")
            return service
        }
    }
}
