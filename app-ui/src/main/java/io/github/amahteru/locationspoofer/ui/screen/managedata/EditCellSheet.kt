package io.github.amahteru.locationspoofer.ui.screen.managedata

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import io.github.amahteru.locationspoofer.data.db.CellDevice
import io.github.amahteru.locationspoofer.model.CellTower
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.FormBottomSheet
import io.github.amahteru.locationspoofer.ui.components.LabeledChoice
import io.github.amahteru.locationspoofer.ui.components.ListSection
import io.github.amahteru.locationspoofer.ui.components.SwitchItem
import io.github.amahteru.locationspoofer.ui.theme.AppSpacing

@Composable
fun EditCellSheet(
    initialItem: EditableCellItem?,
    onDismiss: () -> Unit,
    onSave: (EditableCellItem) -> Unit,
) {
    val isEdit = initialItem != null
    val initialForm = remember { initialItem?.device.toForm() }
    var form by remember { mutableStateOf(initialForm) }
    var dbm by remember { mutableIntStateOf(initialItem?.dbm ?: -80) }
    var isRegistered by remember { mutableStateOf(initialItem?.isRegistered ?: true) }
    var isDesignated by remember { mutableStateOf(initialItem?.isDesignated ?: true) }
    val device =
        if (form == initialForm) initialItem?.device else form.toDevice(initialItem?.device)

    FormBottomSheet(
        title = stringResource(if (isEdit) R.string.edit_cell_title else R.string.add_cell_btn),
        confirmText = stringResource(R.string.save),
        confirmEnabled = device != null,
        onConfirm = {
            device?.let { onSave(EditableCellItem(it, dbm, isRegistered, isDesignated)) }
        },
        onDismiss = onDismiss,
    ) {
        LabeledChoice(
            label = stringResource(R.string.cell_type_label),
            options =
                (listOf("LTE", "NR", "GSM", "WCDMA") +
                        listOfNotNull("CDMA".takeIf { initialForm.type == "CDMA" }))
                    .map { it to it },
            selected = form.type,
            onSelect = { form = form.copy(type = it) },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
            DigitsField(R.string.cell_mcc_label, form.mcc, Modifier.weight(1f)) {
                form = form.copy(mcc = it)
            }
            DigitsField(R.string.cell_mnc_label, form.mnc, Modifier.weight(1f)) {
                form = form.copy(mnc = it)
            }
        }
        DigitsField(R.string.cell_tac_label, form.area, Modifier.fillMaxWidth()) {
            form = form.copy(area = it)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
            DigitsField(R.string.cell_ci_label, form.identity, Modifier.weight(1.2f)) {
                form = form.copy(identity = it)
            }
            DigitsField(R.string.cell_pci_label, form.pci, Modifier.weight(0.8f)) {
                form = form.copy(pci = it)
            }
        }

        LabeledChoice(
            label = stringResource(R.string.wifi_level_label, dbm),
            options = listOf(-65 to "-65", -80 to "-80", -95 to "-95", -110 to "-110"),
            selected = dbm,
            onSelect = { dbm = it },
        )

        ListSection {
            item { shapes ->
                SwitchItem(
                    shapes = shapes,
                    title = stringResource(R.string.cell_is_registered_label),
                    checked = isRegistered,
                    onCheckedChange = { isRegistered = it },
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

@Composable
private fun DigitsField(
    @StringRes label: Int,
    value: String,
    modifier: Modifier,
    onValueChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { text -> onValueChange(text.filter { it.isDigit() }) },
        label = { Text(stringResource(label)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier,
    )
}

private data class CellForm(
    val type: String,
    val mcc: String,
    val mnc: String,
    val area: String,
    val identity: String,
    val pci: String,
)

private fun CellDevice?.toForm(): CellForm {
    if (this == null) return CellForm("LTE", "", "", "", "", "")
    val type = CellTower.normalizeType(type)
    return CellForm(
        type = type,
        mcc = mcc.toString(),
        mnc = mnc.toString(),
        area = (if (tac > 0) tac else lac).toString(),
        identity =
            when {
                type == "NR" && nci > 0 -> nci
                ci > 0 -> ci
                else -> cid
            }.toString(),
        pci = (if (type == "WCDMA" && psc > 0) psc else pci).toString(),
    )
}

private fun CellForm.toDevice(original: CellDevice?): CellDevice? {
    val mcc = mcc.toIntOrNull()?.takeIf { it > 0 } ?: return null
    val mnc = mnc.toIntOrNull() ?: return null
    if (type == "CDMA") return original?.copy(mcc = mcc, mnc = mnc)?.withIdentityKey()
    val area = area.toIntOrNull()?.takeIf { it > 0 } ?: return null
    val identity =
        identity.toLongOrNull()?.takeIf {
            it in 1..if (type == "NR") MAX_NCI else Int.MAX_VALUE.toLong()
        } ?: return null
    val code = pci.toIntOrNull() ?: 0
    val legacy = type == "GSM" || type == "WCDMA"
    val cellId = if (type == "NR") 0 else identity.toInt()
    return CellDevice(
            cellKey = "",
            type = type,
            mcc = mcc,
            mnc = mnc,
            tac = if (legacy) 0 else area,
            ci = if (legacy) 0 else cellId,
            pci = if (type == "WCDMA") 0 else code,
            lac = if (legacy) area else 0,
            cid = if (legacy) cellId else 0,
            psc = if (type == "WCDMA") code else 0,
            nci = if (type == "NR") identity else 0,
        )
        .withIdentityKey()
}

private const val MAX_NCI = 68_719_476_735L
