package dev.xenon.model

import androidx.annotation.DrawableRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.xenon.design.Heading
import dev.xenon.design.Look.Space
import dev.xenon.design.XenonTheme
import dev.xenon.devices.DeviceBadge
import dev.xenon.shared.R

enum class ChoiceMark { None, Chosen }

// Group is a card of rows, with a title over it.
@Composable
fun Group(title: String?, content: @Composable ColumnScope.() -> Unit) {
    if (title != null) Heading(title)
    OutlinedCard(
        Modifier.fillMaxWidth().padding(
            horizontal = Space.l,
            vertical = if (title == null) Space.s else 0.dp
        ),
        colors = CardDefaults.outlinedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        content = content
    )
}

// Caption is a quiet line under a group, saying what it's for.
@Composable
fun Caption(words: String) {
    Text(
        words,
        Modifier.padding(horizontal = Space.l, vertical = Space.s),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

// A line between two rows of a group.
@Composable
fun RowDivider() = HorizontalDivider(Modifier.padding(start = Space.l))

// ChoiceRow is a row to choose: a device's badge or an icon, a name with a
// line under it, and on the right a check on the chosen one, then trailing.
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChoiceRow(
    title: String,
    detail: String?,
    mark: ChoiceMark,
    device: String? = null,
    @DrawableRes icon: Int? = null,
    online: Boolean = true,
    failed: Boolean = false, // the line says why it failed
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit
) {
    ListItem(
        headlineContent = { Text(title) },
        Modifier
            .combinedClickable(enabled = enabled, onLongClick = onLongClick, onClick = onClick)
            .semantics { selected = mark == ChoiceMark.Chosen }
            .alpha(if (enabled) 1f else 0.5f),
        supportingContent = detail?.let {
            {
                Text(
                    it,
                    color =
                        if (failed) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                )
            }
        },
        leadingContent = when {
            device != null -> ({ DeviceBadge(device, online) })

            icon != null -> (
                {
                    Icon(
                        painterResource(icon),
                        null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                )

            else -> null
        },
        trailingContent = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(Space.m),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (mark ==
                    ChoiceMark.Chosen
                ) {
                    Icon(
                        painterResource(R.drawable.icon_check),
                        null,
                        tint = XenonTheme.colors.link
                    )
                }
                trailing?.invoke()
            }
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
    )
}

// Rows separated by lines.
@Composable
fun <T> Rows(items: List<T>, row: @Composable (T) -> Unit) {
    Column {
        items.forEachIndexed { i, item ->
            if (i > 0) RowDivider()
            row(item)
        }
    }
}
