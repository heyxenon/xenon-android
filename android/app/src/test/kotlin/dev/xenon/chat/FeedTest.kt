package dev.xenon.chat

import org.junit.Assert.assertEquals
import org.junit.Test

class FeedTest {
    @Test
    fun textBeforeAToolCallIsAStepAndTextAfterTheLastIsTheReply() {
        val items = mutableListOf<FeedItem>(FeedItem.Asked("u/0", "what time is it?"))
        items.addPart("x1/0", Part.Text("Refs changed; use labels."))
        items.addPart("x2/0", Part.Call("local_time"))
        items.addPart("x3/0", Part.Text("Results are loading."))
        items.addPart("x4/0", Part.Call("local_time"))
        items.addPart("step/0", Part.Text("It's ten."))
        val steps = listOf(
            Part.Thought("Refs changed; use labels."),
            Part.Call("local_time"),
            Part.Thought("Results are loading."),
            Part.Call("local_time")
        )
        assertEquals(
            listOf(
                FeedItem.Asked("u/0", "what time is it?"),
                FeedItem.Work("x1/0", steps),
                FeedItem.Reply("step/0", "It's ten.")
            ),
            items
        )
    }
}
