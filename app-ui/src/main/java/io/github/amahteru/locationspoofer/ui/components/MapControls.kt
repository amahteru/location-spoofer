package io.github.amahteru.locationspoofer.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.IntOffset
import io.github.amahteru.locationspoofer.ui.theme.AppSpacing
import kotlin.math.roundToInt

@Composable
fun MapControlGroupItem(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    IconButton(onClick = onClick, shapes = IconButtonDefaults.shapes()) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription
        )
    }
}

@Composable
fun BoxScope.MapControlToolbar(
    anchorTop: Float,
    containerBottom: Float,
    fabIcon: ImageVector,
    fabContentDescription: String,
    onFabClick: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    VerticalFloatingToolbar(
        expanded = true,
        colors = FloatingToolbarDefaults.standardFloatingToolbarColors(toolbarContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        floatingActionButton = {
            FloatingToolbarDefaults.StandardFloatingActionButton(onClick = onFabClick) {
                Icon(fabIcon, contentDescription = fabContentDescription)
            }
        },
        floatingActionButtonPosition = FloatingToolbarVerticalFabPosition.Bottom,
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(end = AppSpacing.lg, bottom = AppSpacing.lg)
            .offset { IntOffset(0, (anchorTop - containerBottom).roundToInt()) },
        content = content
    )
}
