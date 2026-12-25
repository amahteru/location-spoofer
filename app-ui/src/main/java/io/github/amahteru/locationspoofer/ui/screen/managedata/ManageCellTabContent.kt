package io.github.amahteru.locationspoofer.ui.screen.managedata

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.LabelTone

@Composable
fun ManageCellTabContent(
    cellList: List<EditableCellItem>,
    selectedCellKey: String?,
    onSelectCellKey: (String?) -> Unit,
    onAddCell: () -> Unit,
    onEditCell: (EditableCellItem) -> Unit,
    onDeleteCell: (String) -> Unit,
) {
    val designatedLabel = stringResource(R.string.designated_cell_badge)
    val registeredLabel = stringResource(R.string.registered_cell_badge)
    DesignatedDeviceList(
        title = stringResource(R.string.manage_cell_list_title),
        addLabel = stringResource(R.string.add_cell_btn),
        autoLabel = stringResource(R.string.no_designated_cell),
        emptyText = stringResource(R.string.no_cell_data_in_record),
        items = cellList,
        isSelected = { selectedCellKey?.equals(it.device.cellKey, ignoreCase = true) == true },
        headline = { "${it.device.type.uppercase()} • MCC:${it.device.mcc} MNC:${it.device.mnc}" },
        badges = { cell ->
            buildList {
                if (selectedCellKey?.equals(cell.device.cellKey, ignoreCase = true) == true)
                    add(DeviceBadge(designatedLabel, LabelTone.Primary))
                if (cell.isRegistered) add(DeviceBadge(registeredLabel, LabelTone.Warning))
            }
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
        onSelectAuto = { onSelectCellKey(null) },
        onSelect = { onSelectCellKey(it.device.cellKey) },
        onAdd = onAddCell,
        onEdit = onEditCell,
        onDelete = { onDeleteCell(it.device.cellKey) },
    )
}
