package io.github.amahteru.locationspoofer.ui.screen.managedata

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.LabelTone

fun LazyListScope.wifiItems(
    items: List<EditableWifiItem>,
    onSelect: (String?) -> Unit,
    onAdd: () -> Unit,
    onEdit: (EditableWifiItem) -> Unit,
    onDelete: (String) -> Unit,
) =
    deviceItems(
        title = R.string.manage_wifi_list_title,
        addLabel = R.string.add_wifi_btn,
        autoLabel = R.string.no_designated_wifi,
        emptyText = R.string.no_wifi_data_in_record,
        items = items,
        id = { it.device.bssid },
        isSelected = { it.isDesignated },
        headline = { it.device.ssid.ifBlank { "<Hidden SSID>" } },
        badges = { wifi ->
            listOfNotNull(
                DeviceBadge(R.string.designated_simulation_badge, LabelTone.Primary).takeIf {
                    wifi.isDesignated
                },
                DeviceBadge(R.string.connected_wifi_badge, LabelTone.Success).takeIf {
                    wifi.connected != null
                },
            )
        },
        details = { wifi ->
            listOfNotNull(
                "${wifi.device.bssid}  •  ${wifi.level} dBm  •  ${wifi.device.frequency} MHz",
                wifi.device.capabilities.takeIf { it.isNotBlank() },
            )
        },
        onSelect = onSelect,
        onAdd = onAdd,
        onEdit = onEdit,
        onDelete = onDelete,
    )
