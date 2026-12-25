package io.github.amahteru.locationspoofer.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ShapeBadge(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    shape: RoundedPolygon = MaterialShapes.Cookie7Sided,
    containerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
) {
    val motionScheme = MaterialTheme.motionScheme
    val color = animateColorAsState(containerColor, motionScheme.defaultEffectsSpec())
    Box(
        modifier = modifier.size(size).morphingBackground(shape) { color.value },
        contentAlignment = Alignment.Center,
    ) {
        Crossfade(icon, animationSpec = motionScheme.defaultEffectsSpec()) {
            Icon(
                it,
                contentDescription = null,
                tint = contentColorFor(containerColor),
                modifier = Modifier.size(size / 2),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Modifier.morphingBackground(shape: RoundedPolygon, color: () -> Color): Modifier {
    var from by remember { mutableStateOf(shape) }
    val progress = remember { Animatable(0f) }
    val motionSpec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    LaunchedEffect(shape) {
        if (shape != from) {
            progress.animateTo(1f, motionSpec)
            from = shape
            progress.snapTo(0f)
        }
    }
    val morph = remember(from, shape) { Morph(from, shape) }
    return drawWithCache {
        val path = morph.toPath(progress.value)
        path.transform(Matrix().apply { scale(size.width, size.height) })
        path.translate(size.center - path.getBounds().center)
        onDrawBehind { drawPath(path, color()) }
    }
}
