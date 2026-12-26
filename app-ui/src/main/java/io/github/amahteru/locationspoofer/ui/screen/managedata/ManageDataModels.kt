package io.github.amahteru.locationspoofer.ui.screen.managedata

import io.github.amahteru.locationspoofer.data.db.BluetoothDevice
import io.github.amahteru.locationspoofer.data.db.CellDevice
import io.github.amahteru.locationspoofer.data.db.LocationConnectedWifi
import io.github.amahteru.locationspoofer.data.db.WifiDevice
import java.util.Locale

data class EditableWifiItem(
    val device: WifiDevice,
    val level: Int,
    val connected: LocationConnectedWifi?,
    val isDesignated: Boolean,
)

data class EditableCellItem(
    val device: CellDevice,
    val dbm: Int,
    val isRegistered: Boolean,
    val isDesignated: Boolean,
)

data class EditableBluetoothItem(
    val device: BluetoothDevice,
    val rssi: Int,
    val isDesignated: Boolean,
)

enum class EditDataTab {
    Wifi,
    Cell,
    Bluetooth,
}

internal fun editedAddress(input: String, original: String?): String {
    val address = input.trim().uppercase(Locale.US)
    return when {
        address.isEmpty() -> original ?: randomAddress()
        address.equals(original, ignoreCase = true) -> original!!
        else -> address
    }
}

private fun randomAddress(): String =
    List(3) { (0..255).random() }.joinToString(":", "02:00:00:") { "%02X".format(Locale.US, it) }
