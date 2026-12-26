package io.github.amahteru.locationspoofer.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager

@Composable
fun AppSearchField(
    state: TextFieldState,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    val searchBarState = rememberSearchBarState()
    SearchBarDefaults.InputField(
        textFieldState = state,
        searchBarState = searchBarState,
        onSearch = { focusManager.clearFocus() },
        modifier = modifier.fillMaxWidth(),
        placeholder = { Text(placeholder, maxLines = 1) },
        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
        trailingIcon =
            if (state.text.isNotEmpty()) {
                { ClearTextButton { state.clearText() } }
            } else {
                null
            },
        colors = SearchBarDefaults.containedColors(searchBarState).inputFieldColors,
    )
}
