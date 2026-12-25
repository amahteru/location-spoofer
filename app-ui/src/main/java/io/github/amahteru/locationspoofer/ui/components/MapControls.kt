package io.github.amahteru.locationspoofer.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import io.github.amahteru.locationspoofer.ui.theme.AppDefaults
import io.github.amahteru.locationspoofer.ui.theme.AppSpacing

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
    fabIcon: ImageVector,
    fabContentDescription: String,
    onFabClick: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        modifier =
            Modifier.padding(
                end = FloatingToolbarDefaults.ScreenOffset,
                bottom = FloatingToolbarDefaults.ScreenOffset,
            ),
    ) {
        VerticalFloatingToolbar(
            expanded = true,
            colors = AppDefaults.mapToolbarColors(),
            contentPadding = AppDefaults.MapToolbarPadding,
            modifier = Modifier.width(AppDefaults.MapControlSize),
            content = content,
        )
        FloatingActionButton(
            onClick = onFabClick,
            containerColor = AppDefaults.mapFabContainerColor,
            contentColor = AppDefaults.mapFabContentColor,
        ) {
            Icon(fabIcon, contentDescription = fabContentDescription)
        }
    }
}
