package io.github.amahteru.locationspoofer.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities =
        [
            LocationRecord::class,
            LocationConnectedWifi::class,
            WifiDevice::class,
            LocationWifi::class,
            BluetoothDevice::class,
            LocationBluetooth::class,
            CellDevice::class,
            LocationCell::class,
            SavedRouteEntity::class,
            CollectionRouteRecord::class,
        ],
    version = 9,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun environmentDao(): EnvironmentDao

    abstract fun savedRouteDao(): SavedRouteDao
}
