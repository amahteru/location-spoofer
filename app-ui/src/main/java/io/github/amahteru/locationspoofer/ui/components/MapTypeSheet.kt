package io.github.amahteru.locationspoofer.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.amahteru.locationspoofer.data.model.AppMapType
import io.github.amahteru.locationspoofer.data.model.MapEngine
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.theme.AppDefaults
import io.github.amahteru.locationspoofer.ui.theme.AppSpacing

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapTypeSheet(
    currentMapType: AppMapType,
    onMapTypeChange: (AppMapType) -> Unit,
    currentMapEngine: MapEngine,
    onMapEngineChange: (MapEngine) -> Unit,
    onDismiss: () -> Unit,
) {
    val mapTypes =
        listOf(
            AppMapType.NORMAL to R.string.map_type_standard,
            AppMapType.SATELLITE to R.string.map_type_satellite,
            AppMapType.MAP_3D to R.string.map_type_3d,
        )
    val engines =
        listOf(
            Triple(MapEngine.AUTO, Icons.Rounded.AutoMode, R.string.auto_match),
            Triple(MapEngine.AMAP, Icons.Rounded.Navigation, R.string.map_engine_amap),
            Triple(MapEngine.BAIDU, Icons.Rounded.Explore, R.string.map_engine_baidu),
            Triple(MapEngine.GOOGLE, Icons.Rounded.Public, R.string.map_engine_google),
        )

    AppBottomSheet(
        title = stringResource(R.string.layers_and_engine_title),
        onDismiss = onDismiss,
    ) {
        SectionTitle(
            text = stringResource(R.string.map_layers),
            modifier =
                Modifier.padding(
                    start = AppSpacing.md,
                    end = AppSpacing.screenMargin,
                    bottom = AppSpacing.sm,
                ),
        )
        SingleChoiceSegmentedRow(
            options = mapTypes,
            selected = { (type, _) -> currentMapType == type },
            onSelect = { (type, _) -> onMapTypeChange(type) },
            modifier = Modifier.padding(horizontal = AppSpacing.screenMargin),
        ) { (_, label) ->
            Text(stringResource(label), maxLines = 1)
        }

        SectionTitle(
            text = stringResource(R.string.map_engine_service),
            modifier =
                Modifier.padding(
                    start = AppSpacing.md,
                    end = AppSpacing.screenMargin,
                    top = AppSpacing.xl - AppSpacing.sm,
                    bottom = AppSpacing.sm,
                ),
        )
        Column(modifier = Modifier.selectableGroup()) {
            engines.forEach { (engine, icon, label) ->
                val selected = currentMapEngine == engine
                ListItem(
                    selected = selected,
                    onClick = { onMapEngineChange(engine) },
                    modifier = Modifier.padding(horizontal = AppSpacing.sm),
                    leadingContent = { Icon(icon, contentDescription = null) },
                    trailingContent = { RadioButton(selected = selected, onClick = null) },
                    colors = AppDefaults.listItemColors(),
                ) {
                    Text(stringResource(label))
                }
            }
        }
    }
}
