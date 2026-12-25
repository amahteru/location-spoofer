package io.github.amahteru.locationspoofer.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.theme.AppDefaults

@Composable
fun MapControlGroupItem(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
        )
    }
}

@Composable
fun MapControlToolbar(
    onLocateClick: () -> Unit,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    VerticalFloatingToolbar(
        expanded = true,
        contentPadding = AppDefaults.MapToolbarPadding,
        modifier =
            Modifier.padding(
                    end = FloatingToolbarDefaults.ScreenOffset,
                    bottom = FloatingToolbarDefaults.ScreenOffset,
                )
                .width(AppDefaults.MapControlSize),
    ) {
        content()
        MapControlGroupItem(
            icon = Icons.Rounded.MyLocation,
            contentDescription = stringResource(R.string.current_location),
            onClick = onLocateClick,
        )
    }
}
