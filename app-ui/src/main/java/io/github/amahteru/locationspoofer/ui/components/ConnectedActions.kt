package io.github.amahteru.locationspoofer.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private val ActionHeight = 56.dp
private val IconActionWidth = 48.dp
private val OuterCorner = ActionHeight / 2
private val InnerCorner = 8.dp
private val PressedShape = RoundedCornerShape(InnerCorner)

enum class ConnectedPosition(start: Dp, end: Dp) {
    Only(OuterCorner, OuterCorner),
    First(OuterCorner, InnerCorner),
    Middle(InnerCorner, InnerCorner),
    Last(InnerCorner, OuterCorner);

    internal val shape =
        RoundedCornerShape(topStart = start, topEnd = end, bottomEnd = end, bottomStart = start)
}

@Composable
fun ConnectedActions(content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        content = content,
    )
}

@Composable
fun ConnectedButton(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    position: ConnectedPosition,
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
        contentPadding = PaddingValues(horizontal = 12.dp),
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
        SingleLineText(
            text,
            style = MaterialTheme.typography.titleMediumEmphasized,
            minFontSize = MaterialTheme.typography.labelMedium.fontSize,
        )
    }
}

@Composable
fun ConnectedIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    position: ConnectedPosition,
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
fun ConnectedIconToggleButton(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    icon: ImageVector,
    contentDescription: String,
    position: ConnectedPosition,
) {
    ActionToggleButton(
        checked = checked,
        onCheckedChange = onCheckedChange,
        icon = icon,
        contentDescription = contentDescription,
        shapes =
            IconToggleButtonShapes(
                shape = position.shape,
                pressedShape = PressedShape,
                checkedShape = position.shape,
            ),
        checkedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
    )
}

@Composable
fun MapPanelListToggle(state: MapPanelState, icon: ImageVector, contentDescription: String) {
    ActionToggleButton(
        checked = state.isExpanded,
        onCheckedChange = { if (it) state.expand() else state.collapse() },
        icon = icon,
        contentDescription = contentDescription,
        shapes =
            IconToggleButtonShapes(
                shape = ConnectedPosition.Last.shape,
                pressedShape = PressedShape,
                checkedShape = CircleShape,
            ),
        checkedContainerColor = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun ActionToggleButton(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    icon: ImageVector,
    contentDescription: String,
    shapes: IconToggleButtonShapes,
    checkedContainerColor: Color,
) {
    FilledTonalIconToggleButton(
        checked = checked,
        onCheckedChange = onCheckedChange,
        shapes = shapes,
        colors =
            IconButtonDefaults.filledTonalIconToggleButtonColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                checkedContainerColor = checkedContainerColor,
                checkedContentColor = contentColorFor(checkedContainerColor),
            ),
        modifier = Modifier.size(IconActionWidth, ActionHeight),
    ) {
        Icon(icon, contentDescription = contentDescription)
    }
}
