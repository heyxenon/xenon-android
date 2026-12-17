package dev.xenon

import android.content.Context
import dev.xenon.design.Words
import org.json.JSONObject

// Go tells the person things as a word's key and holes, so they read in the
// person's language; text from outside xenon, such as a model service's, shows as it is.
fun Context.said(text: String): String {
    val word = runCatching { JSONObject(text) }.getOrNull() ?: return text
    val key = word.optString("word").ifEmpty { return text }
    val args = word.optJSONObject("args") ?: JSONObject()
    return Words.format(
        this,
        key,
        args.keys().asSequence().associateWith { args.get(it).toString() }
    )
}
