package dev.xenon

import android.content.Context
import com.google.android.gms.auth.blockstore.Blockstore
import com.google.android.gms.auth.blockstore.DeleteBytesRequest
import com.google.android.gms.auth.blockstore.RetrieveBytesRequest
import com.google.android.gms.auth.blockstore.StoreBytesData
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import java.util.concurrent.TimeUnit

// BlockStore keeps a secret in Google Play services' Block Store, which keeps it
// on this phone after xenon is uninstalled while the phone's Google backup is
// on, so a reinstall finds it again. It stays on this phone: a backup to a new
// phone would give two phones one identity. Block Store takes under 4 KB an
// entry, so a longer secret is kept in parts, with their count under its own
// name. Without Play services it keeps nothing. It waits for Play services, so
// call it off the main thread.
class BlockStore(context: Context) {
    private val client = Blockstore.getClient(context)

    operator fun get(name: String): String? = runCatching {
        val key = keyOf(name)
        val count = read(listOf(key))[key]?.toInt() ?: return null
        val parts = read(partKeys(key, count))
        partKeys(key, count).joinToString("") { parts.getValue(it) }
    }.getOrNull()

    // An empty secret deletes it.
    operator fun set(name: String, secret: String) {
        val key = keyOf(name)
        val old = runCatching { read(listOf(key))[key]?.toInt() }.getOrNull() ?: 0
        runCatching {
            await(
                client.deleteBytes(
                    DeleteBytesRequest.Builder().setKeys(listOf(key) + partKeys(key, old)).build()
                )
            )
        }
        if (secret.isEmpty()) return
        runCatching {
            val parts = secret.chunked(PART_CHARS)
            partKeys(key, parts.size).zip(parts).forEach { (partKey, part) -> store(partKey, part) }
            store(key, parts.size.toString())
        }
    }

    private fun read(keys: List<String>): Map<String, String> {
        val got = await(client.retrieveBytes(RetrieveBytesRequest.Builder().setKeys(keys).build()))
        return got.blockstoreDataMap.mapValues { String(it.value.bytes) }
    }

    private fun store(key: String, value: String) {
        await(
            client.storeBytes(
                StoreBytesData.Builder().setKey(key).setBytes(value.toByteArray()).build()
            )
        )
    }

    private fun partKeys(key: String, count: Int) = List(count) { "${key}_$it" }

    // Block Store takes keys of letters, digits, "-" and "_".
    private fun keyOf(name: String) = name.replace(Regex("[^A-Za-z0-9_-]"), "_")

    private fun <T> await(task: Task<T>): T = Tasks.await(task, WAIT_SECONDS, TimeUnit.SECONDS)

    private companion object {
        const val WAIT_SECONDS = 10L

        // Under Block Store's 4096 bytes an entry; secrets are base64, a byte a character.
        const val PART_CHARS = 4000
    }
}
