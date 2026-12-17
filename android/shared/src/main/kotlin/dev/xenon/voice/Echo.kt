package dev.xenon.voice

import android.util.Log

/**
 * Echo takes xenon's natural voice out of what the mic hears while talking:
 * WebRTC's echo canceller (the phone app's cpp/echo.cpp), told each sound
 * as it goes to the speaker. It works on top of the phone's own canceller,
 * which some phones lack and many run weakly. The device voice isn't told:
 * its sound reaches the app well before it plays, by more than the canceller
 * can follow, so the phone's own canceller has it alone, as it plays as a call.
 */
class Echo private constructor() {
    private val handle = make(Mic.RATE, Speaker.RATE)

    /** played takes count samples of the natural voice from at, as they go to the speaker. */
    fun played(sound: FloatArray, at: Int, count: Int) = played(handle, sound, at, count)

    /** heard takes the echo out of the mic's first count samples, in place. */
    fun heard(sound: FloatArray, count: Int) = heard(handle, sound, count)

    private external fun make(heardRate: Int, playedRate: Int): Long

    private external fun played(handle: Long, sound: FloatArray, at: Int, count: Int)

    private external fun heard(handle: Long, sound: FloatArray, count: Int)

    companion object {
        /** open opens the canceller, or is null where its library is missing, as in unit tests. */
        fun open(): Echo? = runCatching {
            System.loadLibrary("xenon_echo")
            Echo()
        }.onFailure {
            Log.i("xenon", "no echo canceller of xenon's own: ${it.message}")
        }.getOrNull()
    }
}
