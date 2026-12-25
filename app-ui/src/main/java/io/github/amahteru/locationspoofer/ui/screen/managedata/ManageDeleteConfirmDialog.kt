package io.github.amahteru.locationspoofer.ui.screen.managedata

import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.AppTextButton

@Composable
fun ManageDeleteConfirmDialog(
    message: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    title: String = stringResource(R.string.delete),
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = title) },
        text = { Text(text = message) },
        confirmButton = {
            AppTextButton(
                text = stringResource(R.string.delete),
                onClick = onConfirm,
                destructive = true,
            )
        },
        dismissButton = {
            AppTextButton(stringResource(R.string.cancel), onDismiss)
        },
    )
}
