package dev.xenon.voice

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.xenon.design.Look
import dev.xenon.design.Look.Space
import dev.xenon.shared.R

/**
 * TalkBar takes the composer's place while talking: the orb, a line with the
 * words heard or what xenon does, Stop while it answers, and End. A tap on the
 * line types instead.
 */
@Composable
fun TalkBar(voice: Voice, working: Boolean, stop: @Composable () -> Unit, type: () -> Unit) {
    Surface(
        Modifier.fillMaxWidth().padding(horizontal = Space.m, vertical = Space.s),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Row(
            Modifier.heightIn(min = BAR_HEIGHT).padding(horizontal = Space.s),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.s)
        ) {
            Orb(glowOf(voice, working), voice.level, ORB_SIZE)
            val heard = voice.line == null && !voice.notYou && voice.words.isNotBlank()
            Crossfade(
                talkLine(voice, working),
                Modifier.weight(1f),
                tween(Look.Motion.swap),
                label = "line"
            ) { line ->
                Text(
                    line,
                    Modifier.clickable(
                        onClickLabel = stringResource(R.string.voice_type),
                        onClick = type
                    ).semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.bodyLarge,
                    color =
                        if (heard) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    maxLines = 1,
                    // The newest words are at the end.
                    overflow = if (heard) TextOverflow.StartEllipsis else TextOverflow.Ellipsis
                )
            }
            if (working) stop()
            FilledTonalIconButton({ voice.talk(false) }) {
                Icon(
                    painterResource(R.drawable.icon_close),
                    stringResource(R.string.voice_end),
                    Modifier.size(20.dp)
                )
            }
        }
    }
}

// talkLine is why xenon can't hear, that the turn wasn't the person's voice,
// the words heard, getting ready, that they can cut in while it speaks, that
// it works, or that it listens.
@Composable
private fun talkLine(voice: Voice, working: Boolean): String {
    val percent = voice.percent
    return voice.line ?: when {
        voice.notYou -> stringResource(R.string.voice_not_you)
        voice.words.isNotBlank() -> voice.words
        percent != null -> stringResource(R.string.voice_getting_ready, percent)
        voice.speaking -> stringResource(R.string.voice_cut_in)
        working -> stringResource(R.string.chat_working)
        else -> stringResource(R.string.voice_listening)
    }
}

private val BAR_HEIGHT = 56.dp
private val ORB_SIZE = 32.dp
