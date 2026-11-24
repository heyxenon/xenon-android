package dev.xenon.tools.device

import android.content.Context
import android.os.VibrationEffect
import android.os.Vibrator
import dev.xenon.tools.Tool
import org.json.JSONObject

private const val MAX_MS = 5000L

class Vibrate(private val context: Context) : Tool {
    override val name = "vibrate"

    override fun run(args: JSONObject): JSONObject {
        val given = args.optJSONArray("pattern")
        val pattern = if (given == null) listOf(500L) else List(given.length()) { given.getLong(it) }
        require(pattern.isNotEmpty() && pattern.sum() <= MAX_MS) { "A pattern is up to $MAX_MS ms in all." }
        // A waveform starts off; the pattern starts on.
        val waveform = VibrationEffect.createWaveform((listOf(0L) + pattern).toLongArray(), -1)
        context.getSystemService(Vibrator::class.java).vibrate(waveform)
        return JSONObject().put("ms", pattern.sum())
    }
}
