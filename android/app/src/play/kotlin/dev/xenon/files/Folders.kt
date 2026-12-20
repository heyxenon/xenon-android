package dev.xenon.files

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.OpenableColumns
import dev.xenon.access.Setting
import dev.xenon.shared.R
import java.time.Instant
import org.json.JSONArray
import org.json.JSONObject

// Google Play allows an assistant no access to all files, so the person grants
// folders once in Android's folder picker, and Go reaches them through these
// calls, by the paths the folders have on the phone.

// KEPT_OPEN_MS is how long a file handed to Go stays open here: Go opens it
// again at once by its /proc path.
private const val KEPT_OPEN_MS = 120_000L

// The folder picker's own provider, whose document ids are paths on a volume.
private const val STORAGE = "com.android.externalstorage.documents"

// folderAccess is a folder the person granted.
fun folderAccess(context: Context): Setting = Setting(
    Intent(context, FolderGrant::class.java),
    R.string.access_your_files,
    needs = R.string.access_needs_files
) { folders(it).isNotEmpty() }

// fileCalls are the calls Go makes for files outside its own folder.
fun fileCalls(context: Context): Map<String, (JSONObject) -> JSONObject> = mapOf(
    "files.folders" to { _ ->
        JSONObject().put("folders", JSONArray(folders(context).map { it.path }))
    },
    "files.list" to { args -> JSONObject().put("files", list(context, args.getString("path"))) },
    "files.open" to { args -> open(context, document(context, args.getString("path"))) },
    "files.pick" to { _ -> open(context, PhotoPick.pick(context)) }
)

// Folder is a granted folder: its tree and its path on the phone.
private class Folder(val tree: Uri, val path: String)

// ponytail: folders on the phone's own storage only; map cloud providers' roots if people ask.
private fun folders(context: Context): List<Folder> =
    context.contentResolver.persistedUriPermissions
        .filter { it.isReadPermission && it.uri.authority == STORAGE }
        .mapNotNull { grant ->
            val id = DocumentsContract.getTreeDocumentId(grant.uri)
            pathOf(id)?.let { Folder(grant.uri, it) }
        }

// pathOf turns a storage document id, such as "primary:Documents/Work", into
// its path, such as /storage/emulated/0/Documents/Work.
private fun pathOf(id: String): String? {
    val (volume, inside) = id.split(':', limit = 2).takeIf { it.size == 2 } ?: return null
    val root = if (volume == "primary") {
        Environment.getExternalStorageDirectory().path
    } else {
        "/storage/$volume"
    }
    return if (inside.isEmpty()) root else "$root/$inside"
}

// document is the document at path, inside a granted folder.
private fun document(context: Context, path: String): Uri {
    val folder = folders(context)
        .firstOrNull { path == it.path || path.startsWith(it.path + "/") }
        ?: error("xenon can reach only the folders the person chose in Permissions › Files.")
    val treeId = DocumentsContract.getTreeDocumentId(folder.tree)
    val inside = path.removePrefix(folder.path).trimStart('/')
    val id = if (inside.isEmpty()) treeId else "${treeId.trimEnd('/')}/$inside"
    return DocumentsContract.buildDocumentUriUsingTree(folder.tree, id)
}

private fun list(context: Context, path: String): JSONArray {
    val folder = document(context, path)
    val children = DocumentsContract.buildChildDocumentsUriUsingTree(
        folder,
        DocumentsContract.getDocumentId(folder)
    )
    val columns = arrayOf(
        Document.COLUMN_DISPLAY_NAME,
        Document.COLUMN_MIME_TYPE,
        Document.COLUMN_SIZE,
        Document.COLUMN_LAST_MODIFIED
    )
    val files = JSONArray()
    context.contentResolver.query(children, columns, null, null, null)?.use { rows ->
        while (rows.moveToNext()) {
            val folder = rows.getString(1) == Document.MIME_TYPE_DIR
            val file = JSONObject()
                .put("name", rows.getString(0))
                .put("modified", Instant.ofEpochMilli(rows.getLong(3)).toString())
            if (folder) file.put("folder", true) else file.put("bytes", rows.getLong(2))
            files.put(file)
        }
    }
    return files
}

// open hands Go the file at uri as a /proc path it can read, with its name.
private fun open(context: Context, uri: Uri): JSONObject {
    val file = context.contentResolver.openFileDescriptor(uri, "r")
        ?: error("The file couldn't be opened.")
    Handler(Looper.getMainLooper()).postDelayed({ file.close() }, KEPT_OPEN_MS)
    return JSONObject()
        .put("path", "/proc/self/fd/${file.fd}")
        .put("name", nameOf(context, uri))
}

private fun nameOf(context: Context, uri: Uri): String =
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { if (it.moveToFirst()) it.getString(0) else null }
        ?: uri.lastPathSegment.orEmpty()
