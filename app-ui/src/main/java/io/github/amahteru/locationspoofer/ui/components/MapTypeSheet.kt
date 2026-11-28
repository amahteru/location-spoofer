package io.github.amahteru.locationspoofer.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import io.github.amahteru.locationspoofer.data.model.AppMapType
import io.github.amahteru.locationspoofer.data.model.MapEngine
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.theme.AppSpacing

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapTypeSheet(
    currentMapType: AppMapType,
    onMapTypeChange: (AppMapType) -> Unit,
    currentMapEngine: MapEngine,
    onMapEngineChange: (MapEngine) -> Unit,
    onDismiss: () -> Unit
) {
    val mapTypes = listOf(
        Triple(AppMapType.NORMAL, Icons.Rounded.Map, R.string.map_type_standard),
        Triple(AppMapType.SATELLITE, Icons.Rounded.SatelliteAlt, R.string.map_type_satellite),
        Triple(AppMapType.MAP_3D, Icons.Rounded.ViewInAr, R.string.map_type_3d)
    )
    val engines = listOf(
        Triple(MapEngine.AUTO, Icons.Rounded.AutoMode, R.string.auto_match),
        Triple(MapEngine.AMAP, Icons.Rounded.Navigation, R.string.map_engine_amap),
        Triple(MapEngine.BAIDU, Icons.Rounded.Explore, R.string.map_engine_baidu),
        Triple(MapEngine.GOOGLE, Icons.Rounded.Public, R.string.map_engine_google)
    )

    AppBottomSheet(
        title = stringResource(R.string.layers_and_engine_title),
        onDismiss = onDismiss
    ) {
        SectionTitle(
            text = stringResource(R.string.map_layers),
            modifier = Modifier.padding(start = AppSpacing.md, end = AppSpacing.screenMargin, bottom = AppSpacing.sm)
        )
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.screenMargin)
        ) {
            mapTypes.forEachIndexed { index, (type, icon, label) ->
                SegmentedButton(
                    selected = currentMapType == type,
                    onClick = { onMapTypeChange(type) },
                    shape = SegmentedButtonDefaults.itemShape(index, mapTypes.size),
                    icon = { SegmentedButtonDefaults.Icon(active = currentMapType == type) { Icon(icon, contentDescription = null, modifier = Modifier.size(SegmentedButtonDefaults.IconSize)) } }
                ) {
                    Text(stringResource(label), maxLines = 1)
                }
            }
        }

        SectionTitle(
            text = stringResource(R.string.map_engine_service),
            modifier = Modifier.padding(start = AppSpacing.md, end = AppSpacing.screenMargin, top = AppSpacing.xl - AppSpacing.sm, bottom = AppSpacing.sm)
        )
        Column(modifier = Modifier.selectableGroup()) {
            engines.forEach { (engine, icon, label) ->
                val selected = currentMapEngine == engine
                ListItem(
                    headlineContent = { Text(stringResource(label)) },
                    leadingContent = { Icon(icon, contentDescription = null) },
                    trailingContent = { RadioButton(selected = selected, onClick = null) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier
                        .padding(horizontal = AppSpacing.sm)
                        .selectable(
                            selected = selected,
                            role = Role.RadioButton,
                            onClick = { onMapEngineChange(engine) }
                        )
                )
            }
        }
    }
}
