package dev.xenon

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

// StartReceiver starts Running after a reboot or an update.
class StartReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        context.startForegroundService(Intent(context, Running::class.java))
    }
}
