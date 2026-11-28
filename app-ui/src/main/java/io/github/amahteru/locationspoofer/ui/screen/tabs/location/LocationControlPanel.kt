package io.github.amahteru.locationspoofer.ui.screen.tabs.location

import io.github.amahteru.locationspoofer.ui.theme.AppMotion
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.data.model.AppState
import io.github.amahteru.locationspoofer.data.model.SavedLocation
import io.github.amahteru.locationspoofer.ui.screen.ActionButtons
import io.github.amahteru.locationspoofer.ui.screen.CoordinateInputCard
import kotlin.math.roundToInt
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import io.github.amahteru.locationspoofer.ui.theme.AppElevation
import io.github.amahteru.locationspoofer.ui.theme.AppSpacing

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocationControlPanel(
    uiState: AppState,
    panelState: LocationPanelState,
    onPanelStateChange: (LocationPanelState) -> Unit,
    bottomBarHeight: Dp,
    onSaveClick: () -> Unit,
    onCustomClick: () -> Unit,
    onStartFixedSpoofing: () -> Unit,
    onStopSpoofing: () -> Unit,
    onSelectSavedLocation: (SavedLocation) -> Unit,
    onRenameSavedLocation: (SavedLocation) -> Unit,
    onDeleteSavedLocation: (SavedLocation) -> Unit,
    onClearPinnedLocation: () -> Unit,
    modifier: Modifier = Modifier,
    searchBar: @Composable (Modifier) -> Unit
) {
    var dragAccumulator by remember { mutableFloatStateOf(0f) }

    val dragGestureModifier = Modifier.pointerInput(panelState) {
        detectVerticalDragGestures(
            onDragStart = { dragAccumulator = 0f },
            onVerticalDrag = { _, dragAmount ->
                dragAccumulator += dragAmount
            },
            onDragEnd = {
                if (dragAccumulator > 28f) {
                    when (panelState) {
                        LocationPanelState.EXPANDED -> onPanelStateChange(LocationPanelState.DEFAULT)
                        LocationPanelState.DEFAULT -> onPanelStateChange(LocationPanelState.COLLAPSED)
                        LocationPanelState.COLLAPSED -> {}
                    }
                } else if (dragAccumulator < -28f) {
                    when (panelState) {
                        LocationPanelState.COLLAPSED -> onPanelStateChange(LocationPanelState.DEFAULT)
                        LocationPanelState.DEFAULT -> onPanelStateChange(LocationPanelState.EXPANDED)
                        LocationPanelState.EXPANDED -> {}
                    }
                }
                dragAccumulator = 0f
            },
            onDragCancel = { dragAccumulator = 0f }
        )
    }

    val drawerProgress by animateFloatAsState(
        targetValue = when (panelState) {
            LocationPanelState.EXPANDED -> 0f
            LocationPanelState.DEFAULT -> 1f
            LocationPanelState.COLLAPSED -> 2f
        },
        animationSpec = AppMotion.defaultSpatialSpec(),
        label = "drawer_progress"
    )

    Layout(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.lg)
            .padding(bottom = (bottomBarHeight + AppSpacing.sm).coerceAtLeast(0.dp)),
        content = {
            val handleDescription = stringResource(
                if (panelState == LocationPanelState.EXPANDED) R.string.collapse else R.string.expand
            )
            Box(
                modifier = Modifier
                    .width(96.dp)
                    .clip(CircleShape)
                    .then(dragGestureModifier)
                    .semantics { contentDescription = handleDescription }
                    .clickable(role = Role.Button) {
                        val next = when (panelState) {
                            LocationPanelState.COLLAPSED -> LocationPanelState.DEFAULT
                            LocationPanelState.DEFAULT -> LocationPanelState.EXPANDED
                            LocationPanelState.EXPANDED -> LocationPanelState.DEFAULT
                        }
                        onPanelStateChange(next)
                    },
                contentAlignment = Alignment.Center
            ) {
                BottomSheetDefaults.DragHandle()
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = AppSpacing.xs)
                    .then(dragGestureModifier),
                verticalAlignment = Alignment.CenterVertically
            ) {
                searchBar(
                    Modifier
                        .weight(1f)
                        .height(56.dp)
                )

                AnimatedVisibility(
                    visible = panelState == LocationPanelState.COLLAPSED,
                    enter = expandHorizontally(AppMotion.defaultSpatialSpec()) + fadeIn(AppMotion.defaultEffectsSpec()),
                    exit = shrinkHorizontally(AppMotion.fastSpatialSpec()) + fadeOut(AppMotion.fastEffectsSpec())
                ) {
                    val spoofing = uiState.isSpoofingActive
                    val containerColor by animateColorAsState(
                        if (spoofing) MaterialTheme.colorScheme.errorContainer else FloatingActionButtonDefaults.containerColor,
                        AppMotion.defaultEffectsSpec()
                    )
                    val contentColor by animateColorAsState(
                        if (spoofing) MaterialTheme.colorScheme.onErrorContainer else contentColorFor(FloatingActionButtonDefaults.containerColor),
                        AppMotion.defaultEffectsSpec()
                    )
                    ExtendedFloatingActionButton(
                        onClick = {
                            if (spoofing) onStopSpoofing() else if (!uiState.isSavingConfig) onStartFixedSpoofing()
                        },
                        icon = {
                            if (spoofing) {
                                Icon(Icons.Rounded.StopCircle, contentDescription = null)
                            } else if (uiState.isSavingConfig) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(24.dp),
                                    color = LocalContentColor.current,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                            }
                        },
                        text = {
                            Text(stringResource(if (spoofing) R.string.stop_simulation else R.string.fixed_simulation))
                        },
                        containerColor = containerColor,
                        contentColor = contentColor,
                        modifier = Modifier
                            .padding(start = AppSpacing.sm)
                            .animateContentSize(AppMotion.defaultSpatialSpec())
                    )
                }
            }

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(dragGestureModifier),
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shadowElevation = AppElevation.floating
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = AppSpacing.lg)
                ) {
                    CoordinateInputCard(
                        uiState = uiState,
                        onSaveClick = onSaveClick,
                        onCustomClick = onCustomClick,
                        onRemoveSavedLocation = onDeleteSavedLocation,
                        onClearPinnedLocation = onClearPinnedLocation
                    )

                    Spacer(Modifier.height(AppSpacing.md))

                    Box(modifier = Modifier.padding(horizontal = AppSpacing.lg)) {
                        ActionButtons(
                            uiState = uiState,
                            onStartFixedSpoofing = onStartFixedSpoofing,
                            onStopSpoofing = onStopSpoofing
                        )
                    }
                }
            }

            SavedLocationsCard(
                savedLocations = uiState.savedLocations,
                panelState = panelState,
                onSelect = onSelectSavedLocation,
                onRename = onRenameSavedLocation,
                onDelete = onDeleteSavedLocation,
                onToggleExpand = {
                    val next = if (panelState == LocationPanelState.EXPANDED) {
                        LocationPanelState.DEFAULT
                    } else {
                        LocationPanelState.EXPANDED
                    }
                    onPanelStateChange(next)
                },
                dragGestureModifier = dragGestureModifier
            )
        }
    ) { measurables, constraints ->
        val gap = AppSpacing.sm.roundToPx()
        val placeables = measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
        val defaultOffset = placeables[3].height + gap
        val collapsedOffset = defaultOffset + placeables[2].height + gap
        val offsetY = if (drawerProgress <= 1f) {
            defaultOffset * drawerProgress
        } else {
            defaultOffset + (collapsedOffset - defaultOffset) * (drawerProgress - 1f)
        }.roundToInt()

        layout(constraints.maxWidth, placeables.sumOf { it.height } + gap * (placeables.size - 2)) {
            var y = offsetY
            placeables.forEachIndexed { index, placeable ->
                placeable.place((constraints.maxWidth - placeable.width) / 2, y)
                y += placeable.height + if (index > 0) gap else 0
            }
        }
    }
}
