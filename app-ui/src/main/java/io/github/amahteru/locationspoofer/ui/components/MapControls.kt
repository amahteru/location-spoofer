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
fun MapControlButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    SmallFloatingActionButton(
        onClick = onClick,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.primary,
        elevation = FloatingActionButtonDefaults.loweredElevation()
    ) {
        Icon(icon, contentDescription = contentDescription)
    }
}

@Composable
fun MapControlGroup(
    content: @Composable ColumnScope.() -> Unit
) {
    VerticalFloatingToolbar(
        expanded = true,
        content = content
    )
}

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
fun BoxScope.MapControlColumn(
    anchorTop: Float,
    containerBottom: Float,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(end = AppSpacing.lg, bottom = AppSpacing.lg)
            .offset { IntOffset(0, (anchorTop - containerBottom).roundToInt()) },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
        content = content
    )
}
