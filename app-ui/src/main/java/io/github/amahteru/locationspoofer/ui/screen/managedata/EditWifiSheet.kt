package io.github.amahteru.locationspoofer.ui.screen.managedata

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.AppBottomSheet
import io.github.amahteru.locationspoofer.ui.components.SingleChoiceSegmentedRow
import io.github.amahteru.locationspoofer.ui.components.SwitchListItem
import io.github.amahteru.locationspoofer.ui.components.listItemBleed
import io.github.amahteru.locationspoofer.ui.theme.AppSpacing
import java.util.Locale

@Composable
fun EditWifiSheet(
    initialItem: EditableWifiItem?,
    onDismiss: () -> Unit,
    onSave: (EditableWifiItem) -> Unit,
) {
    val isEdit = initialItem != null
    var ssid by remember { mutableStateOf(initialItem?.ssid ?: "") }
    var bssid by remember { mutableStateOf(initialItem?.bssid ?: "") }
    var level by remember { mutableIntStateOf(initialItem?.level ?: -55) }
    var frequency by remember { mutableIntStateOf(initialItem?.frequency ?: 5180) }
    var capabilities by remember {
        mutableStateOf(initialItem?.capabilities ?: "[WPA2-PSK-CCMP][RSN]")
    }
    var vendor by remember { mutableStateOf(initialItem?.vendor ?: "") }
    var isConnected by remember { mutableStateOf(initialItem?.isConnected ?: false) }
    var isDesignated by remember { mutableStateOf(initialItem?.isDesignated ?: true) }

    AppBottomSheet(
        title = stringResource(if (isEdit) R.string.edit_wifi_title else R.string.new_wifi_title),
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
            OutlinedTextField(
                value = ssid,
                onValueChange = { ssid = it },
                label = { Text(stringResource(R.string.wifi_ssid_label)) },
                placeholder = { Text(stringResource(R.string.wifi_ssid_hint)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = bssid,
                onValueChange = { bssid = it.uppercase() },
                label = { Text(stringResource(R.string.wifi_bssid_label)) },
                placeholder = { Text(stringResource(R.string.wifi_bssid_hint)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Text(
                text = stringResource(R.string.wifi_level_label, level),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val levelOptions = listOf(-40 to "-40", -55 to "-55", -70 to "-70", -85 to "-85")
            SingleChoiceSegmentedRow(
                options = levelOptions,
                selected = { (v, _) -> level == v },
                onSelect = { (v, _) -> level = v },
            ) { (_, lbl) ->
                Text(text = lbl, maxLines = 1)
            }

            Text(
                text = stringResource(R.string.wifi_freq_label),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val freqOptions = listOf(2412 to "2.4G", 5180 to "5G", 5745 to "5.8G")
            SingleChoiceSegmentedRow(
                options = freqOptions,
                selected = { (v, _) -> frequency == v },
                onSelect = { (v, _) -> frequency = v },
            ) { (_, lbl) ->
                Text(text = lbl, maxLines = 1)
            }

            OutlinedTextField(
                value = capabilities,
                onValueChange = { capabilities = it },
                label = { Text(stringResource(R.string.wifi_capabilities_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                listOf("[WPA2-PSK-CCMP][RSN]" to "WPA2", "[WPA3-SAE]" to "WPA3", "[ESS]" to "OPEN")
                    .forEach { (cap, tag) ->
                        FilterChip(
                            selected = capabilities == cap,
                            onClick = { capabilities = cap },
                            label = { Text(tag) },
                        )
                    }
            }

            SwitchListItem(
                modifier = Modifier.listItemBleed(),
                title = stringResource(R.string.wifi_is_connected_label),
                checked = isConnected,
                onCheckedChange = { isConnected = it },
            )
            SwitchListItem(
                modifier = Modifier.listItemBleed(),
                title = stringResource(R.string.designated_simulation_badge),
                checked = isDesignated,
                onCheckedChange = { isDesignated = it },
            )
        }

        Button(
            onClick = {
                val finalBssid = bssid.ifBlank {
                    String.format(
                        Locale.US,
                        "02:00:00:%02X:%02X:%02X",
                        (0..255).random(),
                        (0..255).random(),
                        (0..255).random(),
                    )
                }
                val finalSsid = ssid.ifBlank { "Mock_WiFi" }
                onSave(
                    EditableWifiItem(
                        bssid = finalBssid,
                        ssid = finalSsid,
                        frequency = frequency,
                        level = level,
                        capabilities = capabilities,
                        vendor = vendor,
                        isConnected = isConnected,
                        isDesignated = isDesignated,
                    )
                )
            },
            modifier =
                Modifier.fillMaxWidth()
                    .padding(
                        start = AppSpacing.screenMargin,
                        end = AppSpacing.screenMargin,
                        top = AppSpacing.lg,
                    ),
        ) {
            Text(stringResource(R.string.save_wifi))
        }
    }
}
