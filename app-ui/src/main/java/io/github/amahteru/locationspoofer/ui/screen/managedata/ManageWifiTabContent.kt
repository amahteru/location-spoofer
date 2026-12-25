package io.github.amahteru.locationspoofer.ui.screen.managedata

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.LabelTone

@Composable
fun ManageWifiTabContent(
    wifiList: List<EditableWifiItem>,
    selectedWifiBssid: String?,
    onSelectBssid: (String?) -> Unit,
    onAddWifi: () -> Unit,
    onEditWifi: (EditableWifiItem) -> Unit,
    onDeleteWifi: (String) -> Unit,
) {
    val designatedLabel = stringResource(R.string.designated_simulation_badge)
    val connectedLabel = stringResource(R.string.connected_wifi_badge)
    DesignatedDeviceList(
        title = stringResource(R.string.manage_wifi_list_title),
        addLabel = stringResource(R.string.add_wifi_btn),
        autoLabel = stringResource(R.string.no_designated_wifi),
        emptyText = stringResource(R.string.no_wifi_data_in_record),
        items = wifiList,
        isSelected = { selectedWifiBssid?.equals(it.device.bssid, ignoreCase = true) == true },
        headline = { it.device.ssid.ifBlank { "<Hidden SSID>" } },
        badges = { wifi ->
            buildList {
                if (selectedWifiBssid?.equals(wifi.device.bssid, ignoreCase = true) == true)
                    add(DeviceBadge(designatedLabel, LabelTone.Primary))
                if (wifi.connected != null) add(DeviceBadge(connectedLabel, LabelTone.Success))
            }
        },
        details = { wifi ->
            listOfNotNull(
                "${wifi.device.bssid}  •  ${wifi.level} dBm  •  ${wifi.device.frequency} MHz",
                wifi.device.capabilities.takeIf { it.isNotBlank() },
            )
        },
        onSelectAuto = { onSelectBssid(null) },
        onSelect = { onSelectBssid(it.device.bssid) },
        onAdd = onAddWifi,
        onEdit = onEditWifi,
        onDelete = { onDeleteWifi(it.device.bssid) },
    )
}
