package io.github.amahteru.locationspoofer.ui.components

import androidx.compose.animation.*
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

private val PinSize = 32.dp

@Composable
fun BoxScope.MapCenterPin(
    icon: ImageVector?,
    tint: @Composable (ImageVector) -> Color = { MaterialTheme.colorScheme.primary },
) {
    Crossfade(
        icon,
        modifier = Modifier.align(Alignment.Center),
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
    ) {
        if (it != null) {
            Icon(
                it,
                contentDescription = null,
                tint = tint(it),
                modifier = Modifier.padding(bottom = PinSize * 5 / 6).size(PinSize),
            )
        }
    }
}
