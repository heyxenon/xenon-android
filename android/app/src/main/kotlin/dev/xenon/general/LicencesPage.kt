package dev.xenon.general

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import dev.xenon.Licences
import dev.xenon.design.Look.Space
import dev.xenon.design.PageScaffold
import dev.xenon.model.ChoiceMark
import dev.xenon.model.ChoiceRow
import dev.xenon.model.Group
import dev.xenon.model.RowDivider
import dev.xenon.shared.R

// LicencesPage is xenon's copyright and licence, links to the licence and to
// this release's source, and the third-party notices.
@Composable
fun LicencesPage(back: () -> Unit) {
    val context = LocalContext.current
    val licences = remember { Licences(context) }
    val uri = LocalUriHandler.current
    // A TV may have no browser; the link stays readable under its name.
    val open = { url: String -> runCatching { uri.openUri(url) } }
    PageScaffold(stringResource(R.string.general_licences), back) { padding ->
        LazyColumn(contentPadding = padding) {
            item {
                Group(null) {
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.general_copyright)) },
                        supportingContent = { Text(stringResource(R.string.general_no_warranty)) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                    )
                    RowDivider()
                    ChoiceRow(
                        stringResource(R.string.general_agpl),
                        Licences.AGPL,
                        ChoiceMark.None
                    ) {
                        open(Licences.AGPL)
                    }
                    RowDivider()
                    ChoiceRow(
                        stringResource(R.string.general_source),
                        licences.source,
                        ChoiceMark.None
                    ) {
                        open(licences.source)
                    }
                }
            }
            items(licences.paragraphs) {
                Text(
                    it,
                    Modifier.padding(horizontal = Space.l, vertical = Space.xs).focusable(),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}
