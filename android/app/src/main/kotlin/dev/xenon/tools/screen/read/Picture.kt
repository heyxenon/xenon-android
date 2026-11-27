package dev.xenon.tools.screen.read

import android.accessibilityservice.AccessibilityService.ScreenshotResult
import android.accessibilityservice.AccessibilityService.TakeScreenshotCallback
import android.graphics.Bitmap
import android.os.Build
import android.util.Base64
import android.view.Display
import androidx.annotation.RequiresApi
import dev.xenon.tools.screen.ScreenService
import java.io.ByteArrayOutputStream
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlin.math.roundToInt
import org.json.JSONObject

private const val LONGEST_SIDE = 1024
private const val QUALITY = 70
private const val SCREENSHOT_WAIT_S = 5L

// picture is a JPEG of the whole display, the area that tap_at and the other
// gestures measure their places in, as {"type", "data"}. Android takes
// screenshots from version 11 on, and refuses one taken too soon after the
// last, so there may be none.
fun ScreenService.picture(): JSONObject? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
    val shot = cursor.outOfSight { screenshot() } ?: return null
    val scale = minOf(1f, LONGEST_SIDE.toFloat() / maxOf(shot.width, shot.height))
    val small = Bitmap.createScaledBitmap(shot, (shot.width * scale).roundToInt(), (shot.height * scale).roundToInt(), true)
    val jpeg = ByteArrayOutputStream()
    small.compress(Bitmap.CompressFormat.JPEG, QUALITY, jpeg)
    return JSONObject().put("type", "image/jpeg").put("data", Base64.encodeToString(jpeg.toByteArray(), Base64.NO_WRAP))
}

// screenshot is the display as a bitmap, or null when Android gives none.
@RequiresApi(Build.VERSION_CODES.R)
private fun ScreenService.screenshot(): Bitmap? {
    val shot = CompletableFuture<Bitmap?>()
    takeScreenshot(Display.DEFAULT_DISPLAY, mainExecutor, object : TakeScreenshotCallback {
        override fun onSuccess(result: ScreenshotResult) {
            // The screenshot is a hardware bitmap, which can't be scaled, so
            // it's copied into memory first.
            val hardware = Bitmap.wrapHardwareBuffer(result.hardwareBuffer, result.colorSpace)
            shot.complete(hardware?.copy(Bitmap.Config.ARGB_8888, false))
            result.hardwareBuffer.close()
        }

        override fun onFailure(errorCode: Int) {
            shot.complete(null)
        }
    })
    return try {
        shot.get(SCREENSHOT_WAIT_S, TimeUnit.SECONDS)
    } catch (_: TimeoutException) {
        null
    }
}
