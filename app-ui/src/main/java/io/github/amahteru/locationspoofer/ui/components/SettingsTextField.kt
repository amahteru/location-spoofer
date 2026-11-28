package io.github.amahteru.locationspoofer.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import io.github.amahteru.locationspoofer.ui.R

@Composable
fun SettingsTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    visualTransformation: VisualTransformation = VisualTransformation.None
) {
    val isSecret = visualTransformation is PasswordVisualTransformation
    var revealed by remember(label) { mutableStateOf(false) }

    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        placeholder = { Text(placeholder) },
        singleLine = true,
        visualTransformation = if (isSecret && revealed) VisualTransformation.None else visualTransformation,
        trailingIcon = if (isSecret || value.isNotEmpty()) {
            {
                Row {
                    if (value.isNotEmpty()) {
                        IconButton(onClick = { onValueChange("") }, shapes = IconButtonDefaults.shapes()) {
                            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.clear_text))
                        }
                    }
                    if (isSecret) {
                        IconButton(onClick = { revealed = !revealed }, shapes = IconButtonDefaults.shapes()) {
                            Icon(
                                imageVector = if (revealed) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = stringResource(if (revealed) R.string.hide_secret else R.string.show_secret)
                            )
                        }
                    }
                }
            }
        } else null,
        modifier = modifier.fillMaxWidth()
    )
}
