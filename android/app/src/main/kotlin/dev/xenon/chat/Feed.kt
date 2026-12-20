package dev.xenon.chat

import android.os.SystemClock
import android.text.format.DateUtils
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mikepenz.markdown.m3.Markdown
import com.mikepenz.markdown.m3.markdownColor
import com.mikepenz.markdown.m3.markdownTypography
import com.mikepenz.markdown.model.rememberMarkdownState
import dev.xenon.XenonApp
import dev.xenon.design.Look
import dev.xenon.design.Look.Space
import dev.xenon.design.Mark
import dev.xenon.design.landsTheSplash
import dev.xenon.design.said
import dev.xenon.design.tryTo
import dev.xenon.shared.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor
import org.json.JSONObject

@Composable
fun Feed(chats: Chats, unqueue: (Queued) -> Unit, modifier: Modifier) {
    val feed = remember(chats.history, chats.steps) { feedItems(chats.history, chats.steps) }
    val turn = chats.turn
    // A stopped reply already says so under its text.
    val stoppedReplyLast = chats.history.lastOrNull()?.stopped == true
    val ended = turn?.let { ended(it, stoppedReplyLast) }
    val list = rememberLazyListState()
    AnnounceReply(chats.open, turn?.state == Turn.RUNNING, chats.history)
    // A keyed list keeps the item in view, so follow new items while the newest is in view.
    LaunchedEffect(feed.size, chats.queue.size, turn?.state) {
        if (list.firstVisibleItemIndex <= 1) list.animateScrollToItem(0)
    }
    // Laid out from the bottom up, so the newest stays in view as a reply grows.
    LazyColumn(
        modifier,
        state = list,
        contentPadding = PaddingValues(Space.l),
        reverseLayout = true,
        verticalArrangement = Arrangement.spacedBy(Space.m, Alignment.Bottom)
    ) {
        if (turn?.state ==
            Turn.RUNNING
        ) {
            item { Working(toolInUse(chats.history), chats.runningSince) }
        }
        items(chats.queue.asReversed(), key = { it.id }) {
            Waiting(it, chats.isHere(it.from), unqueue)
        }
        if (ended != null) item { Ended(ended, failed = turn?.state == Turn.FAILED) }
        items(feed.asReversed(), key = { it.key }) { ShowItem(it) }
    }
}

// With nothing to answer, it says so and offers the model page; status is Go's word for who answers, as the model loading,
// and model starts or stops the model on this phone.
@Composable
fun EmptyChat(
    modifier: Modifier,
    chooseModel: (() -> Unit)?,
    status: String? = null,
    model: @Composable () -> Unit = {}
) {
    Column(
        modifier.padding(Space.xl),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Mark(64.dp, Modifier.landsTheSplash())
        Text(
            status
                ?: stringResource(
                    if (chooseModel == null) R.string.chat_empty else R.string.model_nothing_answers
                ),
            Modifier.padding(top = Space.l),
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center
        )
        if (chooseModel != null) {
            Button(onClick = chooseModel, Modifier.padding(top = Space.l)) {
                Text(stringResource(R.string.model_choose_who))
            }
        }
        Box(Modifier.padding(top = Space.l)) { model() }
    }
}

@Composable
fun OpenFailed(why: String, retry: () -> Unit, modifier: Modifier) {
    Column(
        modifier.padding(Space.xl),
        verticalArrangement = Arrangement.spacedBy(Space.s, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            stringResource(R.string.chat_open_failed),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center
        )
        Text(
            said(why),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        TextButton(onClick = retry) { Text(stringResource(R.string.common_try_again)) }
    }
}

@Composable
fun NothingYet(modifier: Modifier) {
    Box(modifier.padding(Space.xl), contentAlignment = Alignment.Center) {
        Text(
            stringResource(R.string.chat_nothing_yet),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

// key tells items apart, so an opened Work stays open as items come after it.
internal sealed interface FeedItem {
    val key: String

    data class Asked(override val key: String, val text: String) : FeedItem

    data class Reply(override val key: String, val text: String, val stopped: Boolean = false) :
        FeedItem

    data class Work(override val key: String, val parts: List<Part>) : FeedItem
}

private fun feedItems(history: List<Entry>, steps: List<Part>): List<FeedItem> {
    val items = mutableListOf<FeedItem>()
    for (entry in history) {
        entry.parts.forEachIndexed { i, part ->
            val key = "${entry.id}/$i"
            when {
                entry.author == Entry.XENON -> items.addPart(key, part)
                part is Part.Text -> items += FeedItem.Asked(key, part.text)
            }
        }
        val last = items.lastOrNull()
        if (entry.stopped && last is FeedItem.Reply && last.key.startsWith("${entry.id}/")) {
            items[items.lastIndex] = last.copy(stopped = true)
        }
    }
    steps.forEachIndexed { i, part -> items.addPart("step/$i", part) }
    return items
}

internal fun MutableList<FeedItem>.addPart(key: String, part: Part) {
    if (part is Part.Call) replyWasThought()
    val last = lastOrNull()
    when {
        part is Part.Text -> if (part.text.isNotBlank()) add(FeedItem.Reply(key, part.text.trim()))
        last is FeedItem.Work -> set(lastIndex, last.copy(parts = last.parts + part))
        else -> add(FeedItem.Work(key, listOf(part)))
    }
}

// Text written before a tool call is the model at work, not its reply: it folds into the turn's steps.
private fun MutableList<FeedItem>.replyWasThought() {
    val turn = subList(indexOfLast { it is FeedItem.Asked } + 1, size)
    if (turn.none { it is FeedItem.Reply }) return
    val key = turn.first().key
    val parts = turn.flatMap {
        when (it) {
            is FeedItem.Reply -> listOf(Part.Thought(it.text))
            is FeedItem.Work -> it.parts
            is FeedItem.Asked -> emptyList()
        }
    }
    turn.clear()
    add(FeedItem.Work(key, parts))
}

@Composable
private fun ShowItem(item: FeedItem) {
    when (item) {
        is FeedItem.Asked -> Asked(item.text)
        is FeedItem.Reply -> Reply(item.text, item.stopped)
        is FeedItem.Work -> Work(item.parts)
    }
}

@Composable
private fun Reply(text: String, stopped: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        SelectionContainer { Answer(text) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (stopped) {
                Text(
                    stringResource(R.string.chat_stopped),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Spacer(Modifier.weight(1f))
            }
            ReplyMenu(text)
        }
    }
}

// ReplyMenu offers to report a reply as a bad answer, inside xenon.
@Composable
private fun ReplyMenu(text: String) {
    var open by remember { mutableStateOf(false) }
    var reporting by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, Modifier.size(32.dp)) {
            Icon(
                painterResource(R.drawable.icon_more),
                stringResource(R.string.chat_report),
                Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        DropdownMenu(open, { open = false }) {
            DropdownMenuItem(text = { Text(stringResource(R.string.chat_report)) }, onClick = {
                open = false
                reporting = true
            })
        }
    }
    if (reporting) Report(text) { reporting = false }
}

// Report sends xenon the answer and the person's note, only once they press Send.
@Composable
private fun Report(answer: String, close: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var note by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf<String?>(null) }
    val resources = LocalResources.current
    val sent = stringResource(R.string.chat_report_sent)
    // The account the report goes from, so the person knows it isn't anonymous.
    val email = XenonApp.app.network.email
    AlertDialog(
        onDismissRequest = close,
        title = { Text(stringResource(R.string.chat_report)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
                Text(stringResource(R.string.chat_report_about))
                if (email.isNotEmpty()) {
                    Text(
                        stringResource(R.string.chat_report_from, email),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedTextField(
                    note,
                    { note = it },
                    Modifier.fillMaxWidth(),
                    placeholder = { Text(stringResource(R.string.chat_report_note)) },
                    minLines = 3
                )
                failed?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(enabled = !sending, onClick = {
                sending = true
                failed = null
                scope.tryTo(context, {
                    failed = resources.getString(R.string.chat_report_failed, it)
                    sending = false
                }) {
                    val report = JSONObject().put("answer", answer).put("note", note.trim())
                    withContext(Dispatchers.IO) { XenonApp.app.call("report", report.toString()) }
                    Toast.makeText(context, sent, Toast.LENGTH_SHORT).show()
                    close()
                }
            }) { Text(stringResource(R.string.common_send)) }
        },
        dismissButton = {
            TextButton(onClick = close) { Text(stringResource(R.string.common_cancel)) }
        }
    )
}

@Composable
fun Answer(text: String) {
    val type = MaterialTheme.typography
    val code = type.bodyMedium.copy(fontFamily = FontFamily.Monospace)
    Markdown(
        // A reply grows as it streams, so the last one parsed stays until the next is.
        rememberMarkdownState(text, retainState = true, flavour = GFMFlavourDescriptor()),
        colors = markdownColor(codeBackground = MaterialTheme.colorScheme.surfaceContainerHigh),
        typography = markdownTypography(
            h1 = type.titleLarge, h2 = type.titleMedium, h3 = type.titleSmall,
            h4 = type.titleSmall, h5 = type.titleSmall, h6 = type.titleSmall,
            text = type.bodyLarge, paragraph = type.bodyLarge,
            code = code, inlineCode = code
        ),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun Asked(
    text: String,
    color: Color = MaterialTheme.colorScheme.tertiaryContainer,
    textColor: Color = MaterialTheme.colorScheme.onTertiaryContainer
) {
    Box(
        Modifier.fillMaxWidth().padding(start = Space.xxl),
        contentAlignment = Alignment.CenterEnd
    ) {
        val said = stringResource(R.string.chat_you, text)
        Surface(
            Modifier.clearAndSetSemantics { contentDescription = said },
            color = color,
            contentColor = textColor,
            shape = Bubble
        ) {
            Text(
                text,
                Modifier.padding(horizontal = Space.l, vertical = Space.m),
                style = MaterialTheme.typography.bodyLarge
            )
        }
    }
}

@Composable
private fun Waiting(message: Queued, sentHere: Boolean, unqueue: (Queued) -> Unit) {
    val caption = if (sentHere) {
        stringResource(R.string.chat_waiting)
    } else {
        stringResource(
            R.string.chat_waiting_from,
            XenonApp.app.network.labelOf(message.from)
        )
    }
    Column(horizontalAlignment = Alignment.End) {
        Asked(
            message.text,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            textColor = MaterialTheme.colorScheme.onSurface
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                caption,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            IconButton(onClick = { unqueue(message) }) {
                Icon(
                    painterResource(R.drawable.icon_close),
                    stringResource(R.string.chat_unqueue, message.text),
                    Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun Work(parts: List<Part>) {
    var open by remember { mutableStateOf(false) }
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    val tools = parts.count { it is Part.Call }
    val summary = if (tools ==
        0
    ) {
        stringResource(R.string.chat_thought)
    } else {
        pluralStringResource(R.plurals.chat_tools, tools, tools)
    }
    val action = stringResource(if (open) R.string.chat_steps_hide else R.string.chat_steps_show)
    Column {
        Row(
            Modifier.minimumInteractiveComponentSize().clickable(
                onClickLabel = action,
                role = Role.Button
            ) { open = !open },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.xs)
        ) {
            Text(summary, style = MaterialTheme.typography.bodyMedium, color = quiet)
            Icon(
                painterResource(
                    if (open) R.drawable.icon_chevron_up else R.drawable.icon_chevron_down
                ),
                null,
                Modifier.size(18.dp),
                tint = quiet
            )
        }
        if (open) {
            for (part in parts) {
                Step(part)
            }
        }
    }
}

@Composable
private fun Step(part: Part) {
    val text = when (part) {
        is Part.Call -> toolName(part.tool)
        is Part.Thought -> part.text.trim()
        is Part.Text -> part.text
    }
    Text(
        text,
        Modifier.padding(start = Space.l, bottom = Space.s),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

// TalkBack hears of each tool, but not of each second.
@Composable
fun Working(tool: String?, since: Long?) {
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.s)
    ) {
        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
        Text(
            tool?.let(::toolName) ?: stringResource(R.string.chat_working),
            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodyMedium,
            color = quiet
        )
        if (since != null) {
            val elapsed by produceState(0L, since) {
                while (true) {
                    value = (SystemClock.elapsedRealtime() - since) / 1000
                    delay(1000)
                }
            }
            Text(
                DateUtils.formatElapsedTime(elapsed),
                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                color = quiet
            )
        }
    }
}

// A call stored after the person's last message belongs to the running turn.
fun toolInUse(history: List<Entry>): String? {
    for (entry in history.asReversed()) {
        if (entry.author != Entry.XENON) return null
        val call = entry.parts.lastOrNull { it is Part.Call } as Part.Call?
        if (call != null) return call.tool
    }
    return null
}

// A streamed reply isn't read out as it grows, so TalkBack reads it once the turn ends.
@Composable
private fun AnnounceReply(chat: String?, running: Boolean, history: List<Entry>) {
    val view = LocalView.current
    var wasRunning by remember(chat) { mutableStateOf(running) }
    LaunchedEffect(chat, running) {
        if (wasRunning && !running) {
            val last = history.lastOrNull()?.takeIf { it.author == Entry.XENON }
            // Without the Markdown marks, which TalkBack would read out.
            val reply =
                last?.parts?.filterIsInstance<Part.Text>()?.joinToString("") {
                    it.text
                }.orEmpty().replace(MarkdownMarks, "")
            // Android 16 deprecates announcements for live regions, which would read every word as the reply streams in.
            @Suppress("DEPRECATION")
            if (reply.isNotBlank()) view.announceForAccessibility(reply)
        }
        wasRunning = running
    }
}

@Composable
private fun ended(turn: Turn, stoppedReplyLast: Boolean): String? = when (turn.state) {
    Turn.FAILED -> stringResource(R.string.chat_failed, said(turn.error))
    Turn.STOPPED -> if (stoppedReplyLast) null else stringResource(R.string.chat_stopped)
    Turn.AWAY -> stringResource(R.string.chat_away, XenonApp.app.network.labelOf(turn.device))
    else -> null
}

@Composable
private fun Ended(said: String, failed: Boolean) {
    val color =
        if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
    Text(
        said,
        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        style = MaterialTheme.typography.bodyMedium,
        color = color
    )
}

// open_app reads "Open app".
fun toolName(tool: String) = tool.replace('_', ' ').replaceFirstChar { it.uppercase() }

private val MarkdownMarks = Regex("[*`#>]")

private val Bubble = RoundedCornerShape(Look.Radius.bubble)
