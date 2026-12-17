package dev.xenon.plugins

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import dev.xenon.XenonApp
import java.time.OffsetDateTime
import org.json.JSONObject

// Due wakes Go for the next schedule of a plugin, as Go's own look each minute stops while Android dozes.
// A restart clears the alarm; xenon starts at boot, and Go's first look for schedules sets it again.
object Due {
    private const val AWAKE_MS = 2 * 60 * 1000L // as long as Go lets a run go on

    // set rings one alarm at the time Go's event plugins.next says, or none when it says null.
    fun set(context: Context, body: String) {
        val next = JSONObject(body)
        val alarms = context.getSystemService(AlarmManager::class.java)
        val ring =
            PendingIntent.getBroadcast(
                context,
                0,
                Intent(context, Rang::class.java),
                PendingIntent.FLAG_IMMUTABLE
            )
        if (next.isNull("at")) return alarms.cancel(ring)
        val millis = OffsetDateTime.parse(next.getString("at")).toInstant().toEpochMilli()
        // Without the person's leave for exact alarms, Android rings within some minutes, and Go keeps the run as late.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, ring)
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, ring)
        }
    }

    // Rang tells Go a schedule came due. Go answers once the runs it started end, longer than a
    // receiver may wait, so the receiver returns at once and a wake lock keeps the phone awake
    // until Go answers, for 2 minutes at most.
    class Rang : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val awake =
                context.getSystemService(PowerManager::class.java).newWakeLock(
                    PowerManager.PARTIAL_WAKE_LOCK,
                    "xenon:plugins-due"
                )
            awake.acquire(AWAKE_MS)
            XenonApp.app.plugins.due {
                if (awake.isHeld) awake.release()
            }
        }
    }
}
