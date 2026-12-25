package io.github.amahteru.locationspoofer.ui.theme

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.CardColors
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingToolbarColors
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.ListItemColors
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

object AppDefaults {
    val MapControlSize = 56.dp
    val MapToolbarPadding = PaddingValues(AppSpacing.xs)

    // 等上层内容淡入盖住后再淡出，两层相同的部分不会变暗。
    val CoveredFadeOut = fadeOut(tween(durationMillis = 150, delayMillis = 150))

    val mapPanelShape: Shape
        @Composable @ReadOnlyComposable get() = MaterialTheme.shapes.extraLarge

    val menuShape: Shape
        @Composable @ReadOnlyComposable get() = MaterialTheme.shapes.large

    val mapFabContainerColor: Color
        @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.surfaceContainerHigh

    val mapFabContentColor: Color
        @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.primary

    @Composable
    fun cardColors(): CardColors =
        CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)

    @Composable
    fun sheetCardColors(): CardColors =
        CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)

    @Composable
    fun listItemColors(): ListItemColors {
        val colors =
            ListItemDefaults.colors(
                containerColor = Color.Transparent,
                disabledContainerColor = Color.Transparent,
            )
        return colors.copy(
            selectedContainerColor = colors.containerColor,
            selectedContentColor = colors.contentColor,
            selectedLeadingContentColor = colors.leadingContentColor,
            selectedTrailingContentColor = colors.trailingContentColor,
            selectedOverlineContentColor = colors.overlineContentColor,
            selectedSupportingContentColor = colors.supportingContentColor,
        )
    }

    @Composable
    fun mapPanelColors(): CardColors =
        CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)

    @Composable
    fun mapOverlayColors(): CardColors =
        CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )

    @Composable
    fun mapToolbarColors(): FloatingToolbarColors =
        FloatingToolbarDefaults.standardFloatingToolbarColors(
            toolbarContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
}
