package dev.xenon.model

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import dev.xenon.design.Look.Space
import dev.xenon.design.XenonTheme
import dev.xenon.devices.DeviceBadge
import dev.xenon.shared.R

enum class ChoiceMark { None, Chosen }

// ChoiceRow is a row to choose: a device's badge when it is one, a name with
// a line under it, and on the right a check on the chosen one, then trailing.
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChoiceRow(
    title: String,
    detail: String?,
    mark: ChoiceMark,
    icon: String? = null,
    online: Boolean = true,
    failed: Boolean = false, // the line says why it failed
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    ListItem(
        headlineContent = { Text(title) },
        Modifier
            .combinedClickable(enabled = enabled, onLongClick = onLongClick, onClick = onClick)
            .semantics { selected = mark == ChoiceMark.Chosen }
            .alpha(if (enabled) 1f else 0.5f),
        supportingContent = detail?.let {
            { Text(it, color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant) }
        },
        leadingContent = icon?.let { { DeviceBadge(it, online) } },
        trailingContent = {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s), verticalAlignment = Alignment.CenterVertically) {
                when (mark) {
                    ChoiceMark.Chosen -> Icon(painterResource(R.drawable.icon_check), null, tint = XenonTheme.colors.link)
                    ChoiceMark.None -> {}
                }
                trailing?.invoke()
            }
        },
    )
}
