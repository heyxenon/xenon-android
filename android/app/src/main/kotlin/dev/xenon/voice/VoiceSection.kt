package dev.xenon.voice

import androidx.compose.foundation.clickable
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import dev.xenon.design.Heading
import dev.xenon.shared.R

/** VoiceSection is the Model page's Voice: the wake word, answering only the person's voice and teaching it (shown while that is on), and the natural voice. */
@Composable
fun VoiceSection(voice: Voice) {
    val withMic = rememberMic(voice)
    Heading(stringResource(R.string.voice_title))
    ListItem(
        headlineContent = { Text(stringResource(R.string.voice_wake)) },
        supportingContent = { Text(wakeLine(voice)) },
        trailingContent = { Switch(voice.wake, { withMic(it, voice::wake) }) }
    )
    ListItem(
        headlineContent = { Text(stringResource(R.string.voice_only_mine)) },
        trailingContent = { Switch(voice.onlyMine, voice::onlyMine) }
    )
    if (voice.onlyMine) {
        ListItem(
            headlineContent = { Text(stringResource(R.string.voice_teach)) },
            supportingContent = {
                Text(
                    stringResource(
                        if (voice.knowsYou) R.string.voice_knows_you else R.string.voice_not_taught
                    )
                )
            },
            trailingContent = { Icon(painterResource(R.drawable.icon_chevron_right), null) },
            modifier = Modifier.clickable { voice.learn() }
        )
    }
    ListItem(
        headlineContent = { Text(stringResource(R.string.voice_natural)) },
        supportingContent = {
            Text(voice.noNatural ?: stringResource(R.string.voice_natural_about))
        },
        trailingContent = { Switch(voice.natural, voice::natural) }
    )
}

// wakeLine is why xenon can't hear, how hearing gets ready, or whether it listens for "Hey xenon".
@Composable
private fun wakeLine(voice: Voice): String {
    val percent = voice.percent
    return voice.line ?: when {
        percent != null -> stringResource(R.string.voice_getting_ready, percent)
        voice.wake -> stringResource(R.string.voice_listening_for_wake)
        else -> stringResource(R.string.voice_wake_off)
    }
}
