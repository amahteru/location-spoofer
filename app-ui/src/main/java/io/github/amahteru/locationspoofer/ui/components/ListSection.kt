package io.github.amahteru.locationspoofer.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import io.github.amahteru.locationspoofer.ui.theme.AppDefaults
import io.github.amahteru.locationspoofer.ui.theme.AppSpacing

class ListSectionScope internal constructor() {
    internal val items = mutableListOf<@Composable (ListItemShapes) -> Unit>()

    fun item(content: @Composable (shapes: ListItemShapes) -> Unit) {
        items += content
    }
}

@Composable
fun ListSection(
    modifier: Modifier = Modifier,
    title: String? = null,
    content: ListSectionScope.() -> Unit,
) {
    val items = ListSectionScope().apply(content).items
    Column(modifier) {
        if (title != null) SectionTitle(title)
        Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
            items.forEachIndexed { index, item ->
                item(ListItemDefaults.segmentedShapes(index, items.size))
            }
        }
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmallEmphasized,
        color = MaterialTheme.colorScheme.primary,
        modifier =
            modifier.padding(start = AppSpacing.lg, top = AppSpacing.md, bottom = AppSpacing.sm),
    )
}

@Composable
fun NavigationItem(
    shapes: ListItemShapes,
    title: String,
    onClick: () -> Unit,
    summary: String? = null,
    summaryColor: Color = Color.Unspecified,
    trailing: @Composable () -> Unit = {
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null)
    },
    badge: @Composable () -> Unit,
) {
    SegmentedListItem(
        onClick = onClick,
        shapes = shapes,
        modifier = Modifier.animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec()),
        leadingContent = badge,
        supportingContent = summary?.let { { Text(it, color = summaryColor) } },
        trailingContent = trailing,
        colors = AppDefaults.listItemColors(),
    ) {
        Text(title)
    }
}

@Composable
fun SwitchItem(
    shapes: ListItemShapes,
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    icon: ImageVector? = null,
    summary: String? = null,
) {
    SegmentedListItem(
        checked = checked,
        onCheckedChange = onCheckedChange,
        shapes = shapes.copy(selectedShape = shapes.shape),
        modifier = Modifier.semantics { role = Role.Switch },
        leadingContent = icon?.let { { ShapeBadge(it) } },
        supportingContent = summary?.let { { Text(it) } },
        trailingContent = { Switch(checked = checked, onCheckedChange = null) },
        colors = AppDefaults.listItemColors(),
    ) {
        Text(title)
    }
}

@Composable
fun RadioItem(
    shapes: ListItemShapes,
    selected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
    supporting: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    SegmentedListItem(
        selected = selected,
        onClick = onSelect,
        shapes = shapes,
        modifier = modifier,
        leadingContent = { RadioButton(selected = selected, onClick = null) },
        supportingContent = supporting,
        trailingContent = trailing,
        colors =
            ListItemDefaults.segmentedColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
            ),
        content = content,
    )
}

@Composable
fun SectionBlock(shapes: ListItemShapes, content: @Composable ColumnScope.() -> Unit) {
    Surface(shape = shapes.shape, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(AppSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
            content = content,
        )
    }
}

@Composable
fun SectionBlockHeader(icon: ImageVector, title: String, summary: String? = null) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ShapeBadge(icon)
        Column {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (summary != null) {
                Text(
                    summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
