package dev.xenon.chat

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.xenon.Page
import dev.xenon.access.Gate
import dev.xenon.access.NeedCard
import dev.xenon.access.needs
import dev.xenon.design.Look.Space
import dev.xenon.design.tryTo
import dev.xenon.model.Source
import dev.xenon.model.StartStop
import dev.xenon.shared.R
import dev.xenon.voice.HeardLine
import dev.xenon.voice.MicButton
import dev.xenon.voice.TalkBar
import dev.xenon.voice.Voice
import java.util.UUID
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    chats: Chats,
    gate: Gate,
    version: String,
    answers: Boolean,
    status: String?,
    open: (Page) -> Unit,
    local: Source? = null,
    runModel: suspend (start: Boolean) -> Unit = {},
    useHere: (suspend () -> Unit)? = null,
    voice: Voice? = null
) {
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    val resources = LocalResources.current

    fun tryTo(@StringRes failed: Int, call: suspend () -> Unit) =
        scope.tryTo(context, { snackbar.showSnackbar(resources.getString(failed, it)) }, call)
    LifecycleResumeEffect(Unit) {
        tryTo(R.string.chat_list_failed) { chats.catchUp() }
        onPauseOrDispose {}
    }
    // Talking and a wake start in the chat on screen, and a chat Go opened talking in opens here.
    LaunchedEffect(chats.open) { voice?.inChat(chats.open) }
    LaunchedEffect(voice?.talkingIn) {
        val chat = voice?.talkingIn ?: return@LaunchedEffect
        voice.shown()
        chats.show(chat)
    }

    val openChat: (String?) -> Unit = { chat ->
        scope.launch { drawer.close() }
        scope.launch { chats.show(chat) }
    }
    var renaming by remember { mutableStateOf<Chat?>(null) }
    var deleting by remember { mutableStateOf<Chat?>(null) }
    renaming?.let { chat ->
        RenameDialog(chat.title, {
            renaming = null
        }) { title -> tryTo(R.string.chat_rename_failed) { chats.rename(chat.id, title) } }
    }
    deleting?.let { chat ->
        DeleteDialog({ deleting = null }) {
            tryTo(R.string.chat_delete_failed) { chats.delete(chat.id) }
        }
    }
    ModalNavigationDrawer(
        drawerState = drawer,
        drawerContent = {
            ChatDrawer(chats, openChat, version, open, { renaming = it }, { deleting = it })
        }
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(title(chats), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawer.open() } }) {
                            Icon(
                                painterResource(R.drawable.icon_menu),
                                stringResource(R.string.chat_list)
                            )
                        }
                    },
                    actions = {
                        if (chats.open != null) {
                            IconButton(onClick = { openChat(null) }) {
                                Icon(
                                    painterResource(R.drawable.icon_add),
                                    stringResource(R.string.chat_new)
                                )
                            }
                        }
                        // A chat just started has nothing to rename until it's listed.
                        chats.list.find { it.id == chats.open }?.let { chat ->
                            var menu by remember { mutableStateOf(false) }
                            Box {
                                IconButton(onClick = { menu = true }) {
                                    Icon(
                                        painterResource(R.drawable.icon_more),
                                        stringResource(R.string.chat_actions)
                                    )
                                }
                                ChatMenu(
                                    menu,
                                    { menu = false },
                                    { renaming = chat },
                                    { deleting = chat }
                                )
                            }
                        }
                    }
                )
            },
            bottomBar = {
                ChatInput(
                    chats,
                    gate,
                    answers,
                    Modifier.navigationBarsPadding().imePadding(),
                    status = status,
                    voice = voice,
                    tryTo = ::tryTo
                )
            },
            snackbarHost = { SnackbarHost(snackbar) }
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding)) {
                if (chats.opening) LinearProgressIndicator(Modifier.fillMaxWidth())
                val content = Modifier.fillMaxWidth().weight(1f)
                // Start or Stop for the model on this phone, while it isn't running, or
                // a switch to it while the borrowed model's device is offline.
                val startStop: @Composable () -> Unit = {
                    if (useHere != null) {
                        FilledTonalButton({ scope.launch { runCatching { useHere() } } }) {
                            Text(stringResource(R.string.model_use_here))
                        }
                    } else if (local !=
                        null
                    ) {
                        StartStop(local, whileRunning = false) { start ->
                            scope.launch { runCatching { runModel(start) } }
                        }
                    }
                }
                when {
                    chats.open == null -> EmptyChat(
                        content,
                        chooseModel = { open(Page.Model) }.takeUnless { answers },
                        status,
                        startStop
                    )

                    chats.failed != null -> OpenFailed(
                        chats.failed.orEmpty(),
                        { scope.launch { chats.reload() } },
                        content
                    )

                    holdsNothing(chats) -> NothingYet(content)

                    else -> Feed(
                        chats,
                        { tryTo(R.string.chat_unqueue_failed) { chats.unqueue(it) } },
                        content
                    )
                }
                if (chats.open != null) {
                    Box(Modifier.align(Alignment.End).padding(horizontal = Space.m)) { startStop() }
                }
            }
        }
    }
}

// A chat just started isn't listed until its first message is stored.
@Composable
private fun title(chats: Chats): String {
    val title = chats.list.find { it.id == chats.open }?.title.orEmpty()
    return title.ifEmpty { stringResource(R.string.chat_new) }
}

// Such as a chat this phone doesn't hold a copy of yet.
private fun holdsNothing(chats: Chats) =
    !chats.opening && chats.history.isEmpty() && chats.queue.isEmpty() && chats.steps.isEmpty() &&
        chats.turn == null

@Composable
fun ChatInput(
    chats: Chats,
    gate: Gate,
    answers: Boolean,
    modifier: Modifier = Modifier,
    focusInput: Boolean = false,
    status: String? = null,
    voice: Voice? = null,
    tryTo: (Int, suspend () -> Unit) -> Unit
) {
    var text by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(chats.draft) { chats.takeDraft().takeIf { it.isNotEmpty() }?.let { text = it } }
    // A failed send keeps the message's ID, so sending again doesn't get it answered twice.
    var message by rememberSaveable(chats.open) { mutableStateOf(newMessageId()) }
    // Not keyed to the open chat: a new chat's first send opens it, which would enable Send again mid-send.
    var sending by remember { mutableStateOf(false) }
    // While talking, the talk bar shows instead of the composer, until a tap on it types.
    var typing by remember(voice?.talking) { mutableStateOf(false) }
    val running = chats.turn?.state == Turn.RUNNING
    val stop = { tryTo(R.string.chat_stop_failed) { chats.stop() } }

    fun send(words: String, id: String, sent: () -> Unit) {
        sending = true
        tryTo(R.string.chat_send_failed) {
            try {
                chats.send(words, id)
                sent()
            } finally {
                sending = false
            }
        }
    }
    Column(modifier) {
        gate.card?.let { NeedsOkCard(it, gate::answer) }
        if (voice != null && voice.talking && !typing) {
            TalkBar(voice, running, { StopButton(stop) }) { typing = true }
        } else {
            voice?.let { HeardLine(it) }
            Composer(
                text = text,
                onText = {
                    text = it
                    message = newMessageId()
                },
                running = running,
                sending = sending,
                send = {
                    val words = text.trim()
                    // Clear only what was sent, keeping anything typed meanwhile.
                    send(words, message) {
                        if (text.trim() == words) text = ""
                        message = newMessageId()
                        typing = false
                    }
                },
                stop = stop,
                focusInput = focusInput || typing,
                answers = answers,
                status = status,
                talk = voice?.let { { MicButton(it) } }
            )
        }
        Text(
            stringResource(R.string.chat_from_ai),
            Modifier.fillMaxWidth().padding(top = Space.xs),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

private fun newMessageId() = UUID.randomUUID().toString()

// NeedsOkCard asks for what a tool lacks: Allow opens the OS's own prompt or screen.
@Composable
private fun NeedsOkCard(card: NeedCard, answer: (allow: Boolean) -> Unit) {
    Card(Modifier.fillMaxWidth().padding(horizontal = Space.m)) {
        Column(
            Modifier.fillMaxWidth().padding(Space.l),
            verticalArrangement = Arrangement.spacedBy(Space.s)
        ) {
            Text(
                stringResource(R.string.access_needs_ok),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(stringResource(card.accesses.needs), style = MaterialTheme.typography.titleMedium)
            Row(
                Modifier.align(Alignment.End),
                horizontalArrangement = Arrangement.spacedBy(Space.s)
            ) {
                TextButton(onClick = { answer(false) }) {
                    Text(stringResource(R.string.common_not_now))
                }
                Button(onClick = { answer(true) }) { Text(stringResource(R.string.common_allow)) }
            }
        }
    }
}
