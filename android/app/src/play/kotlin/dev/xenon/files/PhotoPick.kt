package dev.xenon.files

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.core.app.NotificationManagerCompat
import dev.xenon.Notices
import dev.xenon.noticeIn
import dev.xenon.shared.R
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

// PICK_MINUTES is how long a photo request waits for the person.
private const val PICK_MINUTES = 5L

// PhotoPick is Android's photo picker, opened from the notice "Choose the
// photo to send": the play build reads no photos by itself, so the person
// picks each one, and it goes as soon as they do.
class PhotoPick : ComponentActivity() {
    private val pick = registerForActivityResult(PickVisualMedia()) { photo ->
        chosen?.complete(photo)
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            pick.launch(PickVisualMediaRequest(PickVisualMedia.ImageAndVideo))
        }
    }

    companion object {
        @Volatile private var chosen: CompletableFuture<Uri?>? = null

        // pick posts the notice and waits on a tool's thread for the photo.
        fun pick(context: Context): Uri {
            val waiting = CompletableFuture<Uri?>()
            chosen?.complete(null)
            chosen = waiting
            notice(context)
            try {
                return waiting.get(PICK_MINUTES, TimeUnit.MINUTES)
                    ?: error("The person didn't choose a photo.")
            } catch (_: TimeoutException) {
                error("The person didn't choose a photo in $PICK_MINUTES minutes.")
            } finally {
                context.getSystemService(NotificationManager::class.java).cancel(Notices.PICK)
            }
        }

        private fun notice(context: Context) {
            val open = PendingIntent.getActivity(
                context,
                0,
                Intent(context, PhotoPick::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE
            )
            val notice = context.noticeIn(
                "asks",
                context.getString(R.string.asks_channel),
                NotificationManagerCompat.IMPORTANCE_HIGH
            )
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(context.getString(R.string.files_choose_photo))
                .setContentText(context.getString(R.string.files_choose_photo_text))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
            context.getSystemService(NotificationManager::class.java).notify(Notices.PICK, notice)
        }
    }
}
