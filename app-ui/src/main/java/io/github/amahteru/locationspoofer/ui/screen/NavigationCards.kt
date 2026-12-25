package io.github.amahteru.locationspoofer.ui.screen

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.FolderShared
import androidx.compose.material.icons.rounded.ImportExport
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.amahteru.locationspoofer.data.model.AppState
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.*
import io.github.amahteru.locationspoofer.ui.theme.AppSpacing

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LocalDataGroup(
    uiState: AppState,
    onScannerClick: () -> Unit,
    onManageDataClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val scanning = uiState.isContinuousScanning
    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        SegmentedNavigationItem(
            title = stringResource(R.string.env_map_scan),
            index = 0,
            count = 2,
            onClick = onScannerClick,
            summary =
                if (scanning)
                    stringResource(R.string.scanning_reference_points, uiState.scannedPointCount)
                else null,
            summaryColor = colors.tertiary,
        ) {
            ShapeBadge(
                icon = Icons.Rounded.Map,
                shape = if (scanning) MaterialShapes.SoftBurst else MaterialShapes.Cookie7Sided,
                containerColor = if (scanning) colors.tertiary else colors.primaryContainer,
            )
        }
        SegmentedNavigationItem(
            title = stringResource(R.string.title_manage_data),
            index = 1,
            count = 2,
            onClick = onManageDataClick,
        ) {
            ShapeBadge(
                icon = Icons.Rounded.FolderShared,
                shape = MaterialShapes.Clover4Leaf,
                containerColor = colors.tertiaryContainer,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ImportExportDataCard(onImportClick: () -> Unit, onExportClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.largeIncreased,
        colors =
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
            ),
    ) {
        Column(
            modifier = Modifier.padding(AppSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.lg),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ShapeBadge(icon = Icons.Rounded.ImportExport, shape = MaterialShapes.Sunny)
                Text(
                    stringResource(R.string.env_data_sharing),
                    style = MaterialTheme.typography.bodyLargeEmphasized,
                )
            }
            ConnectedActions {
                ConnectedButton(
                    text = stringResource(R.string.import_data),
                    icon = Icons.Rounded.FileDownload,
                    onClick = onImportClick,
                    position = ConnectedPosition.First,
                    colors = ButtonDefaults.filledTonalButtonColors(),
                    modifier = Modifier.weight(1f),
                )
                ConnectedButton(
                    text = stringResource(R.string.export_data),
                    icon = Icons.Rounded.FileUpload,
                    onClick = onExportClick,
                    position = ConnectedPosition.Last,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
