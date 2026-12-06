package dev.xenon.chat

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.xenon.access.Gate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

// Calls run off the main thread, as some take seconds; shared/libxenon/chats/README.md describes them.
class Chats(
    private val call: (name: String, args: String) -> String,
    private val gate: Gate,
    private val name: () -> String?,
) {
    var list by mutableStateOf(emptyList<Chat>())
        private set

    var listed by mutableStateOf(false)
        private set

    // null for a new chat not sent yet.
    var open by mutableStateOf<String?>(null)
        private set

    var history by mutableStateOf(emptyList<Entry>())
        private set

    var queue by mutableStateOf(emptyList<Queued>())
        private set

    // The reply as it streams, until xenon's entry stores it.
    var steps by mutableStateOf(emptyList<Part>())
        private set

    var opening by mutableStateOf(false)
        private set

    // Why the open chat couldn't be read, or null.
    var failed by mutableStateOf<String?>(null)
        private set

    // The chat whose turn ran here while a tool lacked access; it offers Continue until that is sent.
    var continueIn by mutableStateOf<String?>(null)
        private set

    // What a new chat's input starts with, unsent, as Fix in chat and Change leave it; the input takes it once.
    var draft by mutableStateOf("")
        private set

    fun startWith(text: String) {
        clear(null)
        draft = text
    }

    fun takeDraft() = draft.also { draft = "" }

    private val turns = mutableStateMapOf<String, Turn>()

    // A call can answer with news older than an event that came while it ran, so heardAt keeps when each kind of news last came.
    private var heard = 0
    private val heardAt = mutableMapOf<String, Int>()

    val turn get() = open?.let { turns[it] }

    private val startedAt = mutableMapOf<String, Long>()

    // In SystemClock.elapsedRealtime milliseconds.
    val runningSince get() = open?.takeIf { isRunning(it) }?.let { startedAt[it] }

    fun isRunning(chat: String) = turns[chat]?.state == Turn.RUNNING

    suspend fun refresh() {
        val since = heard
        val chats = JSONArray(xenon("chats", JSONObject()))
        if (!heardSince("chats", since)) takeList(chats, since)
    }

    // A null chat opens a new one.
    suspend fun show(chat: String?) {
        if (chat != null && chat == open) return
        clear(chat)
        if (chat != null) load(chat)
    }

    suspend fun reload() {
        open?.let { load(it) }
    }

    // Sending again with the same message ID after a failure doesn't get it answered twice.
    suspend fun send(text: String, message: String) {
        val from = open
        val args = JSONObject().put("chat", from.orEmpty()).put("text", text).put("message", message)
        val chat = JSONObject(xenon("send", args)).getString("chat")
        if (open != from) return // the person opened another chat meanwhile
        if (from == null) {
            open = chat
            // Events may have come before open named this new chat; if this read fails, later events bring the rest.
            runCatching { read(chat) }
        }
    }

    fun continued() {
        continueIn = null
    }

    suspend fun rename(chat: String, title: String) {
        xenon("rename", JSONObject().put("chat", chat).put("title", title))
    }

    // The chats event removes it from the list; the open one closes at once.
    suspend fun delete(chat: String) {
        xenon("delete", JSONObject().put("chat", chat))
        if (open == chat) clear(null)
    }

    suspend fun stop() {
        val chat = open ?: return
        xenon("stop", JSONObject().put("chat", chat))
    }

    suspend fun unqueue(message: Queued) {
        xenon("unqueue", JSONObject().put("chat", message.chat).put("message", message.id))
    }

    fun onEvent(topic: String, body: String) {
        heard++
        when (topic) {
            // An event is the newest news, so nothing was heard since it.
            "chats" -> {
                heardAt["chats"] = heard
                takeList(JSONArray(body), since = heard)
            }
            "turn" -> takeTurn(Turn(JSONObject(body)))
            "queue" -> takeQueue(JSONObject(body))
            "history" -> takeHistory(JSONObject(body))
            "step" -> takeStep(JSONObject(body))
        }
    }

    private suspend fun load(chat: String) {
        opening = true
        failed = null
        try {
            read(chat)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (open == chat) failed = e.message.orEmpty()
        } finally {
            if (open == chat) opening = false
        }
    }

    // Keeps what events brought while the calls ran.
    private suspend fun read(chat: String) {
        val since = heard
        val held = entries(JSONArray(xenon("history", JSONObject().put("chat", chat))))
        val waiting = queued(JSONArray(xenon("queue", JSONObject().put("chat", chat))))
        if (open != chat) return
        if (!heardSince("whole $chat", since)) history = joined(held, history)
        if (!heardSince("queue $chat", since)) queue = waiting
    }

    // A chat listed without a turn has none any more, as after a rejoin.
    private fun takeList(chats: JSONArray, since: Int) {
        val before = list
        list = List(chats.length()) { Chat(chats.getJSONObject(it)) }
        listed = true
        // Another device deleted the open chat.
        if (before.any { it.id == open } && list.none { it.id == open }) clear(null)
        for (chat in list) {
            if (heardSince("turn ${chat.id}", since)) continue
            if (chat.turn != null) keepTurn(chat.turn) else turns.remove(chat.id)
        }
    }

    private fun takeTurn(turn: Turn) {
        heardAt["turn ${turn.chat}"] = heard
        keepTurn(turn)
        if (turn.state == Turn.RUNNING) {
            // A new turn here tries its tools again, so what an older one lacked no longer stands.
            if (isHere(turn.device)) {
                gate.continued()
                continueIn = null
            }
            return
        }
        if (turn.chat == open) steps = emptyList()
        // This device runs one turn at a time, so a tool that lacked access
        // here belongs to the turn that just ended here.
        if (isHere(turn.device) && gate.missing.isNotEmpty()) continueIn = turn.chat
    }

    private fun keepTurn(turn: Turn) {
        if (turn.state == Turn.RUNNING && !isRunning(turn.chat)) startedAt[turn.chat] = SystemClock.elapsedRealtime()
        turns[turn.chat] = turn
    }

    // "" is this device before it joined.
    fun isHere(device: String) = device == "" || device == name()

    private fun takeQueue(news: JSONObject) {
        val chat = news.getString("chat")
        heardAt["queue $chat"] = heard
        if (chat == open) queue = queued(news.getJSONArray("queue"))
    }

    private fun takeHistory(news: JSONObject) {
        val chat = news.getString("chat")
        val whole = news.optBoolean("whole")
        if (whole) heardAt["whole $chat"] = heard
        if (chat != open) return
        val entries = entries(news.getJSONArray("entries"))
        history = if (whole) entries else joined(history, entries)
        // xenon's stored entry holds what its steps showed.
        if (entries.any { it.author == Entry.XENON }) steps = emptyList()
    }

    private fun takeStep(news: JSONObject) {
        if (news.getString("chat") != open) return
        var shown = steps
        for (part in parts(news.getJSONArray("parts"))) {
            val last = shown.lastOrNull()
            shown = when {
                part is Part.Text && last is Part.Text -> shown.dropLast(1) + Part.Text(last.text + part.text)
                part is Part.Thought && last is Part.Thought -> shown.dropLast(1) + Part.Thought(last.text + part.text)
                else -> shown + part
            }
        }
        steps = shown
    }

    private fun clear(chat: String?) {
        open = chat
        history = emptyList()
        queue = emptyList()
        steps = emptyList()
        opening = false
        failed = null
    }

    private fun heardSince(news: String, since: Int) = (heardAt[news] ?: 0) > since

    private suspend fun xenon(name: String, args: JSONObject): String =
        withContext(Dispatchers.IO) { call(name, args.toString()) }

    companion object {
        val TOPICS = setOf("chats", "turn", "queue", "history", "step")
    }
}

// An entry can come both in a history event and in the history just read.
private fun joined(shown: List<Entry>, more: List<Entry>): List<Entry> {
    val ids = shown.map { it.id }.toSet()
    return shown + more.filter { it.id !in ids }
}

class Chat(json: JSONObject) {
    val id: String = json.getString("id")
    val title: String = json.getString("title")
    val turn = json.optJSONObject("turn")?.let(::Turn)
}

class Turn(json: JSONObject) {
    val chat: String = json.getString("chat")
    val device: String = json.getString("device")
    val state: String = json.getString("state")
    val error: String = json.optString("error")

    companion object {
        const val RUNNING = "running"
        const val STOPPED = "stopped"
        const val FAILED = "failed"
        const val AWAY = "away"
    }
}

class Queued(json: JSONObject) {
    val id: String = json.getString("id")
    val chat: String = json.getString("chat")
    val text: String = json.getString("text")
    val from: String = json.getString("from") // the device it was sent from
}

class Entry(json: JSONObject) {
    val id: String = json.getString("id")
    val author: String = json.getString("author")
    val parts = parts(json.getJSONArray("parts"))

    // Marks xenon's entry holding what a stopped reply had written.
    val stopped = json.optBoolean("stopped")

    companion object {
        const val XENON = "xenon"
    }
}

sealed interface Part {
    data class Text(val text: String) : Part
    data class Thought(val text: String) : Part
    data class Call(val tool: String) : Part
}

private fun entries(list: JSONArray) = List(list.length()) { Entry(list.getJSONObject(it)) }

private fun queued(list: JSONArray) = List(list.length()) { Queued(list.getJSONObject(it)) }

private fun parts(list: JSONArray) = List(list.length()) { part(list.getJSONObject(it)) }

private fun part(json: JSONObject): Part {
    val call = json.optJSONObject("functionCall")
    return when {
        call != null -> Part.Call(call.getString("name"))
        json.optBoolean("thought") -> Part.Thought(json.optString("text"))
        else -> Part.Text(json.optString("text"))
    }
}
