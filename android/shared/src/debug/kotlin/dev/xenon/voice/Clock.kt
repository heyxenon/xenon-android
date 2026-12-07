package dev.xenon.voice

import android.os.SystemClock

/**
 * Clock is a Mouth for tests that plays nothing: what it is given counts as
 * played as the wall clock moves on, sound at 24 kHz and the device voice at
 * 15 characters a second, one after the other, so Go hears again once xenon
 * would have finished speaking.
 */
class Clock(private val now: () -> Long = SystemClock::elapsedRealtime) : Mouth {
    private class Piece(val units: Long, val from: Long, val until: Long)

    private val pieces = mutableListOf<Piece>()

    @Synchronized override fun speech(pcm: ByteArray) {
        val samples = pcm.size / Float.SIZE_BYTES.toLong()
        add(samples, samples * 1000 / Speaker.RATE)
    }

    @Synchronized override fun say(text: String) {
        val characters = text.codePointCount(0, text.length).toLong()
        add(characters, characters * 1000 / CHARACTERS_A_SECOND)
    }

    @Synchronized override fun hush() = pieces.clear()

    @Synchronized override fun played(): Long {
        val at = now()
        return pieces.sumOf {
            when {
                at >= it.until -> it.units
                at <= it.from -> 0L
                else -> it.units * (at - it.from) / (it.until - it.from)
            }
        }
    }

    private fun add(units: Long, ms: Long) {
        val from = maxOf(now(), pieces.lastOrNull()?.until ?: 0L)
        pieces += Piece(units, from, from + ms)
    }

    private companion object {
        const val CHARACTERS_A_SECOND = 15
    }
}
