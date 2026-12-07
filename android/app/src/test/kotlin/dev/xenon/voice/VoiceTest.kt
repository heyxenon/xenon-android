package dev.xenon.voice

import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceTest {
    @Test
    fun silencedThenResumedResetsOnce() {
        var resumed = 0
        val silence = Silence { resumed++ }
        val passed = listOf(false, true, true, true, false, false).map(silence::passes)
        assertEquals(listOf(true, false, false, false, true, true), passed)
        assertEquals(1, resumed)
    }

    @Test
    fun clockPlaysWhatItIsGivenInTurn() {
        var now = 1_000L
        val clock = Clock { now }
        clock.speech(ByteArray(Speaker.RATE / 2 * Float.SIZE_BYTES)) // half a second
        clock.say("Hello there") // 11 characters, 733 ms
        assertEquals(0L, clock.played())
        now += 250
        assertEquals(Speaker.RATE / 4L, clock.played())
        now += 250
        assertEquals(Speaker.RATE / 2L, clock.played())
        now += 733
        assertEquals(Speaker.RATE / 2L + 11, clock.played())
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
