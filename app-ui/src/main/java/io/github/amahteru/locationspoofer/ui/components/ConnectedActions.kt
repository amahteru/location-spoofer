package io.github.amahteru.locationspoofer.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.amahteru.locationspoofer.ui.theme.AppMotion
import io.github.amahteru.locationspoofer.ui.theme.AppSpacing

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

private data class ActionLabel(val text: String, val icon: ImageVector?)

@Composable
fun ConnectedActions(content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        content = content,
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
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
    val colorSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Color>()
    val containerColor by
        animateColorAsState(
            if (enabled) colors.containerColor else colors.disabledContainerColor,
            colorSpec,
        )
    val contentColor by
        animateColorAsState(
            if (enabled) colors.contentColor else colors.disabledContentColor,
            colorSpec,
        )
    Button(
        onClick = onClick,
        shapes = ButtonShapes(shape = position.shape, pressedShape = PressedShape),
        enabled = enabled,
        colors = ButtonColors(containerColor, contentColor, containerColor, contentColor),
        contentPadding = PaddingValues(horizontal = AppSpacing.md),
        modifier = modifier.heightIn(ActionHeight),
    ) {
        AnimatedContent(
            targetState = ActionLabel(text, icon.takeUnless { loading }),
            transitionSpec = AppMotion.crossfade(),
            contentKey = { it.icon },
            contentAlignment = Alignment.Center,
        ) { label ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (label.icon == null) {
                    LoadingIndicator(Modifier.size(24.dp), color = LocalContentColor.current)
                } else {
                    Icon(label.icon, contentDescription = null, modifier = Modifier.size(24.dp))
                }
                Spacer(Modifier.width(AppSpacing.sm))
                SingleLineText(
                    label.text,
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    minFontSize = MaterialTheme.typography.labelMedium.fontSize,
                )
            }
        }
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
        Crossfade(icon, animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec()) {
            Icon(it, contentDescription = contentDescription)
        }
    }
}
