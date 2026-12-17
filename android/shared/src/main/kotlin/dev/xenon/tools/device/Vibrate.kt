package dev.xenon.tools.device

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import dev.xenon.tools.Tool
import org.json.JSONObject

private const val MAX_MS = 5000L

class Vibrate(private val context: Context) : Tool {
    override val name = "vibrate"

    override fun run(args: JSONObject): JSONObject {
        val given = args.optJSONArray("pattern")
        val pattern = if (given ==
            null
        ) {
            listOf(500L)
        } else {
            List(given.length()) { given.getLong(it) }
        }
        require(pattern.isNotEmpty() && pattern.sum() <= MAX_MS) {
            "A pattern is up to $MAX_MS ms in all."
        }
        // A waveform starts off; the pattern starts on.
        val timings = (listOf(0L) + pattern).toLongArray()
        val vibrator = context.getSystemService(Vibrator::class.java)
        if (Build.VERSION.SDK_INT >=
            Build.VERSION_CODES.O
        ) {
            vibrator.vibrate(VibrationEffect.createWaveform(timings, -1))
        } else {
            vibrator.vibrate(timings, -1)
        }
        return JSONObject().put("ms", pattern.sum())
    }
}
