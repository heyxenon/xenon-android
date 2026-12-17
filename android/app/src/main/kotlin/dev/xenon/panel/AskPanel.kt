package dev.xenon.panel

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.xenon.XenonApp
import dev.xenon.chat.Answer
import dev.xenon.chat.ChatInput
import dev.xenon.chat.Entry
import dev.xenon.chat.Part
import dev.xenon.chat.Turn
import dev.xenon.chat.Working
import dev.xenon.chat.toolInUse
import dev.xenon.design.Look
import dev.xenon.design.Look.Space
import dev.xenon.design.XenonTheme
import dev.xenon.design.said
import dev.xenon.design.tryTo
import dev.xenon.shared.R

// A sheet at the bottom that types into the chat open last; tapping outside it closes it.
@Composable
fun AskPanel(app: XenonApp, close: () -> Unit, openInChat: () -> Unit) {
    val chats = app.chats
    val running = chats.turn?.state == Turn.RUNNING
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    var failed by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val resources = LocalResources.current

    fun tryTo(@StringRes words: Int, call: suspend () -> Unit) {
        failed = null
        scope.tryTo(context, { failed = resources.getString(words, it) }, call)
    }
    // The answer shows only for a turn that ended while the panel was open.
    var answered by remember { mutableStateOf<String?>(null) }
    var wasRunning by remember { mutableStateOf(running) }
    LaunchedEffect(running) {
        if (wasRunning && !running) answered = reply(chats.history)
        wasRunning = running
    }
    Box(
        Modifier.fillMaxSize().clickable(
            remember { MutableInteractionSource() },
            indication = null,
            onClick = close
        ).navigationBarsPadding().imePadding(),
        contentAlignment = Alignment.BottomCenter
    ) {
        val moving = tween<Float>(Look.Motion.move, easing = Look.Curve.ease)
        AnimatedVisibility(
            shown,
            enter =
                slideInVertically(tween(Look.Motion.move, easing = Look.Curve.ease)) { it / 2 } +
                    fadeIn(moving)
        ) {
            Surface(
                // Taps on the sheet itself stay on it.
                Modifier.padding(Space.m).fillMaxWidth().clickable(
                    remember { MutableInteractionSource() },
                    indication = null
                ) {},
                shape = MaterialTheme.shapes.extraLarge,
                color = XenonTheme.colors.container,
                shadowElevation = 6.dp
            ) {
                Column(
                    Modifier.padding(vertical = Space.s),
                    verticalArrangement = Arrangement.spacedBy(Space.s)
                ) {
                    answered?.let { Answered(it, steps(chats.history), openInChat) }
                    if (running) {
                        Box(Modifier.padding(horizontal = Space.l)) {
                            Working(toolInUse(chats.history), chats.runningSince)
                        }
                    }
                    failed?.let {
                        Text(
                            it,
                            Modifier.padding(horizontal = Space.l),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    ChatInput(
                        chats,
                        app.gate,
                        app.answers,
                        focusInput = true,
                        status = app.status?.let { said(it) },
                        voice = app.voice,
                        tryTo = ::tryTo
                    )
                }
            }
        }
    }
}

// Long answers scroll inside the sheet, which keeps to a few lines.
@Composable
private fun Answered(text: String, steps: Int, openInChat: () -> Unit) {
    Column(Modifier.padding(horizontal = Space.l)) {
        Box(Modifier.heightIn(max = 156.dp).verticalScroll(rememberScrollState())) {
            SelectionContainer { Answer(text) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (steps > 0) {
                TextButton(onClick = openInChat) {
                    Text(pluralStringResource(R.plurals.panel_steps, steps, steps))
                }
            }
            Box(Modifier.weight(1f))
            TextButton(onClick = openInChat) { Text(stringResource(R.string.panel_open_in_chat)) }
        }
    }
}

// The reply xenon's entries after the person's last message hold.
private fun reply(history: List<Entry>) = history.takeLastWhile { it.author == Entry.XENON }
    .flatMap { it.parts }.filterIsInstance<Part.Text>().joinToString("") { it.text }.ifBlank {
        null
    }

private fun steps(history: List<Entry>) = history.takeLastWhile { it.author == Entry.XENON }
    .sumOf { entry -> entry.parts.count { it is Part.Call } }
