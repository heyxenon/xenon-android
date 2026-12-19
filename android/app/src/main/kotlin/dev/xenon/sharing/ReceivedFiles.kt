package dev.xenon.sharing

import android.database.Cursor
import android.database.MatrixCursor
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract.Document
import android.provider.DocumentsContract.Root
import android.provider.DocumentsProvider
import android.webkit.MimeTypeMap
import dev.xenon.shared.R
import java.io.File
import java.io.FileNotFoundException

// ReceivedFiles shows the files other devices sent this one in the Files app,
// under xenon, as Go keeps them in the app's own folder.
class ReceivedFiles : DocumentsProvider() {
    private val folder get() = context!!.filesDir.resolve(FOLDER).canonicalFile

    override fun onCreate() = true

    override fun queryRoots(projection: Array<out String>?): Cursor =
        MatrixCursor(projection ?: ROOT_COLUMNS).apply {
            newRow()
                .add(Root.COLUMN_ROOT_ID, ROOT)
                .add(Root.COLUMN_DOCUMENT_ID, ROOT)
                .add(Root.COLUMN_TITLE, context!!.getString(R.string.app_name))
                .add(Root.COLUMN_ICON, R.mipmap.ic_launcher)
                .add(Root.COLUMN_FLAGS, Root.FLAG_LOCAL_ONLY)
        }

    override fun queryDocument(id: String, projection: Array<out String>?): Cursor =
        MatrixCursor(projection ?: DOCUMENT_COLUMNS).apply { add(fileOf(id)) }

    override fun queryChildDocuments(
        parent: String,
        projection: Array<out String>?,
        sortOrder: String?
    ): Cursor = MatrixCursor(projection ?: DOCUMENT_COLUMNS).apply {
        // A name starting with a dot is a file still arriving.
        fileOf(parent).listFiles()?.filterNot { it.name.startsWith(".") }?.forEach { add(it) }
    }

    override fun openDocument(
        id: String,
        mode: String,
        signal: CancellationSignal?
    ): ParcelFileDescriptor =
        ParcelFileDescriptor.open(fileOf(id), ParcelFileDescriptor.MODE_READ_ONLY)

    private fun MatrixCursor.add(file: File) {
        newRow()
            .add(Document.COLUMN_DOCUMENT_ID, idOf(file))
            .add(Document.COLUMN_DISPLAY_NAME, file.name)
            .add(Document.COLUMN_MIME_TYPE, typeOf(file))
            .add(Document.COLUMN_SIZE, file.length())
            .add(Document.COLUMN_LAST_MODIFIED, file.lastModified())
            .add(Document.COLUMN_FLAGS, 0)
    }

    private fun idOf(file: File) =
        if (file == folder) ROOT else "$ROOT/${file.relativeTo(folder).path}"

    // fileOf refuses ids that leave the folder, such as xenon/../keys.
    private fun fileOf(id: String): File {
        val file = folder.resolve(id.removePrefix(ROOT).removePrefix("/")).canonicalFile
        if (!file.startsWith(folder)) throw FileNotFoundException(id)
        return file
    }

    private fun typeOf(file: File) = if (file == folder || file.isDirectory) {
        Document.MIME_TYPE_DIR
    } else {
        MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase())
            ?: "application/octet-stream"
    }

    private companion object {
        const val ROOT = "xenon"
        const val FOLDER = "network/xenon"
        val ROOT_COLUMNS = arrayOf(
            Root.COLUMN_ROOT_ID,
            Root.COLUMN_DOCUMENT_ID,
            Root.COLUMN_TITLE,
            Root.COLUMN_ICON,
            Root.COLUMN_FLAGS
        )
        val DOCUMENT_COLUMNS = arrayOf(
            Document.COLUMN_DOCUMENT_ID,
            Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_MIME_TYPE,
            Document.COLUMN_SIZE,
            Document.COLUMN_LAST_MODIFIED,
            Document.COLUMN_FLAGS
        )
    }
}
