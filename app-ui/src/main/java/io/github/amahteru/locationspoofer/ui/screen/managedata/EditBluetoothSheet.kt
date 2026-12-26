package io.github.amahteru.locationspoofer.ui.screen.managedata

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.amahteru.locationspoofer.data.db.BluetoothDevice
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.FormBottomSheet
import io.github.amahteru.locationspoofer.ui.components.LabeledChoice
import io.github.amahteru.locationspoofer.ui.components.ListSection
import io.github.amahteru.locationspoofer.ui.components.SwitchItem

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
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text(stringResource(R.string.bt_name_label)) },
            placeholder = { Text(stringResource(R.string.bt_name_hint)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = address,
            onValueChange = { address = it.uppercase() },
            label = { Text(stringResource(R.string.wifi_bssid_label)) },
            placeholder = { Text(stringResource(R.string.wifi_bssid_hint)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        LabeledChoice(
            label = stringResource(R.string.wifi_level_label, rssi),
            options = listOf(-45 to "-45", -60 to "-60", -75 to "-75", -90 to "-90"),
            selected = rssi,
            onSelect = { rssi = it },
        )

        OutlinedTextField(
            value = scanRecordHex,
            onValueChange = { scanRecordHex = it },
            label = { Text(stringResource(R.string.bt_scan_record_label)) },
            placeholder = { Text(stringResource(R.string.bt_scan_record_hint)) },
            minLines = 2,
            maxLines = 3,
            modifier = Modifier.fillMaxWidth(),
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
