package dev.xenon.voice

import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.xenon.shared.R

/** MicButton is the composer's mic: it talks with xenon in the chat, and stops. */
@Composable
fun MicButton(voice: Voice) {
    val withMic = rememberMic(voice)
    val label =
        stringResource(if (voice.talking) R.string.voice_stop_talking else R.string.voice_talk)
    FilledIconToggleButton(voice.talking, { withMic(it, voice::talk) }) {
        Icon(painterResource(R.drawable.icon_mic), label, Modifier.size(20.dp))
    }
}
