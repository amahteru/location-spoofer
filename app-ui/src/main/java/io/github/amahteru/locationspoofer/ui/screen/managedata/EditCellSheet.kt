package io.github.amahteru.locationspoofer.ui.screen.managedata

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import io.github.amahteru.locationspoofer.data.db.CellDevice
import io.github.amahteru.locationspoofer.model.CellTower
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.AppBottomSheet
import io.github.amahteru.locationspoofer.ui.components.SingleChoiceSegmentedRow
import io.github.amahteru.locationspoofer.ui.components.SwitchListItem
import io.github.amahteru.locationspoofer.ui.components.listItemBleed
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
    var dbm by remember { mutableIntStateOf(initialItem?.dbm ?: -85) }
    var isRegistered by remember { mutableStateOf(initialItem?.isRegistered ?: true) }
    var isDesignated by remember { mutableStateOf(initialItem?.isDesignated ?: true) }
    val device =
        if (form == initialForm) initialItem?.device else form.toDevice(initialItem?.device)

    AppBottomSheet(
        title = stringResource(if (isEdit) R.string.edit_cell_title else R.string.new_cell_title),
        onDismiss = onDismiss,
        skipPartiallyExpanded = true,
    ) {
        Column(
            modifier =
                Modifier.weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .imePadding()
                    .padding(horizontal = AppSpacing.screenMargin),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
        ) {
            Text(
                text = stringResource(R.string.cell_type_label),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val types =
                listOf("LTE", "NR", "GSM", "WCDMA") +
                    listOfNotNull("CDMA".takeIf { initialForm.type == "CDMA" })
            SingleChoiceSegmentedRow(
                options = types,
                selected = { t -> form.type == t },
                onSelect = { t -> form = form.copy(type = t) },
            ) { t ->
                Text(text = t, maxLines = 1)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
                OutlinedTextField(
                    value = form.mcc,
                    onValueChange = { form = form.copy(mcc = it.digits()) },
                    label = { Text(stringResource(R.string.cell_mcc_label)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = form.mnc,
                    onValueChange = { form = form.copy(mnc = it.digits()) },
                    label = { Text(stringResource(R.string.cell_mnc_label)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
            }
            OutlinedTextField(
                value = form.area,
                onValueChange = { form = form.copy(area = it.digits()) },
                label = { Text(stringResource(R.string.cell_tac_label)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
                OutlinedTextField(
                    value = form.identity,
                    onValueChange = { form = form.copy(identity = it.digits()) },
                    label = { Text(stringResource(R.string.cell_ci_label)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1.2f),
                )
                OutlinedTextField(
                    value = form.pci,
                    onValueChange = { form = form.copy(pci = it.digits()) },
                    label = { Text(stringResource(R.string.cell_pci_label)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(0.8f),
                )
            }

            Text(
                text = stringResource(R.string.cell_dbm_label, dbm),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val options = listOf(-65 to "-65", -80 to "-80", -95 to "-95", -110 to "-110")
            SingleChoiceSegmentedRow(
                options = options,
                selected = { (lvl, _) -> dbm == lvl },
                onSelect = { (lvl, _) -> dbm = lvl },
            ) { (_, lbl) ->
                Text(text = lbl, maxLines = 1)
            }

            SwitchListItem(
                modifier = Modifier.listItemBleed(),
                title = stringResource(R.string.cell_is_registered_label),
                checked = isRegistered,
                onCheckedChange = { isRegistered = it },
            )
            SwitchListItem(
                modifier = Modifier.listItemBleed(),
                title = stringResource(R.string.designated_cell_badge),
                checked = isDesignated,
                onCheckedChange = { isDesignated = it },
            )
        }

        Button(
            onClick = {
                device?.let { onSave(EditableCellItem(it, dbm, isRegistered, isDesignated)) }
            },
            modifier =
                Modifier.fillMaxWidth()
                    .padding(
                        start = AppSpacing.screenMargin,
                        end = AppSpacing.screenMargin,
                        top = AppSpacing.lg,
                    ),
            enabled = device != null,
        ) {
            Text(stringResource(R.string.save_cell))
        }
    }
}

private data class CellForm(
    val type: String,
    val mcc: String,
    val mnc: String,
    val area: String,
    val identity: String,
    val pci: String,
)

private fun String.digits() = filter { it.isDigit() }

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
