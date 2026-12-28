package io.github.amahteru.locationspoofer.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.amahteru.locationspoofer.ui.R

@Composable
fun SecretTextField(
    state: TextFieldState,
    label: String,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    var revealed by remember(label) { mutableStateOf(false) }

    OutlinedSecureTextField(
        state = state,
        label = { Text(label) },
        placeholder = { Text(placeholder) },
        textObfuscationMode =
            if (revealed) TextObfuscationMode.Visible else TextObfuscationMode.RevealLastTyped,
        trailingIcon = {
            Row {
                if (state.text.isNotEmpty()) ClearTextButton { state.clearText() }
                AppIconButton(
                    icon = if (revealed) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    contentDescription =
                        stringResource(
                            if (revealed) R.string.hide_secret else R.string.show_secret
                        ),
                    onClick = { revealed = !revealed },
                )
            }
        },
        modifier = modifier.fillMaxWidth(),
    )
}

fun TextFieldState.isChangedFrom(saved: String) = text.trim().toString() != saved
