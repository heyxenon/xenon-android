package dev.xenon.voice

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

/** rememberMic turns something that listens off, or on once the person allows the mic, asking them first if need be. */
@Composable
fun rememberMic(voice: Voice): (Boolean, (Boolean) -> Unit) -> Unit {
    val context = LocalContext.current
    var then by remember { mutableStateOf<((Boolean) -> Unit)?>(null) }
    val asking =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) then?.invoke(true) else voice.refused()
            then = null
        }
    return { on, turn ->
        if (!on || allowed(context)) {
            turn(on)
        } else {
            then = turn
            asking.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
}
