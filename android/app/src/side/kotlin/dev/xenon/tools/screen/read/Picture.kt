package dev.xenon.tools.screen.read

import android.accessibilityservice.AccessibilityService.ERROR_TAKE_SCREENSHOT_SECURE_WINDOW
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
private const val SHOT_GAP_MS = 350L

// picture is a JPEG of the whole display, the area that tap_at and the other
// gestures measure their places in, as {"type", "data"}. Android takes
// screenshots from version 11 on, and refuses one taken too soon after the
// last, so there may be none.
// A black picture may be a dark screen, so it comes with a note; only a
// window Android says is secure is refused.
fun ScreenService.picture(note: (String) -> Unit): JSONObject? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
    val shot = cursor.outOfSight { screenshot() } ?: return null
    val scale = minOf(1f, LONGEST_SIDE.toFloat() / maxOf(shot.width, shot.height))
    val small =
        Bitmap.createScaledBitmap(
            shot,
            (shot.width * scale).roundToInt(),
            (shot.height * scale).roundToInt(),
            true
        )
    if (small.blankInside()) {
        check(!frontIsSecure()) { "the app in front hides its screen from pictures" }
        note(
            "the picture is black where the app is, which may be the app's own colour or a screen it hides"
        )
    }
    val jpeg = ByteArrayOutputStream()
    small.compress(Bitmap.CompressFormat.JPEG, QUALITY, jpeg)
    return JSONObject().put("type", "image/jpeg").put(
        "data",
        Base64.encodeToString(jpeg.toByteArray(), Base64.NO_WRAP)
    )
}

// screenshot is the display as a bitmap, or null when Android gives none.
@RequiresApi(Build.VERSION_CODES.R)
private fun ScreenService.screenshot(): Bitmap? {
    val shot = CompletableFuture<Bitmap?>()
    takeScreenshot(
        Display.DEFAULT_DISPLAY,
        mainExecutor,
        object : TakeScreenshotCallback {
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
        }
    )
    return try {
        shot.get(SCREENSHOT_WAIT_S, TimeUnit.SECONDS)
    } catch (_: TimeoutException) {
        null
    }
}

// frontIsSecure asks Android, from version 14 on, whether the app's window refuses pictures.
private fun ScreenService.frontIsSecure(): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return false
    val window = frontRoot()?.windowId ?: return false
    // Android refuses a picture within a third of a second of the last.
    Thread.sleep(SHOT_GAP_MS)
    val secure = CompletableFuture<Boolean>()
    takeScreenshotOfWindow(
        window,
        mainExecutor,
        object : TakeScreenshotCallback {
            override fun onSuccess(result: ScreenshotResult) {
                result.hardwareBuffer.close()
                secure.complete(false)
            }

            override fun onFailure(errorCode: Int) {
                secure.complete(errorCode == ERROR_TAKE_SCREENSHOT_SECURE_WINDOW)
            }
        }
    )
    return try {
        secure.get(SCREENSHOT_WAIT_S, TimeUnit.SECONDS)
    } catch (_: TimeoutException) {
        false
    }
}

// blankInside says whether nearly all between the status and navigation bars
// is pure black, which is how Android shows a window that refuses pictures.
// A tap's mark can still show on it.
private fun Bitmap.blankInside(): Boolean {
    val top = height / 10
    val pixels = IntArray(width * (height - 2 * top))
    getPixels(pixels, 0, width, 0, top, width, height - 2 * top)
    return pixels.count { it and 0xFFFFFF != 0 } < pixels.size / 100
}
