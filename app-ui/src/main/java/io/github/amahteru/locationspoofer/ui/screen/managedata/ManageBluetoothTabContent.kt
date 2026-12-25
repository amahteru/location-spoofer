package io.github.amahteru.locationspoofer.ui.screen.managedata

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.LabelTone

fun LazyListScope.bluetoothItems(
    items: List<EditableBluetoothItem>,
    onSelect: (String?) -> Unit,
    onAdd: () -> Unit,
    onEdit: (EditableBluetoothItem) -> Unit,
    onDelete: (String) -> Unit,
) =
    deviceItems(
        title = R.string.manage_bt_list_title,
        addLabel = R.string.add_bt_btn,
        autoLabel = R.string.no_designated_bt,
        emptyText = R.string.no_bt_data_in_record,
        items = items,
        id = { it.device.address },
        isSelected = { it.isDesignated },
        headline = { it.device.name.ifBlank { "<Unknown Device>" } },
        badges = { bt ->
            listOfNotNull(
                DeviceBadge(R.string.designated_bt_badge, LabelTone.Primary).takeIf {
                    bt.isDesignated
                }
            )
        },
        details = { bt ->
            listOfNotNull(
                "${bt.device.address}  •  ${bt.rssi} dBm",
                bt.device.scanRecordHex.takeIf { it.isNotBlank() }?.let { "Hex: $it" },
            )
        },
        onSelect = onSelect,
        onAdd = onAdd,
        onEdit = onEdit,
        onDelete = onDelete,
    )
