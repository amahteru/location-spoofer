package io.github.amahteru.locationspoofer.ui.screen.managedata

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.LabelTone

fun LazyListScope.cellItems(
    items: List<EditableCellItem>,
    onSelect: (String?) -> Unit,
    onAdd: () -> Unit,
    onEdit: (EditableCellItem) -> Unit,
    onDelete: (String) -> Unit,
) =
    deviceItems(
        title = R.string.manage_cell_list_title,
        addLabel = R.string.add_cell_btn,
        autoLabel = R.string.no_designated_cell,
        emptyText = R.string.no_cell_data_in_record,
        items = items,
        id = { it.device.cellKey },
        isSelected = { it.isDesignated },
        headline = { "${it.device.type.uppercase()} • MCC:${it.device.mcc} MNC:${it.device.mnc}" },
        badges = { cell ->
            listOfNotNull(
                DeviceBadge(R.string.designated_cell_badge, LabelTone.Primary).takeIf {
                    cell.isDesignated
                },
                DeviceBadge(R.string.registered_cell_badge, LabelTone.Warning).takeIf {
                    cell.isRegistered
                },
            )
        },
        details = { cell ->
            val device = cell.device
            listOf(
                when (device.type.uppercase()) {
                    "LTE" ->
                        "TAC: ${device.tac}  •  CI: ${device.ci}  •  PCI: ${device.pci}  •  ${cell.dbm} dBm"
                    "NR" ->
                        "TAC: ${device.tac}  •  NCI: ${device.nci}  •  PCI: ${device.pci}  •  ${cell.dbm} dBm"
                    "GSM" -> "LAC: ${device.lac}  •  CID: ${device.cid}  •  ${cell.dbm} dBm"
                    "WCDMA" ->
                        "LAC: ${device.lac}  •  CID: ${device.cid}  •  PSC: ${device.psc}  •  ${cell.dbm} dBm"
                    else -> "Key: ${device.cellKey}  •  ${cell.dbm} dBm"
                }
            )
        },
        onSelect = onSelect,
        onAdd = onAdd,
        onEdit = onEdit,
        onDelete = onDelete,
    )
