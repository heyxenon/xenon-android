package dev.xenon.general

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import dev.xenon.BuildConfig
import dev.xenon.design.PageScaffold
import dev.xenon.model.ChoiceMark
import dev.xenon.model.ChoiceRow
import dev.xenon.model.Group
import dev.xenon.shared.R

// GeneralPage is a column of cards about xenon itself; the sideloaded build adds its update rows under the version.
@Composable
fun GeneralPage(back: () -> Unit, licences: () -> Unit) {
    val uri = LocalUriHandler.current
    PageScaffold(stringResource(R.string.general_title), back) { padding ->
        Column(Modifier.padding(padding).verticalScroll(rememberScrollState())) {
            Group(null) {
                ListItem(
                    headlineContent = {
                        Text(stringResource(R.string.general_version, BuildConfig.VERSION_NAME))
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                )
                Update.Rows()
                ListItem(
                    headlineContent = { Text(stringResource(R.string.general_privacy)) },
                    modifier = Modifier.clickable(role = Role.Button) { uri.openUri(PRIVACY) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                )
            }
            Group(null) {
                ChoiceRow(
                    stringResource(R.string.general_licences),
                    null,
                    ChoiceMark.None,
                    icon = R.drawable.icon_document,
                    onClick = licences
                )
            }
        }
    }
}

private const val PRIVACY = "https://heyxenon.com/privacy/"
