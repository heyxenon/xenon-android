package dev.xenon

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationManagerCompat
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
        foreground(0, true)
        return START_STICKY
    }

    override fun onDestroy() {
        current = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent): IBinder? = null

    // staying is the types the build declares for keeping xenon on: specialUse
    // in the side build, connectedDevice and remoteMessaging in the play one.
    // Types are from Android 10.
    private val staying by lazy {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return@lazy 0
        val declared =
            packageManager.getServiceInfo(ComponentName(this, Running::class.java), 0)
                .foregroundServiceType
        declared and (
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION or
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            ).inv()
    }

    // foreground keeps the service in the foreground for type too, or no
    // longer for it: a type the app declares for it as well, such as the
    // phone's screen capture or its microphone. A start keeps the types. It
    // throws when Android doesn't allow the type now.
    fun foreground(type: Int, on: Boolean) {
        val types = if (on) extra or type else extra and type.inv()
        ServiceCompat.startForeground(
            this,
            Notices.RUNNING,
            notice ?: notification(),
            staying or types
        )
        extra = types
    }

    // notice is what the ongoing notice says instead of that xenon is on, such
    // as how xenon listens, until it is null again.
    var notice: Notification? = null
        set(shown) {
            field = shown
            getSystemService(NotificationManager::class.java).notify(
                Notices.RUNNING,
                shown ?: notification()
            )
        }

    // notification is the ongoing notice Android requires while the service runs.
    private fun notification(): Notification {
        val app =
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(packageName)
        val open = PendingIntent.getActivity(this, 0, app, PendingIntent.FLAG_IMMUTABLE)
        return noticeIn(
            CHANNEL,
            getString(R.string.running_channel),
            NotificationManagerCompat.IMPORTANCE_LOW
        )
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.running_title))
            .setContentText(getString(R.string.running_why))
            .setContentIntent(open)
            .build()
    }

    companion object {
        const val CHANNEL = "running"

        // current is the service while it runs, set on the main thread.
        var current: Running? = null
            private set
    }
}
