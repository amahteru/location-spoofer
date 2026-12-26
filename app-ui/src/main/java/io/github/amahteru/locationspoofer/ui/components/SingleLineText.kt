package io.github.amahteru.locationspoofer.ui.components

import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit

@Composable
fun SingleLineText(
    text: String,
    style: TextStyle,
    minFontSize: TextUnit,
    color: Color = Color.Unspecified,
) {
    Text(
        text,
        modifier = Modifier.fixedHeight(style.lineHeight),
        style = style,
        color = color,
        autoSize = TextAutoSize.StepBased(minFontSize = minFontSize, maxFontSize = style.fontSize),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

private fun Modifier.fixedHeight(height: TextUnit) = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val heightPx = height.roundToPx()
    layout(placeable.width, heightPx) { placeable.place(0, (heightPx - placeable.height) / 2) }
}
