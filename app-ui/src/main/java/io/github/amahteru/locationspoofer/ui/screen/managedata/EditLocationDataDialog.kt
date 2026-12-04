package io.github.amahteru.locationspoofer.ui.screen.managedata

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.AppSnackbar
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
    onSaveWifi: (EditableWifiItem) -> Unit,
    onDeleteWifi: (bssid: String) -> Unit,
    onSaveCell: (EditableCellItem) -> Unit,
    onDeleteCell: (cellKey: String) -> Unit,
    onSaveBluetooth: (EditableBluetoothItem) -> Unit,
    onDeleteBluetooth: (address: String) -> Unit,
) {
    var latText by
        remember(item.location.id) {
            mutableStateOf(CoordinateUtils.format(item.location.lat))
        }
    var lngText by
        remember(item.location.id) {
            mutableStateOf(CoordinateUtils.format(item.location.lng))
        }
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

    var wifiBeingEdited by remember { mutableStateOf<EditableWifiItem?>(null) }
    var isNewWifiDialog by remember { mutableStateOf(false) }
    var wifiToDelete by remember { mutableStateOf<String?>(null) }

    var cellBeingEdited by remember { mutableStateOf<EditableCellItem?>(null) }
    var isNewCellDialog by remember { mutableStateOf(false) }
    var cellToDelete by remember { mutableStateOf<String?>(null) }

    var btBeingEdited by remember { mutableStateOf<EditableBluetoothItem?>(null) }
    var isNewBtDialog by remember { mutableStateOf(false) }
    var btToDelete by remember { mutableStateOf<String?>(null) }

    val dateFormat = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()) }
    val timeStr =
        remember(item.location.timestamp) { dateFormat.format(Date(item.location.timestamp)) }

    val wifiList =
        remember(item, selectedWifiBssid) {
            val list = mutableListOf<EditableWifiItem>()
            val seenBssids = mutableSetOf<String>()

            item.connectedWifi?.let { cw ->
                seenBssids.add(cw.bssid.uppercase())
                list.add(
                    EditableWifiItem(
                        bssid = cw.bssid,
                        ssid = cw.ssid,
                        frequency = cw.frequency,
                        level = cw.level,
                        capabilities = cw.capabilities,
                        vendor = cw.vendor,
                        isConnected = true,
                        isDesignated =
                            selectedWifiBssid?.equals(cw.bssid, ignoreCase = true) == true,
                    )
                )
            }

            item.wifis.forEach { lw ->
                if (!seenBssids.contains(lw.device.bssid.uppercase())) {
                    seenBssids.add(lw.device.bssid.uppercase())
                    list.add(
                        EditableWifiItem(
                            bssid = lw.device.bssid,
                            ssid = lw.device.ssid,
                            frequency = lw.device.frequency,
                            level = lw.locationWifi.level,
                            capabilities = lw.device.capabilities,
                            vendor = lw.device.vendor,
                            isConnected = false,
                            isDesignated =
                                selectedWifiBssid?.equals(lw.device.bssid, ignoreCase = true) ==
                                    true,
                        )
                    )
                }
            }
            list
        }

    val cellList =
        remember(item, selectedCellKey) {
            val list = mutableListOf<EditableCellItem>()
            val seenKeys = mutableSetOf<String>()

            item.cells.forEach { lc ->
                if (!seenKeys.contains(lc.device.cellKey)) {
                    seenKeys.add(lc.device.cellKey)
                    list.add(
                        EditableCellItem(
                            cellKey = lc.device.cellKey,
                            type = lc.device.type,
                            mcc = lc.device.mcc,
                            mnc = lc.device.mnc,
                            tac = lc.device.tac,
                            ci = lc.device.ci,
                            pci = lc.device.pci,
                            lac = lc.device.lac,
                            cid = lc.device.cid,
                            psc = lc.device.psc,
                            nci = lc.device.nci,
                            networkId = lc.device.networkId,
                            systemId = lc.device.systemId,
                            basestationId = lc.device.basestationId,
                            dbm = lc.locationCell.dbm,
                            isRegistered = lc.locationCell.isRegistered,
                            isDesignated =
                                selectedCellKey?.equals(lc.device.cellKey, ignoreCase = true) ==
                                    true,
                        )
                    )
                }
            }
            list
        }

    val btList =
        remember(item, selectedBluetoothAddress) {
            val list = mutableListOf<EditableBluetoothItem>()
            val seenAddresses = mutableSetOf<String>()

            item.bluetooths.forEach { lb ->
                if (!seenAddresses.contains(lb.device.address.uppercase())) {
                    seenAddresses.add(lb.device.address.uppercase())
                    list.add(
                        EditableBluetoothItem(
                            address = lb.device.address,
                            name = lb.device.name,
                            scanRecordHex = lb.device.scanRecordHex,
                            rssi = lb.locationBluetooth.rssi,
                            isDesignated =
                                selectedBluetoothAddress?.equals(
                                    lb.device.address,
                                    ignoreCase = true,
                                ) == true,
                        )
                    )
                }
            }
            list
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
                        IconButton(onClick = onDismiss) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.close),
                            )
                        }
                    },
                    title = {
                        Text(
                            stringResource(R.string.edit_location_data),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    actions = {
                        TextButton(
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
                        ) {
                            Text(stringResource(R.string.save_changes))
                        }
                    },
                )
            },
        ) { innerPadding ->
            Column(
                modifier =
                    Modifier.padding(innerPadding)
                        .imePadding()
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.lg),
            ) {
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
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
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
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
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
                            {
                                IconButton(onClick = { placeName = "" }) {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = stringResource(R.string.clear_text),
                                    )
                                }
                            }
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
                            {
                                IconButton(onClick = { remark = "" }) {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = stringResource(R.string.clear_text),
                                    )
                                }
                            }
                        } else null,
                    minLines = 1,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )

                PrimaryTabRow(selectedTabIndex = selectedTab.ordinal) {
                    EditDataTab.entries.forEach { tab ->
                        Tab(
                            selected = selectedTab == tab,
                            onClick = { selectedTab = tab },
                            text = {
                                Text(
                                    text =
                                        when (tab) {
                                            EditDataTab.WIFI ->
                                                stringResource(
                                                    R.string.manage_tab_wifi,
                                                    wifiList.size,
                                                )
                                            EditDataTab.CELL ->
                                                stringResource(
                                                    R.string.manage_tab_cell,
                                                    cellList.size,
                                                )
                                            EditDataTab.BLUETOOTH ->
                                                stringResource(
                                                    R.string.manage_tab_bluetooth,
                                                    btList.size,
                                                )
                                        },
                                    maxLines = 1,
                                )
                            },
                        )
                    }
                }

                AnimatedContent(
                    targetState = selectedTab,
                    label = "edit_data_tab",
                ) { tab ->
                    when (tab) {
                        EditDataTab.WIFI -> {
                            ManageWifiTabContent(
                                wifiList = wifiList,
                                selectedWifiBssid = selectedWifiBssid,
                                onSelectBssid = { selectedWifiBssid = it },
                                onAddWifi = {
                                    isNewWifiDialog = true
                                    wifiBeingEdited = null
                                },
                                onEditWifi = { wifi ->
                                    wifiBeingEdited = wifi
                                    isNewWifiDialog = false
                                },
                                onDeleteWifi = { bssid -> wifiToDelete = bssid },
                            )
                        }

                        EditDataTab.CELL -> {
                            ManageCellTabContent(
                                cellList = cellList,
                                selectedCellKey = selectedCellKey,
                                onSelectCellKey = { selectedCellKey = it },
                                onAddCell = {
                                    isNewCellDialog = true
                                    cellBeingEdited = null
                                },
                                onEditCell = { cell ->
                                    cellBeingEdited = cell
                                    isNewCellDialog = false
                                },
                                onDeleteCell = { cellKey -> cellToDelete = cellKey },
                            )
                        }

                        EditDataTab.BLUETOOTH -> {
                            ManageBluetoothTabContent(
                                btList = btList,
                                selectedBluetoothAddress = selectedBluetoothAddress,
                                onSelectAddress = { selectedBluetoothAddress = it },
                                onAddBluetooth = {
                                    isNewBtDialog = true
                                    btBeingEdited = null
                                },
                                onEditBluetooth = { bt ->
                                    btBeingEdited = bt
                                    isNewBtDialog = false
                                },
                                onDeleteBluetooth = { address -> btToDelete = address },
                            )
                        }
                    }
                }
            }
        }
    }

    if (wifiBeingEdited != null || isNewWifiDialog) {
        EditWifiSheet(
            initialItem = wifiBeingEdited,
            onDismiss = {
                wifiBeingEdited = null
                isNewWifiDialog = false
            },
            onSave = { wifi ->
                onSaveWifi(wifi)
                if (wifi.isDesignated) {
                    selectedWifiBssid = wifi.bssid
                }
                wifiBeingEdited = null
                isNewWifiDialog = false
            },
        )
    }

    wifiToDelete?.let { targetBssid ->
        ManageDeleteConfirmDialog(
            message = stringResource(R.string.delete_wifi_confirm, targetBssid),
            onDismiss = { wifiToDelete = null },
            onConfirm = {
                onDeleteWifi(targetBssid)
                if (selectedWifiBssid?.equals(targetBssid, ignoreCase = true) == true) {
                    selectedWifiBssid = null
                }
                wifiToDelete = null
            },
        )
    }

    if (cellBeingEdited != null || isNewCellDialog) {
        EditCellSheet(
            initialItem = cellBeingEdited,
            onDismiss = {
                cellBeingEdited = null
                isNewCellDialog = false
            },
            onSave = { cell ->
                onSaveCell(cell)
                if (cell.isDesignated) {
                    selectedCellKey = cell.cellKey
                }
                cellBeingEdited = null
                isNewCellDialog = false
            },
        )
    }

    cellToDelete?.let { targetCellKey ->
        ManageDeleteConfirmDialog(
            message = stringResource(R.string.delete_cell_confirm, targetCellKey),
            onDismiss = { cellToDelete = null },
            onConfirm = {
                onDeleteCell(targetCellKey)
                if (selectedCellKey?.equals(targetCellKey, ignoreCase = true) == true) {
                    selectedCellKey = null
                }
                cellToDelete = null
            },
        )
    }

    if (btBeingEdited != null || isNewBtDialog) {
        EditBluetoothSheet(
            initialItem = btBeingEdited,
            onDismiss = {
                btBeingEdited = null
                isNewBtDialog = false
            },
            onSave = { bt ->
                onSaveBluetooth(bt)
                if (bt.isDesignated) {
                    selectedBluetoothAddress = bt.address
                }
                btBeingEdited = null
                isNewBtDialog = false
            },
        )
    }

    btToDelete?.let { targetAddress ->
        ManageDeleteConfirmDialog(
            message = stringResource(R.string.delete_bt_confirm, targetAddress),
            onDismiss = { btToDelete = null },
            onConfirm = {
                onDeleteBluetooth(targetAddress)
                if (selectedBluetoothAddress?.equals(targetAddress, ignoreCase = true) == true) {
                    selectedBluetoothAddress = null
                }
                btToDelete = null
            },
        )
    }
}
