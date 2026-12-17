package dev.xenon.model

import android.text.format.Formatter
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.xenon.Model
import dev.xenon.XenonApp
import dev.xenon.design.Look.Space
import dev.xenon.design.XenonTheme
import dev.xenon.design.said
import dev.xenon.design.tryTo
import dev.xenon.models
import dev.xenon.shared.R
import org.json.JSONObject

// DownloadList is the models xenon offers to run on this phone that aren't
// here yet. One tap answers with it, which downloads and starts it; its row
// shows how far along it is, then it moves to Your models.
@Composable
fun DownloadList(app: XenonApp) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var failed by remember { mutableStateOf<String?>(null) }

    fun tryTo(action: suspend () -> Unit) {
        failed = null
        scope.tryTo(context, { failed = it }, action)
    }
    val here = app.sources.list.filter { it.kind == "local" && !it.notDownloaded }.map { it.model }
    val pending = app.local?.takeIf { it.notDownloaded }
    Rows(offered(app).filter { it.getString("id") !in here }) { model ->
        val id = model.getString("id")
        DownloadRow(
            app,
            model,
            pending?.takeIf { it.model == id },
            download = { tryTo { app.useModel(Model("local", id, "", model.getString("name"))) } },
            cancel = { tryTo { app.runModel(false) } }
        )
    }
    failed?.let {
        Text(
            it,
            Modifier.padding(horizontal = Space.l, vertical = Space.s),
            color = MaterialTheme.colorScheme.error
        )
    }
    Text(
        stringResource(R.string.model_local_about),
        Modifier.padding(horizontal = Space.l, vertical = Space.s),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

// DownloadRow is a model to download, what it's good for and its size; while
// source downloads it, how far along it is, or why it failed.
@Composable
private fun DownloadRow(
    app: XenonApp,
    model: JSONObject,
    source: Source?,
    download: () -> Unit,
    cancel: () -> Unit
) {
    val name = model.getString("name")
    val downloading = source?.state == "starting"
    ListItem(
        headlineContent = { Text(name) },
        Modifier.clickable(enabled = !downloading, onClick = download),
        leadingContent = {
            Icon(
                painterResource(R.drawable.icon_chip),
                null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        supportingContent = {
            when {
                downloading -> Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    LinearProgressIndicator(
                        { source.downloaded / 100f },
                        Modifier.fillMaxWidth().padding(top = Space.xs),
                        color = XenonTheme.colors.link,
                        gapSize = 0.dp,
                        drawStopIndicator = {}
                    )
                    Text(stringResource(R.string.model_downloading_short, source.downloaded))
                }

                source?.state == "failed" -> Text(
                    said(source.why),
                    color = MaterialTheme.colorScheme.error
                )

                else -> Text(
                    withSize(
                        app,
                        model.getString("id"),
                        said(model.optJSONObject("about")?.toString().orEmpty())
                    )
                )
            }
        },
        trailingContent = {
            if (downloading) {
                IconButton(cancel) {
                    Icon(
                        painterResource(R.drawable.icon_close),
                        stringResource(R.string.common_cancel)
                    )
                }
            } else {
                IconButton(download) {
                    Icon(
                        painterResource(R.drawable.icon_download),
                        stringResource(R.string.model_download_named, name),
                        tint = XenonTheme.colors.link
                    )
                }
            }
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
    )
}

// The models xenon offers to run on this phone, with their size and the word for what they're good for.
private fun offered(app: XenonApp) =
    app.providers.find { it.getString("id") == "local" }?.models().orEmpty()

// withSize follows text with the size of the model id offered here, if it has one.
@Composable
fun withSize(app: XenonApp, id: String, text: String): String {
    val size = offered(app).find { it.getString("id") == id }?.optLong("size") ?: 0
    if (size == 0L) return text
    // A no-break space keeps "6.2 GB" on one line.
    return stringResource(
        R.string.model_with_size,
        text,
        Formatter.formatShortFileSize(LocalContext.current, size).replace(' ', '\u00A0')
    )
}
