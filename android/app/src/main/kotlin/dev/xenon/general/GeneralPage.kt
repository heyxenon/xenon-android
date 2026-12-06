package dev.xenon.general

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import dev.xenon.design.PageScaffold
import dev.xenon.model.Group
import dev.xenon.shared.R

// GeneralPage is a column of cards about xenon itself; the sideloaded build adds its update rows under the version.
@Composable
fun GeneralPage(back: () -> Unit) {
    PageScaffold(stringResource(R.string.general_title), back) { padding ->
        Column(Modifier.padding(padding).verticalScroll(rememberScrollState())) {
            Group(null) {
                Version()
                Update.Rows()
            }
        }
    }
}

@Composable
private fun Version() {
    val context = LocalContext.current
    val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }
    ListItem(
        headlineContent = { Text(stringResource(R.string.general_version, version)) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}
