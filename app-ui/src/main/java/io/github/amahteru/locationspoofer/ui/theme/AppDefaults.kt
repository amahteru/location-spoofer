package io.github.amahteru.locationspoofer.ui.theme

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

object AppDefaults {
    val MapControlSize = 56.dp
    val MapToolbarPadding = PaddingValues(AppSpacing.xs)

    val mapFabContainerColor: Color
        @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.surfaceContainerHigh

    val mapFabContentColor: Color
        @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.primary

    // 开关、勾选框自己已经表示了状态，整行不再换成选中的颜色。
    @Composable
    fun listItemColors(
        containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh
    ): ListItemColors {
        val colors =
            ListItemDefaults.segmentedColors(
                containerColor = containerColor,
                disabledContainerColor = containerColor,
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
