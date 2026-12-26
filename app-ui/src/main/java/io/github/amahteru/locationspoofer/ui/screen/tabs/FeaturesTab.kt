package io.github.amahteru.locationspoofer.ui.screen.tabs

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.FolderShared
import androidx.compose.material.icons.rounded.ImportExport
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import io.github.amahteru.locationspoofer.data.db.LocationSpooferDataPackage
import io.github.amahteru.locationspoofer.data.model.AppState
import io.github.amahteru.locationspoofer.data.model.ImportExportCounts
import io.github.amahteru.locationspoofer.data.model.ImportExportSelection
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.AppSnackbar
import io.github.amahteru.locationspoofer.ui.components.ConnectedActions
import io.github.amahteru.locationspoofer.ui.components.ConnectedButton
import io.github.amahteru.locationspoofer.ui.components.ConnectedPosition
import io.github.amahteru.locationspoofer.ui.components.ImportExportSelectionDialog
import io.github.amahteru.locationspoofer.ui.components.LargeTitlePage
import io.github.amahteru.locationspoofer.ui.components.ListSection
import io.github.amahteru.locationspoofer.ui.components.NavigationItem
import io.github.amahteru.locationspoofer.ui.components.SectionBlock
import io.github.amahteru.locationspoofer.ui.components.SectionBlockHeader
import io.github.amahteru.locationspoofer.ui.components.ShapeBadge
import io.github.amahteru.locationspoofer.ui.screen.MainSubScreen
import io.github.amahteru.locationspoofer.viewmodel.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.Flow

@Composable
fun FeaturesTab(
    viewModel: MainViewModel,
    uiState: AppState,
    bottomBarHeight: Dp,
    scrollToTop: Flow<Unit>,
    onNavigate: (MainSubScreen) -> Unit,
) {
    val resources = LocalResources.current

    var exportCounts by remember { mutableStateOf<ImportExportCounts?>(null) }
    var exportSelection by remember { mutableStateOf(ImportExportSelection()) }
    val importData = rememberDataImporter(viewModel)

    val exportLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/json")
        ) { uri ->
            uri?.let {
                viewModel.exportEnvironmentData(it, exportSelection) { success ->
                    AppSnackbar.show(
                        resources.getString(
                            if (success) R.string.export_success else R.string.export_failed
                        ),
                        long = !success,
                    )
                }
            }
        }
    exportCounts?.let { counts ->
        ImportExportSelectionDialog(
            isExport = true,
            counts = counts,
            onConfirm = { selection ->
                exportSelection = selection
                exportCounts = null
                val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                exportLauncher.launch("environment_data_$stamp.json")
            },
            onDismiss = { exportCounts = null },
        )
    }

    LargeTitlePage(
        title = stringResource(R.string.tab_features),
        bottomPadding = bottomBarHeight,
        scrollToTop = scrollToTop,
    ) {
        LocalDataSection(uiState, onNavigate)
        BackupSection(
            onImportClick = importData,
            onExportClick = { viewModel.collectExportCounts { counts -> exportCounts = counts } },
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LocalDataSection(uiState: AppState, onNavigate: (MainSubScreen) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val scanning = uiState.isContinuousScanning
    ListSection(title = stringResource(R.string.features_group_local_data)) {
        item { shapes ->
            NavigationItem(
                shapes = shapes,
                title = stringResource(R.string.env_map_scan),
                onClick = { onNavigate(MainSubScreen.ScannerMap) },
                summary =
                    if (scanning)
                        stringResource(
                            R.string.scanning_reference_points,
                            uiState.scannedPointCount,
                        )
                    else null,
                summaryColor = colors.tertiary,
            ) {
                ShapeBadge(
                    icon = Icons.Rounded.Radar,
                    shape = if (scanning) MaterialShapes.SoftBurst else MaterialShapes.Cookie7Sided,
                    containerColor = if (scanning) colors.tertiary else colors.primaryContainer,
                )
            }
        }
        item { shapes ->
            NavigationItem(
                shapes = shapes,
                title = stringResource(R.string.title_manage_data),
                onClick = { onNavigate(MainSubScreen.ManageData) },
            ) {
                ShapeBadge(
                    icon = Icons.Rounded.FolderShared,
                    shape = MaterialShapes.Clover4Leaf,
                    containerColor = colors.tertiaryContainer,
                )
            }
        }
    }
}

@Composable
private fun BackupSection(onImportClick: () -> Unit, onExportClick: () -> Unit) {
    ListSection(title = stringResource(R.string.features_group_backup)) {
        item { shapes ->
            SectionBlock(shapes) {
                SectionBlockHeader(
                    Icons.Rounded.ImportExport,
                    stringResource(R.string.env_data_sharing),
                )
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
}

@Composable
internal fun rememberDataImporter(viewModel: MainViewModel): () -> Unit {
    val resources = LocalResources.current
    var pendingImportPackage by remember { mutableStateOf<LocationSpooferDataPackage?>(null) }
    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            uri?.let {
                viewModel.parseImportPackage(
                    it,
                    onError = { message ->
                        AppSnackbar.show(resources.getString(message), long = true)
                    },
                ) { pkg ->
                    pendingImportPackage = pkg
                }
            }
        }

    pendingImportPackage?.let { pkg ->
        ImportExportSelectionDialog(
            isExport = false,
            counts =
                ImportExportCounts(
                    locations = pkg.locations.size + pkg.collectionRoutes.size,
                    savedLocations = pkg.savedLocations.size,
                    savedRoutes = pkg.savedRoutes.size,
                    settings = if (pkg.settings != null) 1 else 0,
                    apiKeys = if (pkg.apiKeys != null) 1 else 0,
                ),
            onConfirm = { selection ->
                pendingImportPackage = null
                viewModel.applyImportPackage(pkg, selection) { message ->
                    AppSnackbar.show(resources.getString(message))
                }
            },
            onDismiss = { pendingImportPackage = null },
        )
    }

    return { launcher.launch(arrayOf("application/json", "*/*")) }
}
