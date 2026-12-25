package io.github.amahteru.locationspoofer.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.East
import androidx.compose.material.icons.rounded.EditLocationAlt
import androidx.compose.material.icons.rounded.North
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.AppTextButton
import io.github.amahteru.locationspoofer.ui.theme.AppSpacing

@Composable
fun CustomCoordinateDialog(
    initialLat: String,
    initialLng: String,
    onDismiss: () -> Unit,
    onConfirm: (Double, Double) -> Unit,
) {
    var lat by remember { mutableStateOf(initialLat) }
    var lng by remember { mutableStateOf(initialLng) }
    val latError = lat.isNotEmpty() && !lat.isValidLatitude()
    val lngError = lng.isNotEmpty() && !lng.isValidLongitude()

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.imePadding(),
        icon = { Icon(Icons.Rounded.EditLocationAlt, contentDescription = null) },
        title = { Text(stringResource(R.string.custom_coordinate_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
                OutlinedTextField(
                    value = lng,
                    onValueChange = { lng = it },
                    label = { Text(stringResource(R.string.longitude)) },
                    placeholder = { Text(stringResource(R.string.longitude_hint)) },
                    leadingIcon = { Icon(Icons.Rounded.East, contentDescription = null) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    isError = lngError,
                    supportingText =
                        if (lngError) {
                            { Text(stringResource(R.string.longitude_range_error)) }
                        } else {
                            null
                        },
                )
                OutlinedTextField(
                    value = lat,
                    onValueChange = { lat = it },
                    label = { Text(stringResource(R.string.latitude)) },
                    placeholder = { Text(stringResource(R.string.latitude_hint)) },
                    leadingIcon = { Icon(Icons.Rounded.North, contentDescription = null) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    isError = latError,
                    supportingText =
                        if (latError) {
                            { Text(stringResource(R.string.latitude_range_error)) }
                        } else {
                            null
                        },
                )
            }
        },
        confirmButton = {
            AppTextButton(
                text = stringResource(R.string.confirm),
                onClick = { onConfirm(lat.toDouble(), lng.toDouble()) },
                enabled = lat.isValidLatitude() && lng.isValidLongitude(),
            )
        },
        dismissButton = {
            AppTextButton(stringResource(R.string.cancel), onDismiss)
        },
    )
}

internal fun String.isValidLatitude(): Boolean =
    trim().toDoubleOrNull()?.let { it in -90.0..90.0 } == true

internal fun String.isValidLongitude(): Boolean =
    trim().toDoubleOrNull()?.let { it in -180.0..180.0 } == true
