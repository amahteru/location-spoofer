package io.github.amahteru.locationspoofer.ui.screen.managedata

data class EditableWifiItem(
    val bssid: String,
    val ssid: String,
    val frequency: Int,
    val level: Int,
    val capabilities: String,
    val vendor: String,
    val isConnected: Boolean,
    val isDesignated: Boolean,
)

data class EditableCellItem(
    val cellKey: String,
    val type: String,
    val mcc: Int,
    val mnc: Int,
    val tac: Int,
    val ci: Int,
    val pci: Int,
    val lac: Int,
    val cid: Int,
    val psc: Int,
    val nci: Long,
    val networkId: Int,
    val systemId: Int,
    val basestationId: Int,
    val dbm: Int,
    val isRegistered: Boolean,
    val isDesignated: Boolean,
)

data class EditableBluetoothItem(
    val address: String,
    val name: String,
    val scanRecordHex: String,
    val rssi: Int,
    val isDesignated: Boolean,
)

enum class EditDataTab {
    WIFI,
    CELL,
    BLUETOOTH,
}
