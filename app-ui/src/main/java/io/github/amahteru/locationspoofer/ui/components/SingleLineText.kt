package io.github.amahteru.locationspoofer.ui.components

import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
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
        style = style,
        color = color,
        autoSize =
            TextAutoSize.StepBased(minFontSize = minFontSize, maxFontSize = style.fontSize),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}
