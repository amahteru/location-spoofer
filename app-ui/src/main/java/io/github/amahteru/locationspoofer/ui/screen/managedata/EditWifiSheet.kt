package io.github.amahteru.locationspoofer.ui.screen.managedata

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.res.stringResource
import io.github.amahteru.locationspoofer.data.db.LocationConnectedWifi
import io.github.amahteru.locationspoofer.data.db.WifiDevice
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.ChoiceLabel
import io.github.amahteru.locationspoofer.ui.components.ChoiceRow
import io.github.amahteru.locationspoofer.ui.components.FormBottomSheet
import io.github.amahteru.locationspoofer.ui.components.LabeledChoice
import io.github.amahteru.locationspoofer.ui.components.ListSection
import io.github.amahteru.locationspoofer.ui.components.SwitchItem
import io.github.amahteru.locationspoofer.ui.screen.InfoField

private val CAPABILITIES =
    listOf("[WPA2-PSK-CCMP][RSN]" to "WPA2", "[WPA3-SAE]" to "WPA3", "[ESS]" to null)

@Composable
fun EditWifiSheet(
    initialItem: EditableWifiItem?,
    onDismiss: () -> Unit,
    onSave: (EditableWifiItem) -> Unit,
) {
    val isEdit = initialItem != null
    var ssid by remember { mutableStateOf(initialItem?.device?.ssid ?: "") }
    var bssid by remember { mutableStateOf(initialItem?.device?.bssid ?: "") }
    var level by remember { mutableIntStateOf(initialItem?.level ?: -55) }
    var frequency by remember { mutableIntStateOf(initialItem?.device?.frequency ?: 5180) }
    var capabilities by remember {
        mutableStateOf(initialItem?.device?.capabilities ?: "[WPA2-PSK-CCMP][RSN]")
    }
    var isConnected by remember { mutableStateOf(initialItem?.connected != null) }
    var isDesignated by remember { mutableStateOf(initialItem?.isDesignated ?: true) }

    FormBottomSheet(
        title = stringResource(if (isEdit) R.string.edit_wifi_title else R.string.add_wifi_btn),
        confirmText = stringResource(R.string.save),
        onConfirm = {
            val address = editedAddress(bssid, initialItem?.device?.bssid)
            val device =
                (initialItem?.device ?: WifiDevice(address)).copy(
                    bssid = address,
                    ssid = ssid.trim().ifEmpty { if (isEdit) "" else "Mock_WiFi" },
                    frequency = frequency,
                    capabilities = capabilities.trim(),
                )
            val connected =
                (initialItem?.connected
                        ?: LocationConnectedWifi(
                            bssid = address,
                            macAddress = address,
                            linkSpeed = 65,
                            networkId = 1,
                            wifiStandard = 6,
                        ))
                    .copy(
                        bssid = device.bssid,
                        ssid = device.ssid,
                        vendor = device.vendor,
                        frequency = device.frequency,
                        level = level,
                        capabilities = device.capabilities,
                    )
            onSave(EditableWifiItem(device, level, connected.takeIf { isConnected }, isDesignated))
        },
        onDismiss = onDismiss,
    ) {
        InfoField(
            value = ssid,
            onValueChange = { ssid = it },
            label = stringResource(R.string.wifi_ssid_label),
            icon = Icons.Rounded.Wifi,
            placeholder = stringResource(R.string.wifi_ssid_hint),
        )
        InfoField(
            value = bssid,
            onValueChange = { bssid = it.uppercase() },
            label = stringResource(R.string.wifi_bssid_label),
            icon = Icons.Rounded.Tag,
            placeholder = stringResource(R.string.wifi_bssid_hint),
        )

        LabeledChoice(
            label = stringResource(R.string.wifi_level_label, level),
            options = listOf(-40 to "-40", -55 to "-55", -70 to "-70", -85 to "-85"),
            selected = level,
            onSelect = { level = it },
        )

        LabeledChoice(
            label = stringResource(R.string.wifi_freq_label),
            options = listOf(2412 to "2.4G", 5180 to "5G", 5745 to "5.8G"),
            selected = frequency,
            onSelect = { frequency = it },
        )

        InfoField(
            value = capabilities,
            onValueChange = { capabilities = it },
            label = stringResource(R.string.wifi_capabilities_label),
            icon = Icons.Rounded.Lock,
        )
        ChoiceRow(
            options = CAPABILITIES,
            selected = { (value, _) -> capabilities == value },
            onSelect = { (value, _) -> capabilities = value },
        ) { (_, label) ->
            ChoiceLabel(label ?: stringResource(R.string.wifi_security_open))
        }

        ListSection {
            item { shapes ->
                SwitchItem(
                    shapes = shapes,
                    title = stringResource(R.string.wifi_is_connected_label),
                    checked = isConnected,
                    onCheckedChange = { isConnected = it },
                )
            }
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
