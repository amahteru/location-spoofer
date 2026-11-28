package io.github.amahteru.locationspoofer.ui.screen.tabs

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import io.github.amahteru.locationspoofer.data.db.LocationSpooferDataPackage
import io.github.amahteru.locationspoofer.data.model.AppState
import io.github.amahteru.locationspoofer.data.model.ImportExportCounts
import io.github.amahteru.locationspoofer.data.model.ImportExportSelection
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.AppTopBar
import io.github.amahteru.locationspoofer.ui.components.AppSnackbar
import io.github.amahteru.locationspoofer.ui.components.ImportExportSelectionDialog
import io.github.amahteru.locationspoofer.ui.components.SectionTitle
import io.github.amahteru.locationspoofer.ui.screen.ImportExportDataCard
import io.github.amahteru.locationspoofer.ui.screen.LocalDataGroupCard
import io.github.amahteru.locationspoofer.ui.theme.AppSpacing
import io.github.amahteru.locationspoofer.viewmodel.MainViewModel
import io.github.amahteru.locationspoofer.viewmodel.applyImportPackage
import io.github.amahteru.locationspoofer.viewmodel.collectExportCounts
import io.github.amahteru.locationspoofer.viewmodel.exportEnvironmentData
import io.github.amahteru.locationspoofer.viewmodel.parseImportPackage
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun FeaturesTab(
    viewModel: MainViewModel,
    uiState: AppState,
    bottomBarHeight: Dp,
    onNavigateToScanner: () -> Unit,
    onNavigateToManageData: () -> Unit
) {
    val resources = LocalResources.current

    var exportCounts by remember { mutableStateOf<ImportExportCounts?>(null) }
    var exportSelection by remember { mutableStateOf(ImportExportSelection()) }
    var pendingImportPackage by remember {
        mutableStateOf<LocationSpooferDataPackage?>(null)
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        uri?.let {
            viewModel.exportEnvironmentData(it, exportSelection) { success ->
                AppSnackbar.show(resources.getString(if (success) R.string.export_success else R.string.export_failed), long = !success)
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            viewModel.parseImportPackage(it) { pkg ->
                if (pkg == null) {
                    AppSnackbar.show(resources.getString(R.string.import_parse_failed), long = true)
                } else {
                    pendingImportPackage = pkg
                }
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
                val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)
                    .format(Date())
                exportLauncher.launch("environment_data_$stamp.json")
            },
            onDismiss = { exportCounts = null }
        )
    }

    pendingImportPackage?.let { pkg ->
        ImportExportSelectionDialog(
            isExport = false,
            counts = ImportExportCounts(
                locations = pkg.locations.size + pkg.collectionRoutes.size,
                savedLocations = pkg.savedLocations.size,
                savedRoutes = pkg.savedRoutes.size,
                settings = if (pkg.settings != null) 1 else 0,
                apiKeys = if (pkg.apiKeys != null) 1 else 0
            ),
            onConfirm = { selection ->
                pendingImportPackage = null
                viewModel.applyImportPackage(pkg, selection) { message ->
                    AppSnackbar.show(resources.getString(message))
                }
            },
            onDismiss = { pendingImportPackage = null }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            AppTopBar(
                title = stringResource(R.string.features_tab_title)
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = AppSpacing.lg),
                contentPadding = PaddingValues(bottom = bottomBarHeight + AppSpacing.xl),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
            ) {
                item {
                    SectionTitle(stringResource(R.string.features_group_local_data))
                }
                item {
                    LocalDataGroupCard(
                        uiState = uiState,
                        onScannerClick = onNavigateToScanner,
                        onManageDataClick = onNavigateToManageData
                    )
                }
                item {
                    SectionTitle(stringResource(R.string.features_group_backup))
                }
                item {
                    ImportExportDataCard(
                        onImportClick = {
                            importLauncher.launch(arrayOf("application/json", "*/*"))
                        },
                        onExportClick = {
                            viewModel.collectExportCounts { counts -> exportCounts = counts }
                        }
                    )
                }
            }
        }
    }
}
