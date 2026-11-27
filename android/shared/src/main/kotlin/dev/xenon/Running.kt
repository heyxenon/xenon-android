package dev.xenon

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.ServiceCompat
import dev.xenon.shared.R

// Running keeps the app's process, and with it the app's Xenon, alive while no
// screen is open.
class Running : Service() {
    private var extra = 0

    override fun onCreate() {
        super.onCreate()
        current = this
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        foreground(extra)
        return START_STICKY
    }

    override fun onDestroy() {
        current = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent): IBinder? = null

    // foreground keeps the service in the foreground for extra too, a type the
    // app declares for it as well, such as the phone's screen capture. A start
    // keeps the extra, until the next call.
    fun foreground(extra: Int) {
        this.extra = extra
        ServiceCompat.startForeground(this, Notices.RUNNING, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE or extra)
    }

    // notification is the ongoing notice Android requires while the service runs.
    private fun notification(): Notification {
        val channel = NotificationChannel(CHANNEL, getString(R.string.running_channel), NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        val app = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(packageName)
        val open = PendingIntent.getActivity(this, 0, app, PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.running_title))
            .setContentText(getString(R.string.running_why))
            .setContentIntent(open)
            .build()
    }

    companion object {
        private const val CHANNEL = "running"

        // current is the service while it runs, set on the main thread.
        var current: Running? = null
            private set
    }
}
