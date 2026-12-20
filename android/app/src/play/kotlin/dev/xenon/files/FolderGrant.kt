package dev.xenon.files

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree

// FolderGrant asks the person for a folder in Android's folder picker and
// keeps xenon's access to it across restarts.
class FolderGrant : ComponentActivity() {
    private val choose = registerForActivityResult(OpenDocumentTree()) { tree ->
        tree?.let {
            contentResolver.takePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) choose.launch(null)
    }
}
