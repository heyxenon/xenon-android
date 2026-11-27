package dev.xenon.model

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.xenon.Model
import dev.xenon.XenonApp
import dev.xenon.design.Look.Space
import dev.xenon.design.PageScaffold
import dev.xenon.design.XenonTheme
import dev.xenon.design.said
import dev.xenon.devices.Heading
import dev.xenon.said
import dev.xenon.shared.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray

// LOCAL is the provider of models that run on this phone; they need no key.
const val LOCAL = "local"

// ModelPage says who answers. While another device answers, that is all it
// says; otherwise it lists this phone's sources, where a tap switches, a long
// press removes one, and Add adds one.
@Composable
fun ModelPage(app: XenonApp, back: () -> Unit, add: () -> Unit) {
    val device = app.thinkingOn
    LaunchedEffect(Unit) { runCatching { app.sources.load() } }
    PageScaffold(stringResource(R.string.model_label), back) { padding ->
        LazyColumn(contentPadding = padding) {
            if (device != null) {
                val label = app.network.peers.find { it.name == device }?.label ?: device
                item { Heading(stringResource(R.string.model_runs_on)) }
                item { ListItem(headlineContent = { Text(stringResource(R.string.model_answers, label)) }) }
                return@LazyColumn
            }
            items(app.sources.list, key = { it.id }) { SourceRow(app, it) }
            item {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.model_add)) },
                    Modifier.clickable(onClick = add),
                    leadingContent = { Icon(painterResource(R.drawable.icon_add), null) },
                )
            }
        }
    }
}

// SourceRow is one source, with a check on the one in use and how it loads.
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SourceRow(app: XenonApp, source: Source) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var failed by remember { mutableStateOf<String?>(null) }
    fun tryTo(action: suspend () -> Unit) {
        failed = null
        scope.launch {
            try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failed = context.said(e.message.orEmpty())
            }
        }
    }
    ListItem(
        headlineContent = { Text(source.name) },
        Modifier.combinedClickable(
            onLongClick = { if (!source.inUse) tryTo { app.sources.remove(source) } },
            onClick = { if (!source.inUse) tryTo { choose(app, source) } },
        ),
        supportingContent = {
            val why = failed ?: source.why.takeIf { source.state == "failed" }?.let { said(it) }
            when {
                why != null -> Text(why, color = MaterialTheme.colorScheme.error)
                source.state == "loading" -> Row(horizontalArrangement = Arrangement.spacedBy(Space.s), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(Space.m), strokeWidth = 2.dp)
                    Text(stringResource(R.string.model_loading))
                }
                source.email.isNotEmpty() -> Text(source.email)
            }
        },
        trailingContent = { if (source.inUse) Icon(painterResource(R.drawable.icon_check), null, tint = XenonTheme.colors.ok) },
    )
}

// choose has source answer: a local model by its name; an account or a
// provider with the model it used last, else its default.
private suspend fun choose(app: XenonApp, source: Source) {
    val name = source.model.ifEmpty {
        app.pickedModel()?.takeIf { it.provider == source.provider }?.name ?: defaultModel(app, source.provider)
    }
    val key = if (source.kind == "cloud") app.savedKey(source.provider).orEmpty() else ""
    app.useModel(Model(source.provider, name, key, source.name))
}

private suspend fun defaultModel(app: XenonApp, provider: String): String {
    val providers = JSONArray(withContext(Dispatchers.IO) { app.call("models", "{}") })
    val listed = List(providers.length()) { providers.getJSONObject(it) }.first { it.getString("id") == provider }
    return listed.optString("default_large_model_id").ifEmpty { listed.getJSONArray("models").getJSONObject(0).getString("id") }
}
