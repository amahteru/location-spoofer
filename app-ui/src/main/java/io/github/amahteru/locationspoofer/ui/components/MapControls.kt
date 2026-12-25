package io.github.amahteru.locationspoofer.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.theme.AppDefaults

@Composable
fun MapControlToolbar(
    onLocateClick: () -> Unit,
    extraVisible: Boolean = true,
    extraContent: @Composable (ColumnScope.() -> Unit)? = null,
) {
    VerticalFloatingToolbar(
        expanded = extraVisible,
        leadingContent = extraContent,
        contentPadding = AppDefaults.MapToolbarPadding,
        modifier =
            Modifier.padding(
                    end = FloatingToolbarDefaults.ScreenOffset,
                    bottom = FloatingToolbarDefaults.ScreenOffset,
                )
                .width(AppDefaults.MapControlSize),
    ) {
        AppIconButton(
            icon = Icons.Rounded.MyLocation,
            contentDescription = stringResource(R.string.current_location),
            onClick = onLocateClick,
        )
    }
}
