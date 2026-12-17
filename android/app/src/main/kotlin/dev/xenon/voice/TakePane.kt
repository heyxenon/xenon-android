package dev.xenon.voice

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import dev.xenon.design.Look
import dev.xenon.design.Look.Space
import dev.xenon.shared.R
import kotlinx.coroutines.delay

// Take is the take a pane shows: which, and the sentence to read out, or null for "Hey xenon".
private data class Take(val at: Int, val read: String?)

/**
 * TakePane is one take: "Hey xenon" or a sentence to read out, the orb
 * following the mic, and how the take goes. Once a take is kept it shows a
 * tick for a moment, then the next slides in.
 */
@Composable
fun TakePane(voice: Voice, lesson: Lesson, modifier: Modifier) {
    val haptic = LocalHapticFeedback.current
    var take by remember { mutableStateOf(Take(lesson.takes, lesson.read)) }
    var kept by remember { mutableStateOf(false) }
    LaunchedEffect(lesson.takes) {
        if (lesson.takes == take.at) return@LaunchedEffect
        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
        kept = true
        delay(KEPT_MS)
        kept = false
        take = Take(lesson.takes, lesson.read)
    }
    AnimatedContent(take, modifier, { slide() }, label = "take") { shown ->
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(Space.m, Alignment.CenterVertically),
            horizontalAlignment = if (shown.read ==
                null
            ) {
                Alignment.CenterHorizontally
            } else {
                Alignment.Start
            }
        ) {
            Words(shown.read)
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(DISC_SIZE), contentAlignment = Alignment.Center) {
                    if (kept) {
                        Tick()
                    } else {
                        Orb(
                            glowOf(voice, working = false),
                            voice.level,
                            DISC_SIZE,
                            MARK_SIZE
                        )
                    }
                }
                Text(
                    status(voice, lesson, kept),
                    Modifier.widthIn(max = LINE_WIDTH).semantics {
                        liveRegion = LiveRegionMode.Polite
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

// Words is what to say: "Hey xenon" large, or the sentence to read out.
@Composable
private fun Words(read: String?) {
    Text(
        stringResource(
            if (read == null) R.string.voice_teach_say_this else R.string.voice_teach_read
        ),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    if (read == null) {
        Text(
            stringResource(R.string.voice_phrase),
            Modifier.semantics { heading() },
            style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.SemiBold),
            textAlign = TextAlign.Center
        )
    } else {
        Text(
            read,
            Modifier.fillMaxWidth().semantics { heading() },
            fontSize = Look.TextSize.display,
            lineHeight = Look.TextSize.display * LINE_HEIGHT
        )
    }
}

// status is why xenon can't hear, why the take wasn't kept, that it was,
// how hearing gets ready, or that it listens.
@Composable
private fun status(voice: Voice, lesson: Lesson, kept: Boolean): String {
    val percent = voice.percent
    return voice.line ?: lesson.missed ?: when {
        kept -> stringResource(R.string.voice_teach_good)
        percent != null -> stringResource(R.string.voice_getting_ready, percent)
        else -> stringResource(R.string.voice_listening)
    }
}

private fun slide() =
    (slideInHorizontally { it } + fadeIn()) togetherWith (slideOutHorizontally { -it } + fadeOut())

private const val KEPT_MS = 1_200L
private const val LINE_HEIGHT = 1.3f
