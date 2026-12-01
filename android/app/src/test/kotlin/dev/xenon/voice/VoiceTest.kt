package dev.xenon.voice

import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceTest {
    @Test
    fun clockPlaysWhatItIsGivenInTurn() {
        var now = 1_000L
        val clock = Clock { now }
        clock.say("Hi there.") // 9 characters, 600 ms
        clock.say("Hello there") // 11 characters, 733 ms
        assertEquals(0L, clock.played())
        now += 300
        assertEquals(4L, clock.played())
        now += 300
        assertEquals(9L, clock.played())
        now += 733
        assertEquals(20L, clock.played())
    }

    @Test
    fun hushStartsCountingOver() {
        var now = 0L
        val clock = Clock { now }
        clock.say("One two three.")
        now += 400
        clock.hush()
        assertEquals(0L, clock.played())
        clock.say("Fifteen letters") // 1 s
        now += 200
        assertEquals(3L, clock.played())
    }
}
