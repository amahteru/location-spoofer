package io.github.amahteru.locationspoofer.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ImportExport
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.amahteru.locationspoofer.data.model.ImportExportCounts
import io.github.amahteru.locationspoofer.data.model.ImportExportSelection
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.theme.AppDefaults
import io.github.amahteru.locationspoofer.ui.theme.AppSpacing

@Composable
fun ImportExportSelectionDialog(
    isExport: Boolean,
    counts: ImportExportCounts,
    onConfirm: (ImportExportSelection) -> Unit,
    onDismiss: () -> Unit,
) {
    var selection by remember { mutableStateOf(ImportExportSelection()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.ImportExport, contentDescription = null) },
        title = {
            Text(
                stringResource(
                    if (isExport) R.string.export_select_title else R.string.import_select_title
                )
            )
        },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
            ) {
                SelectionRow(
                    label = stringResource(R.string.category_collected_data),
                    count = counts.locations,
                    checked = selection.locations,
                    onCheckedChange = { selection = selection.copy(locations = it) },
                )
                SelectionRow(
                    label = stringResource(R.string.category_saved_locations),
                    count = counts.savedLocations,
                    checked = selection.savedLocations,
                    onCheckedChange = { selection = selection.copy(savedLocations = it) },
                )
                SelectionRow(
                    label = stringResource(R.string.category_saved_routes),
                    count = counts.savedRoutes,
                    checked = selection.savedRoutes,
                    onCheckedChange = { selection = selection.copy(savedRoutes = it) },
                )
                SelectionRow(
                    label = stringResource(R.string.category_app_settings),
                    count = counts.settings,
                    showCount = false,
                    checked = selection.settings,
                    onCheckedChange = { selection = selection.copy(settings = it) },
                )
                SelectionRow(
                    label = stringResource(R.string.category_api_keys),
                    count = counts.apiKeys,
                    checked = selection.apiKeys,
                    onCheckedChange = { selection = selection.copy(apiKeys = it) },
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(selection) }, enabled = selection.hasAny) {
                Text(
                    stringResource(if (isExport) R.string.export_action else R.string.import_action)
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}

@Composable
private fun SelectionRow(
    label: String,
    count: Int,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    showCount: Boolean = true,
) {
    val enabled = count > 0
    ListItem(
        checked = checked && enabled,
        onCheckedChange = onCheckedChange,
        enabled = enabled,
        leadingContent = {
            Checkbox(checked = checked && enabled, onCheckedChange = null, enabled = enabled)
        },
        supportingContent =
            if (enabled) null
            else {
                { Text(stringResource(R.string.category_empty)) }
            },
        colors = AppDefaults.listItemColors(),
    ) {
        Text(
            if (showCount && enabled) stringResource(R.string.category_with_count, label, count)
            else label
        )
    }
}
