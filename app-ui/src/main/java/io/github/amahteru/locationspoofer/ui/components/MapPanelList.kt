package io.github.amahteru.locationspoofer.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.screen.RenameDialog
import io.github.amahteru.locationspoofer.ui.theme.AppDefaults
import io.github.amahteru.locationspoofer.ui.theme.AppSpacing

@Composable
fun MapPanelSectionTitle(text: String, action: @Composable () -> Unit = {}) {
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .padding(start = AppSpacing.xl, end = AppSpacing.sm)
                .heightIn(min = 40.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.titleSmallEmphasized,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f),
        )
        action()
    }
}

@Composable
fun MapPanelItems(content: LazyListScope.() -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding =
            PaddingValues(start = AppSpacing.lg, end = AppSpacing.lg, bottom = AppSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
        content = content,
    )
}

@Composable
fun mapPanelItemColors(): ListItemColors =
    AppDefaults.listItemColors(MaterialTheme.colorScheme.surfaceContainerHighest)

@Composable
fun MapPanelSavedItem(
    icon: ImageVector,
    name: String,
    supportingText: String?,
    index: Int,
    count: Int,
    onClick: () -> Unit,
    onRename: (String) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var renaming by rememberSaveable { mutableStateOf(false) }
    SegmentedListItem(
        onClick = onClick,
        shapes = ListItemDefaults.segmentedShapes(index, count),
        modifier = modifier,
        leadingContent = { ShapeBadge(icon) },
        supportingContent = supportingText?.let { { Text(it) } },
        trailingContent = {
            MoreActionsButton(
                listOf(
                    MenuAction(stringResource(R.string.rename), Icons.Rounded.Edit) {
                        renaming = true
                    }
                ),
                listOf(
                    MenuAction(
                        stringResource(R.string.delete),
                        Icons.Rounded.DeleteOutline,
                        destructive = true,
                        onClick = onDelete,
                    )
                ),
            )
        },
        colors = mapPanelItemColors(),
    ) {
        Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    if (renaming) {
        RenameDialog(
            initialName = name,
            onConfirm = {
                renaming = false
                onRename(it)
            },
            onDismiss = { renaming = false },
        )
    }
}
