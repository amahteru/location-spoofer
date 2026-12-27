package io.github.amahteru.locationspoofer.ui.screen

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import io.github.amahteru.locationspoofer.data.db.CollectionRouteRecord
import io.github.amahteru.locationspoofer.data.model.AppState
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.AppTextButton
import io.github.amahteru.locationspoofer.ui.components.ClearTextButton
import io.github.amahteru.locationspoofer.ui.theme.AppSpacing
import io.github.amahteru.locationspoofer.utils.CoordinateUtils
import io.github.amahteru.locationspoofer.viewmodel.*

@Composable
fun CollectionInfoDialogHost(viewModel: MainViewModel, uiState: AppState) {
    val route = uiState.pendingCollectionRoute
    if (route != null) {
        CollectionRouteInfoDialog(
            route,
            uiState.isSavingCollectionInfo,
            onDismiss = viewModel::skipCollectionRouteInfo,
            onSave = { name, remark -> viewModel.saveCollectionRouteInfo(route.id, name, remark) },
        )
        return
    }
    val record = uiState.pendingCollectionLocations.firstOrNull() ?: return
    val remaining = uiState.pendingCollectionLocations.size
    CollectionDetailsDialog(
        key = "location-${record.id}",
        icon = Icons.Rounded.Place,
        title = stringResource(R.string.collection_info_title),
        nameLabel = stringResource(R.string.collection_location_name),
        namePlaceholder = stringResource(R.string.set_place_name_hint),
        initialName = record.placeName,
        initialRemark = record.remark,
        saving = uiState.isSavingCollectionInfo,
        nameRequired = false,
        dismissLabel = stringResource(R.string.collection_info_skip),
        onDismiss = viewModel::skipCollectionInfo,
        onSave = { name, remark -> viewModel.saveCollectionInfo(record.id, name, remark) },
    ) {
        if (remaining > 1) Text(stringResource(R.string.collection_info_remaining, remaining))
        Text(
            CoordinateUtils.displayText(record.lat, record.lng),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun CollectionRouteInfoDialog(
    route: CollectionRouteRecord,
    saving: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
    editing: Boolean = false,
) {
    CollectionDetailsDialog(
        key = "route-${route.id}",
        icon = Icons.Rounded.Route,
        title = stringResource(R.string.collection_route_details),
        nameLabel = stringResource(R.string.route_name),
        namePlaceholder = null,
        initialName = route.name,
        initialRemark = route.remark,
        saving = saving,
        nameRequired = true,
        dismissLabel =
            stringResource(if (editing) R.string.cancel else R.string.collection_info_skip),
        onDismiss = onDismiss,
        onSave = onSave,
    )
}

@Composable
private fun CollectionDetailsDialog(
    key: String,
    icon: ImageVector,
    title: String,
    nameLabel: String,
    namePlaceholder: String?,
    initialName: String,
    initialRemark: String,
    saving: Boolean,
    nameRequired: Boolean,
    dismissLabel: String,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
    details: @Composable ColumnScope.() -> Unit = {},
) {
    var name by rememberSaveable(key) { mutableStateOf(initialName) }
    var remark by rememberSaveable(key) { mutableStateOf(initialRemark) }

    AlertDialog(
        modifier = Modifier.imePadding(),
        onDismissRequest = { if (!saving) onDismiss() },
        icon = { Icon(icon, contentDescription = null) },
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
            ) {
                details()
                InfoField(name, { name = it }, nameLabel, icon, namePlaceholder, !saving)
                RemarkField(remark, { remark = it }, !saving)
            }
        },
        dismissButton = {
            AppTextButton(dismissLabel, onDismiss, enabled = !saving)
        },
        confirmButton = {
            AppTextButton(
                text =
                    stringResource(if (saving) R.string.collection_info_saving else R.string.save),
                enabled = !saving && (!nameRequired || name.isNotBlank()),
                onClick = { onSave(name, remark) },
            )
        },
    )
}

@Composable
internal fun RemarkField(
    value: String,
    onValueChange: (String) -> Unit,
    enabled: Boolean = true,
) {
    InfoField(
        value = value,
        onValueChange = onValueChange,
        label = stringResource(R.string.remark_note),
        icon = Icons.AutoMirrored.Rounded.Notes,
        placeholder = stringResource(R.string.add_remark_hint),
        enabled = enabled,
        maxLines = 3,
    )
}

@Composable
internal fun InfoField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    icon: ImageVector,
    placeholder: String? = null,
    enabled: Boolean = true,
    maxLines: Int = 1,
    error: String? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = placeholder?.let { { Text(it) } },
        leadingIcon = { Icon(icon, contentDescription = null) },
        trailingIcon =
            if (enabled && value.isNotEmpty()) {
                { ClearTextButton { onValueChange("") } }
            } else null,
        singleLine = maxLines == 1,
        maxLines = maxLines,
        enabled = enabled,
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        keyboardOptions = keyboardOptions,
        modifier = Modifier.fillMaxWidth(),
    )
}
