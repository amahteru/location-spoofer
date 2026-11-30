package io.github.amahteru.locationspoofer.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.github.amahteru.locationspoofer.ui.theme.AppSpacing
import kotlin.math.roundToInt

@Composable
fun MapControlGroupItem(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    IconButton(onClick = onClick) {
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
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(end = FloatingToolbarDefaults.ScreenOffset, bottom = FloatingToolbarDefaults.ScreenOffset)
            .offset { IntOffset(0, (anchorTop - containerBottom).roundToInt()) }
    ) {
        VerticalFloatingToolbar(
            expanded = true,
            colors = FloatingToolbarDefaults.standardFloatingToolbarColors(toolbarContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
            contentPadding = PaddingValues(AppSpacing.xs),
            modifier = Modifier.width(56.dp),
            content = content
        )
        FloatingActionButton(onClick = onFabClick) {
            Icon(fabIcon, contentDescription = fabContentDescription)
        }
    }
}
