package io.github.amahteru.locationspoofer.ui.screen.managedata

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.amahteru.locationspoofer.data.db.CompleteLocation
import io.github.amahteru.locationspoofer.data.db.WifiDevice
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.AppIconButton
import io.github.amahteru.locationspoofer.ui.components.AppSnackbar
import io.github.amahteru.locationspoofer.ui.components.AppTextButton
import io.github.amahteru.locationspoofer.ui.components.ChoiceLabel
import io.github.amahteru.locationspoofer.ui.components.ChoiceRow
import io.github.amahteru.locationspoofer.ui.components.ClearTextButton
import io.github.amahteru.locationspoofer.ui.components.LabelTone
import io.github.amahteru.locationspoofer.ui.components.StatusLabel
import io.github.amahteru.locationspoofer.ui.screen.isValidLatitude
import io.github.amahteru.locationspoofer.ui.screen.isValidLongitude
import io.github.amahteru.locationspoofer.ui.theme.AppSpacing
import io.github.amahteru.locationspoofer.utils.CoordinateUtils
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditLocationDataDialog(
    item: CompleteLocation,
    onDismiss: () -> Unit,
    onSave:
        (
            lat: Double,
            lng: Double,
            placeName: String,
            remark: String,
            selectedWifiBssid: String?,
            selectedBluetoothAddress: String?,
            selectedCellKey: String?,
        ) -> Unit,
    onSaveWifi: (original: EditableWifiItem?, edited: EditableWifiItem) -> Unit,
    onDeleteWifi: (bssid: String) -> Unit,
    onSaveCell: (original: EditableCellItem?, edited: EditableCellItem) -> Unit,
    onDeleteCell: (cellKey: String) -> Unit,
    onSaveBluetooth: (original: EditableBluetoothItem?, edited: EditableBluetoothItem) -> Unit,
    onDeleteBluetooth: (address: String) -> Unit,
) {
    var latText by
        remember(item.location.id) { mutableStateOf(CoordinateUtils.format(item.location.lat)) }
    var lngText by
        remember(item.location.id) { mutableStateOf(CoordinateUtils.format(item.location.lng)) }
    val latError = latText.isNotEmpty() && !latText.isValidLatitude()
    val lngError = lngText.isNotEmpty() && !lngText.isValidLongitude()
    var placeName by remember(item.location.id) { mutableStateOf(item.location.placeName) }
    var remark by remember(item.location.id) { mutableStateOf(item.location.remark) }
    var selectedWifiBssid by
        remember(item.location.id, item.location.selectedWifiBssid) {
            mutableStateOf(item.location.selectedWifiBssid)
        }
    var selectedBluetoothAddress by
        remember(item.location.id, item.location.selectedBluetoothAddress) {
            mutableStateOf(item.location.selectedBluetoothAddress)
        }
    var selectedCellKey by
        remember(item.location.id, item.location.selectedCellKey) {
            mutableStateOf(item.location.selectedCellKey)
        }

    var selectedTab by remember { mutableStateOf(EditDataTab.WIFI) }

    var editor by remember { mutableStateOf<DeviceEditor?>(null) }
    var pendingDelete by remember { mutableStateOf<PendingDelete?>(null) }

    val dateFormat = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()) }
    val timeStr =
        remember(item.location.timestamp) { dateFormat.format(Date(item.location.timestamp)) }

    val wifiList =
        remember(item, selectedWifiBssid) {
            val connected = item.connectedWifi
            val connectedItem = connected?.run {
                val device = WifiDevice(bssid, ssid, frequency, capabilities, vendor)
                EditableWifiItem(
                    device,
                    level,
                    connected,
                    bssid.equals(selectedWifiBssid, ignoreCase = true),
                )
            }
            val scanned =
                item.wifis.map {
                    EditableWifiItem(
                        it.device,
                        it.locationWifi.level,
                        null,
                        it.device.bssid.equals(selectedWifiBssid, ignoreCase = true),
                    )
                }
            (listOfNotNull(connectedItem) + scanned).distinctBy { it.device.bssid.uppercase() }
        }

    val cellList =
        remember(item, selectedCellKey) {
            item.cells.map {
                EditableCellItem(
                    it.device,
                    it.locationCell.dbm,
                    it.locationCell.isRegistered,
                    it.device.cellKey.equals(selectedCellKey, ignoreCase = true),
                )
            }
        }

    val btList =
        remember(item, selectedBluetoothAddress) {
            item.bluetooths
                .map {
                    EditableBluetoothItem(
                        it.device,
                        it.locationBluetooth.rssi,
                        it.device.address.equals(selectedBluetoothAddress, ignoreCase = true),
                    )
                }
                .distinctBy { it.device.address.uppercase() }
        }

    Dialog(
        onDismissRequest = onDismiss,
        properties =
            DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.surface,
            snackbarHost = { AppSnackbar.Host() },
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        AppIconButton(
                            Icons.Rounded.Close,
                            stringResource(R.string.close),
                            onDismiss,
                        )
                    },
                    title = {
                        Text(
                            stringResource(R.string.edit_location_data),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    actions = {
                        AppTextButton(
                            text = stringResource(R.string.save_changes),
                            onClick = {
                                onSave(
                                    latText.trim().toDouble(),
                                    lngText.trim().toDouble(),
                                    placeName,
                                    remark,
                                    selectedWifiBssid,
                                    selectedBluetoothAddress,
                                    selectedCellKey,
                                )
                            },
                            enabled = latText.isValidLatitude() && lngText.isValidLongitude(),
                        )
                    },
                )
            },
        ) { innerPadding ->
            LazyColumn(
                modifier = Modifier.padding(innerPadding).imePadding().fillMaxSize(),
                contentPadding =
                    PaddingValues(horizontal = AppSpacing.lg, vertical = AppSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
            ) {
                item(key = "fields") {
                    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.lg)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.edit_coordinates_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = "#${item.location.id} · $timeStr",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
                        ) {
                            OutlinedTextField(
                                value = lngText,
                                onValueChange = { lngText = it },
                                label = { Text(stringResource(R.string.longitude)) },
                                singleLine = true,
                                isError = lngError,
                                supportingText =
                                    if (lngError) {
                                        { Text(stringResource(R.string.longitude_range_error)) }
                                    } else {
                                        null
                                    },
                                keyboardOptions =
                                    KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = latText,
                                onValueChange = { latText = it },
                                label = { Text(stringResource(R.string.latitude)) },
                                singleLine = true,
                                isError = latError,
                                supportingText =
                                    if (latError) {
                                        { Text(stringResource(R.string.latitude_range_error)) }
                                    } else {
                                        null
                                    },
                                keyboardOptions =
                                    KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                            StatusLabel(
                                text = "${wifiList.size} Wi-Fi",
                                icon = Icons.Rounded.Wifi,
                                tone = LabelTone.Primary,
                            )
                            StatusLabel(
                                text = "${cellList.size} ${stringResource(R.string.tag_cell)}",
                                icon = Icons.Rounded.CellTower,
                                tone = LabelTone.Warning,
                            )
                            StatusLabel(
                                text = "${btList.size} ${stringResource(R.string.tag_bluetooth)}",
                                icon = Icons.Rounded.Bluetooth,
                                tone = LabelTone.Tertiary,
                            )
                        }

                        OutlinedTextField(
                            value = placeName,
                            onValueChange = { placeName = it },
                            label = { Text(stringResource(R.string.collection_location_name)) },
                            placeholder = { Text(stringResource(R.string.set_place_name_hint)) },
                            leadingIcon = { Icon(Icons.Rounded.Place, contentDescription = null) },
                            trailingIcon =
                                if (placeName.isNotEmpty()) {
                                    { ClearTextButton { placeName = "" } }
                                } else null,
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = remark,
                            onValueChange = { remark = it },
                            label = { Text(stringResource(R.string.remark_note)) },
                            placeholder = { Text(stringResource(R.string.add_remark_hint)) },
                            leadingIcon = {
                                Icon(Icons.AutoMirrored.Rounded.Notes, contentDescription = null)
                            },
                            trailingIcon =
                                if (remark.isNotEmpty()) {
                                    { ClearTextButton { remark = "" } }
                                } else null,
                            minLines = 1,
                            maxLines = 3,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                item(key = "tabs") {
                    ChoiceRow(
                        options = EditDataTab.entries,
                        selected = { it == selectedTab },
                        onSelect = { selectedTab = it },
                        modifier = Modifier.padding(top = AppSpacing.lg),
                    ) { tab ->
                        ChoiceLabel(
                            when (tab) {
                                EditDataTab.WIFI ->
                                    stringResource(R.string.manage_tab_wifi, wifiList.size)
                                EditDataTab.CELL ->
                                    stringResource(R.string.manage_tab_cell, cellList.size)
                                EditDataTab.BLUETOOTH ->
                                    stringResource(R.string.manage_tab_bluetooth, btList.size)
                            }
                        )
                    }
                }
                when (selectedTab) {
                    EditDataTab.WIFI ->
                        wifiItems(
                            items = wifiList,
                            onSelect = { selectedWifiBssid = it },
                            onAdd = { editor = DeviceEditor.Wifi(null) },
                            onEdit = { editor = DeviceEditor.Wifi(it) },
                            onDelete = { bssid ->
                                pendingDelete =
                                    PendingDelete(R.string.delete_wifi_confirm, bssid) {
                                        onDeleteWifi(bssid)
                                        if (bssid.equals(selectedWifiBssid, ignoreCase = true))
                                            selectedWifiBssid = null
                                    }
                            },
                        )
                    EditDataTab.CELL ->
                        cellItems(
                            items = cellList,
                            onSelect = { selectedCellKey = it },
                            onAdd = { editor = DeviceEditor.Cell(null) },
                            onEdit = { editor = DeviceEditor.Cell(it) },
                            onDelete = { cellKey ->
                                pendingDelete =
                                    PendingDelete(R.string.delete_cell_confirm, cellKey) {
                                        onDeleteCell(cellKey)
                                        if (cellKey.equals(selectedCellKey, ignoreCase = true))
                                            selectedCellKey = null
                                    }
                            },
                        )
                    EditDataTab.BLUETOOTH ->
                        bluetoothItems(
                            items = btList,
                            onSelect = { selectedBluetoothAddress = it },
                            onAdd = { editor = DeviceEditor.Bluetooth(null) },
                            onEdit = { editor = DeviceEditor.Bluetooth(it) },
                            onDelete = { address ->
                                pendingDelete =
                                    PendingDelete(R.string.delete_bt_confirm, address) {
                                        onDeleteBluetooth(address)
                                        if (
                                            address.equals(
                                                selectedBluetoothAddress,
                                                ignoreCase = true,
                                            )
                                        )
                                            selectedBluetoothAddress = null
                                    }
                            },
                        )
                }
            }
        }
    }

    val closeEditor = { editor = null }
    when (val current = editor) {
        is DeviceEditor.Wifi ->
            EditWifiSheet(current.original, closeEditor) { wifi ->
                onSaveWifi(current.original, wifi)
                if (wifi.isDesignated) selectedWifiBssid = wifi.device.bssid
                else if (current.original?.isDesignated == true) selectedWifiBssid = null
                closeEditor()
            }
        is DeviceEditor.Cell ->
            EditCellSheet(current.original, closeEditor) { cell ->
                onSaveCell(current.original, cell)
                if (cell.isDesignated) selectedCellKey = cell.device.cellKey
                else if (current.original?.isDesignated == true) selectedCellKey = null
                closeEditor()
            }
        is DeviceEditor.Bluetooth ->
            EditBluetoothSheet(current.original, closeEditor) { bt ->
                onSaveBluetooth(current.original, bt)
                if (bt.isDesignated) selectedBluetoothAddress = bt.device.address
                else if (current.original?.isDesignated == true) selectedBluetoothAddress = null
                closeEditor()
            }
        null -> Unit
    }

    pendingDelete?.let { pending ->
        ManageDeleteConfirmDialog(
            message = stringResource(pending.message, pending.id),
            onDismiss = { pendingDelete = null },
            onConfirm = {
                pending.delete()
                pendingDelete = null
            },
        )
    }
}

// original 为空表示新增。
private sealed interface DeviceEditor {
    class Wifi(val original: EditableWifiItem?) : DeviceEditor

    class Cell(val original: EditableCellItem?) : DeviceEditor

    class Bluetooth(val original: EditableBluetoothItem?) : DeviceEditor
}

private class PendingDelete(@StringRes val message: Int, val id: String, val delete: () -> Unit)
