package io.github.amahteru.locationspoofer.ui.components

import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import io.github.amahteru.locationspoofer.ui.theme.AppDefaults
import io.github.amahteru.locationspoofer.ui.theme.AppSpacing

@Composable
fun SwitchListItem(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    summary: String? = null,
) {
    ListItem(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        supportingContent = summary?.let { { Text(it) } },
        leadingContent =
            icon?.let {
                { Icon(it, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
            },
        trailingContent = { Switch(checked = checked, onCheckedChange = null) },
        colors = AppDefaults.listItemColors(),
    ) {
        Text(title)
    }
}

fun Modifier.listItemBleed(bleed: Dp = AppSpacing.lg): Modifier =
    layout { measurable, constraints ->
        val extra = bleed.roundToPx() * 2
        val placeable =
            measurable.measure(
                constraints.copy(
                    minWidth = constraints.minWidth + extra,
                    maxWidth =
                        if (constraints.hasBoundedWidth) constraints.maxWidth + extra
                        else constraints.maxWidth,
                )
            )
        layout(placeable.width - extra, placeable.height) {
            placeable.place(-bleed.roundToPx(), 0)
        }
    }
