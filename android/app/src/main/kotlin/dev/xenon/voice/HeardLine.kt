package dev.xenon.voice

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import dev.xenon.design.Look.Space
import dev.xenon.shared.R

/** HeardLine, above the composer while the talk bar doesn't show, is why xenon can't hear, how hearing gets ready, or the words heard. */
@Composable
fun HeardLine(voice: Voice) {
    val percent = voice.percent
    val said =
        voice.line ?: percent?.let { stringResource(R.string.voice_getting_ready, it) }
            ?: voice.words.ifEmpty { return }
    Text(
        said,
        Modifier.padding(horizontal = Space.l, vertical = Space.xs).semantics {
            liveRegion = LiveRegionMode.Polite
        },
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}
