package io.github.amahteru.locationspoofer.ui.screen.managedata

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.DataObject
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.res.stringResource
import io.github.amahteru.locationspoofer.data.db.BluetoothDevice
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.FormBottomSheet
import io.github.amahteru.locationspoofer.ui.components.LabeledChoice
import io.github.amahteru.locationspoofer.ui.components.ListSection
import io.github.amahteru.locationspoofer.ui.components.SwitchItem
import io.github.amahteru.locationspoofer.ui.screen.InfoField

@Composable
fun EditBluetoothSheet(
    initialItem: EditableBluetoothItem?,
    onDismiss: () -> Unit,
    onSave: (EditableBluetoothItem) -> Unit,
) {
    val isEdit = initialItem != null
    var name by remember { mutableStateOf(initialItem?.device?.name ?: "") }
    var address by remember { mutableStateOf(initialItem?.device?.address ?: "") }
    var rssi by remember { mutableIntStateOf(initialItem?.rssi ?: -60) }
    var scanRecordHex by remember { mutableStateOf(initialItem?.device?.scanRecordHex ?: "") }
    var isDesignated by remember { mutableStateOf(initialItem?.isDesignated ?: true) }

    FormBottomSheet(
        title = stringResource(if (isEdit) R.string.edit_bt_title else R.string.add_bt_btn),
        confirmText = stringResource(R.string.save),
        onConfirm = {
            val device =
                BluetoothDevice(
                    address = editedAddress(address, initialItem?.device?.address),
                    name = name.trim().ifEmpty { if (isEdit) "" else "Mock_BLE" },
                    scanRecordHex = scanRecordHex.trim(),
                )
            onSave(EditableBluetoothItem(device, rssi, isDesignated))
        },
        onDismiss = onDismiss,
    ) {
        InfoField(
            value = name,
            onValueChange = { name = it },
            label = stringResource(R.string.bt_name_label),
            icon = Icons.Rounded.Bluetooth,
            placeholder = stringResource(R.string.bt_name_hint),
        )
        InfoField(
            value = address,
            onValueChange = { address = it.uppercase() },
            label = stringResource(R.string.wifi_bssid_label),
            icon = Icons.Rounded.Tag,
            placeholder = stringResource(R.string.wifi_bssid_hint),
        )

        LabeledChoice(
            label = stringResource(R.string.wifi_level_label, rssi),
            options = listOf(-45 to "-45", -60 to "-60", -75 to "-75", -90 to "-90"),
            selected = rssi,
            onSelect = { rssi = it },
        )

        InfoField(
            value = scanRecordHex,
            onValueChange = { scanRecordHex = it },
            label = stringResource(R.string.bt_scan_record_label),
            icon = Icons.Rounded.DataObject,
            placeholder = stringResource(R.string.bt_scan_record_hint),
            maxLines = 3,
        )

        ListSection {
            item { shapes ->
                SwitchItem(
                    shapes = shapes,
                    title = stringResource(R.string.designated_simulation_badge),
                    checked = isDesignated,
                    onCheckedChange = { isDesignated = it },
                )
            }
        }
    }
}
