package io.github.amahteru.locationspoofer.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private val ActionHeight = 64.dp
private val IconActionWidth = 60.dp
private val OuterCorner = ActionHeight / 2
private val InnerCorner = 12.dp
private val PressedShape = RoundedCornerShape(InnerCorner)

enum class MapSheetActionPosition(start: Dp, end: Dp) {
    Only(OuterCorner, OuterCorner),
    First(OuterCorner, InnerCorner),
    Middle(InnerCorner, InnerCorner),
    Last(InnerCorner, OuterCorner);

    internal val shape =
        RoundedCornerShape(topStart = start, topEnd = end, bottomEnd = end, bottomStart = start)
}

@Composable
fun MapSheetButton(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    position: MapSheetActionPosition,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    colors: ButtonColors = ButtonDefaults.buttonColors(),
) {
    Button(
        onClick = onClick,
        shapes = ButtonShapes(shape = position.shape, pressedShape = PressedShape),
        enabled = enabled,
        colors = colors,
        contentPadding = PaddingValues(horizontal = 16.dp),
        modifier = modifier.heightIn(ActionHeight),
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(24.dp),
                color = LocalContentColor.current,
                strokeWidth = 2.dp,
            )
        } else {
            Icon(icon, contentDescription = null, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text,
            style = MaterialTheme.typography.titleMediumEmphasized,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun MapSheetIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    position: MapSheetActionPosition,
    enabled: Boolean = true,
) {
    FilledTonalIconButton(
        onClick = onClick,
        shapes = IconButtonShapes(shape = position.shape, pressedShape = PressedShape),
        enabled = enabled,
        modifier = Modifier.size(IconActionWidth, ActionHeight),
    ) {
        Icon(icon, contentDescription = contentDescription)
    }
}

@Composable
fun MapSheetIconToggleButton(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    icon: ImageVector,
    contentDescription: String,
    position: MapSheetActionPosition,
) {
    FilledTonalIconToggleButton(
        checked = checked,
        onCheckedChange = onCheckedChange,
        shapes =
            IconToggleButtonShapes(
                shape = position.shape,
                pressedShape = PressedShape,
                checkedShape = position.shape,
            ),
        modifier = Modifier.size(IconActionWidth, ActionHeight),
    ) {
        Icon(icon, contentDescription = contentDescription)
    }
}
