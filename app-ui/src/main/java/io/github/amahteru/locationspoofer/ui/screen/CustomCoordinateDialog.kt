package io.github.amahteru.locationspoofer.ui.screen

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.East
import androidx.compose.material.icons.rounded.North
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.theme.AppSpacing

@Composable
fun CustomCoordinateDialog(
    initialLat: String,
    initialLng: String,
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit
) {
    var lat by remember { mutableStateOf(initialLat) }
    var lng by remember { mutableStateOf(initialLng) }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.imePadding(),
        title = { Text(stringResource(R.string.custom_coordinate_title)) },
        text = {
            Column {
                Text(stringResource(R.string.custom_coord_desc))
                Spacer(Modifier.height(AppSpacing.lg))
                OutlinedTextField(
                    value = lng,
                    onValueChange = { lng = it },
                    label = { Text(stringResource(R.string.longitude)) },
                    placeholder = { Text(stringResource(R.string.longitude_hint)) },
                    leadingIcon = { Icon(Icons.Rounded.East, null) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Spacer(Modifier.height(AppSpacing.sm))
                OutlinedTextField(
                    value = lat,
                    onValueChange = { lat = it },
                    label = { Text(stringResource(R.string.latitude)) },
                    placeholder = { Text(stringResource(R.string.latitude_hint)) },
                    leadingIcon = { Icon(Icons.Rounded.North, null) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(lat, lng) }) {
                Text(stringResource(R.string.confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}
