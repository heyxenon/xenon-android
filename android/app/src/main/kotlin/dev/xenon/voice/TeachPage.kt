package dev.xenon.voice

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.xenon.design.Look.Space
import dev.xenon.design.Mark
import dev.xenon.design.XenonTheme
import dev.xenon.shared.R

/**
 * TeachPage teaches xenon the person's voice, over the whole screen: what it
 * takes and Start, then each take, then done. Close or Back stops teaching.
 */
@Composable
fun TeachPage(voice: Voice) {
    val lesson = voice.lesson ?: return
    BackHandler(onBack = voice::closeLesson)
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.safeDrawingPadding().padding(horizontal = Space.xl)) {
            Top(lesson, voice::closeLesson)
            when (lesson.stage) {
                Lesson.Stage.Intro -> Intro(voice)
                Lesson.Stage.Taking -> TakePane(voice, lesson, Modifier.weight(1f))
                Lesson.Stage.Done -> Done(voice)
            }
        }
    }
}

// Top is Close, and while taking, how far teaching is.
@Composable
private fun Top(lesson: Lesson, close: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = TOP_HEIGHT),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(close) {
            Icon(painterResource(R.drawable.icon_close), stringResource(R.string.common_close))
        }
        if (lesson.stage != Lesson.Stage.Taking) return@Row
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Segments(lesson.takes, lesson.of)
        }
        Text(
            stringResource(
                R.string.voice_teach_step,
                minOf(lesson.takes + 1, lesson.of),
                lesson.of
            ),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

// Segments is a bar for each take: kept, being said, or still to come.
@Composable
private fun Segments(takes: Int, of: Int) {
    Row(Modifier.clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
        repeat(of) { k ->
            val colour = when {
                k < takes -> MaterialTheme.colorScheme.onSurface
                k == takes -> XenonTheme.colors.hear
                else -> MaterialTheme.colorScheme.outlineVariant
            }
            Box(
                Modifier.size(SEGMENT_WIDTH, SEGMENT_HEIGHT).background(
                    colour,
                    RoundedCornerShape(2.dp)
                )
            )
        }
    }
}

// Intro says what teaching takes; Start asks for the mic if need be, then teaches.
@Composable
private fun ColumnScope.Intro(voice: Voice) {
    val withMic = rememberMic(voice)
    Column(
        Modifier.weight(1f).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(Space.l),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.size(Space.xl))
        Mark(MARK_SIZE)
        Text(
            stringResource(R.string.voice_teach),
            Modifier.semantics { heading() },
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
            textAlign = TextAlign.Center
        )
        Text(
            stringResource(R.string.voice_teach_say),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center
        )
        Text(
            voice.line ?: stringResource(R.string.voice_teach_quiet),
            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodyMedium,
            color = if (voice.line !=
                null
            ) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            textAlign = TextAlign.Center
        )
    }
    Button(
        { withMic(true) { voice.startLesson() } },
        Modifier.fillMaxWidth().heightIn(min = BUTTON_HEIGHT)
    ) {
        Text(stringResource(R.string.common_start))
    }
    Text(
        stringResource(R.string.voice_teach_private),
        Modifier.padding(vertical = Space.l),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

// Done says xenon knows the person's voice, and how to try it. If a wake
// then wasn't their voice, it offers to teach it again.
@Composable
private fun ColumnScope.Done(voice: Voice) {
    Column(
        Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(Space.l, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Tick()
        Text(
            stringResource(R.string.voice_taught),
            Modifier.semantics { heading() },
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
            textAlign = TextAlign.Center
        )
        if (voice.wake) {
            Text(
                stringResource(R.string.voice_teach_try),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center
            )
        }
        if (voice.notYou) {
            Text(
                stringResource(R.string.voice_teach_not_you),
                Modifier.widthIn(max = LINE_WIDTH).semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center
            )
        }
    }
    val wide = Modifier.fillMaxWidth().heightIn(min = BUTTON_HEIGHT)
    if (voice.notYou) {
        Button({ voice.learn() }, wide) { Text(stringResource(R.string.voice_teach_redo)) }
    } else {
        FilledTonalButton(voice::closeLesson, wide) { Text(stringResource(R.string.common_done)) }
    }
    Spacer(Modifier.size(Space.l))
}

/** Tick is a kept take: a check in a disc that pops in. */
@Composable
internal fun Tick() {
    val pop = remember { Animatable(POP_FROM) }
    LaunchedEffect(Unit) { pop.animateTo(1f) }
    Box(
        Modifier.size(DISC_SIZE).graphicsLayer {
            scaleX = pop.value
            scaleY = pop.value
        }.background(XenonTheme.colors.ok, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painterResource(R.drawable.icon_check),
            null,
            Modifier.size(MARK_SIZE),
            tint = MaterialTheme.colorScheme.onPrimary
        )
    }
}

internal val DISC_SIZE = 128.dp
internal val MARK_SIZE = 56.dp
internal val LINE_WIDTH = 300.dp
private val TOP_HEIGHT = 64.dp
private val BUTTON_HEIGHT = 48.dp
private val SEGMENT_WIDTH = 14.dp
private val SEGMENT_HEIGHT = 4.dp
private const val POP_FROM = 0.6f
