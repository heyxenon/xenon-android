package dev.xenon.panel

import android.app.KeyguardManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import dev.xenon.DeviceActivity
import dev.xenon.MainActivity
import dev.xenon.XenonApp
import dev.xenon.design.XenonTheme

// The phone's assistant opens this panel over the app in front, so asking
// xenon never brings up its own screen.
class AskActivity : DeviceActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) setShowWhenLocked(true)
        val app = application as XenonApp
        setContent {
            XenonTheme { AskPanel(app, close = ::finish, openInChat = ::openInChat) }
        }
    }

    // On the lock screen the person unlocks first.
    private fun openInChat() {
        val open = {
            startActivity(
                Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            finish()
        }
        val keyguard = getSystemService(KeyguardManager::class.java)
        if (!keyguard.isKeyguardLocked ||
            Build.VERSION.SDK_INT < Build.VERSION_CODES.O
        ) {
            return open()
        }
        keyguard.requestDismissKeyguard(
            this,
            object : KeyguardManager.KeyguardDismissCallback() {
                override fun onDismissSucceeded() = open()
            }
        )
    }
}
