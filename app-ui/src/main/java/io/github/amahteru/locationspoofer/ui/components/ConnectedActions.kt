package io.github.amahteru.locationspoofer.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.theme.AppMotion
import io.github.amahteru.locationspoofer.ui.theme.AppSpacing

private val ActionHeight = 56.dp
private val IconActionWidth = 48.dp

enum class ConnectedPosition {
    Only,
    First,
    Middle,
    Last;

    internal val shapes: ToggleButtonShapes
        @Composable
        get() =
            when (this) {
                Only -> ToggleButtonDefaults.shapesFor(ActionHeight)
                First -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                Middle -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                Last -> ButtonGroupDefaults.connectedTrailingButtonShapes()
            }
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
        shapes = position.shapes.run { ButtonShapes(shape, pressedShape) },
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
                    style = ButtonDefaults.textStyleFor(ActionHeight),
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
        shapes = position.shapes.run { IconButtonShapes(shape, pressedShape) },
        enabled = enabled,
        modifier = Modifier.size(IconActionWidth, ActionHeight),
    ) {
        Crossfade(icon, animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec()) {
            Icon(it, contentDescription = contentDescription)
        }
    }
}

@Composable
fun ConnectedIconToggleButton(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    icon: ImageVector,
    contentDescription: String,
    position: ConnectedPosition,
    modifier: Modifier = Modifier,
) {
    FilledTonalIconToggleButton(
        checked = checked,
        onCheckedChange = onCheckedChange,
        shapes = position.shapes.run { IconToggleButtonShapes(shape, pressedShape, checkedShape) },
        colors =
            IconButtonDefaults.filledTonalIconToggleButtonColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                checkedContainerColor = MaterialTheme.colorScheme.primary,
                checkedContentColor = MaterialTheme.colorScheme.onPrimary,
            ),
        modifier = modifier.size(IconActionWidth, ActionHeight),
    ) {
        Crossfade(icon, animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec()) {
            Icon(it, contentDescription = contentDescription)
        }
    }
}

@Composable
fun MapPanelListToggle(state: MapPanelState, icon: ImageVector, contentDescription: String) {
    val stateText =
        stringResource(if (state.isExpanded) R.string.list_expanded else R.string.list_collapsed)
    ConnectedIconToggleButton(
        checked = state.isExpanded,
        onCheckedChange = { if (it) state.expand() else state.collapse() },
        icon = icon,
        contentDescription = contentDescription,
        position = ConnectedPosition.Last,
        modifier = Modifier.semantics { stateDescription = stateText },
    )
}
