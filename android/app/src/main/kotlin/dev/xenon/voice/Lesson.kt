package dev.xenon.voice

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Lesson is teaching xenon the person's voice, while its page shows: first
 * what it takes, then each take, "Hey xenon" and then the sentences read out,
 * then done. wakeAfter turns the wake word on once it is done.
 */
class Lesson(val wakeAfter: Boolean) {
    enum class Stage { Intro, Taking, Done }

    var stage by mutableStateOf(Stage.Intro)
        private set

    /** takes is how many takes are kept, of how many teaching needs. */
    var takes by mutableIntStateOf(0)
        private set
    var of by mutableIntStateOf(0)
        private set

    /** read is the sentence to read out now; null while "Hey xenon" is said. */
    var read by mutableStateOf<String?>(null)
        private set

    /** missed is why the last take couldn't be kept. */
    var missed by mutableStateOf<String?>(null)
        private set

    fun started(of: Int) {
        this.of = of
        stage = Stage.Taking
    }

    /** took counts the takes kept; after the last, teaching is done. */
    fun took(takes: Int) {
        this.takes = takes
        if (takes == of) stage = Stage.Done
    }

    /** kept shows the sentence to read next, or why the last take couldn't be kept. */
    fun kept(read: String?, missed: String?) {
        this.read = read
        this.missed = missed
    }
}
