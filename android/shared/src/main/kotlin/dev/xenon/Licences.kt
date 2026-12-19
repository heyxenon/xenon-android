package dev.xenon

import android.content.Context

// Licences is NOTICES.txt, which core/common/generate puts in the assets: the
// copyright, this release's source and the third-party notices.
class Licences(context: Context) {
    val notices = context.assets.open("NOTICES.txt").bufferedReader().use { it.readText() }

    // source is the link on NOTICES.txt's Source line.
    val source = notices.lineSequence().first { it.startsWith(SOURCE) }.removePrefix(SOURCE)

    // paragraphs are the notices a paragraph at a time, so a remote or a crown can scroll through them.
    val paragraphs = notices.split("\n\n").filter { it.isNotBlank() }

    companion object {
        const val AGPL = "https://www.gnu.org/licenses/agpl-3.0.html"
        private const val SOURCE = "Source: "
    }
}
