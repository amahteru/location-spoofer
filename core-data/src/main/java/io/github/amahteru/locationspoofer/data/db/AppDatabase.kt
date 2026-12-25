package io.github.amahteru.locationspoofer.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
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
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun environmentDao(): EnvironmentDao

    abstract fun savedRouteDao(): SavedRouteDao

    companion object {
        @Volatile private var cachedInstance: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return cachedInstance
                ?: synchronized(this) {
                    val instance =
                        Room.databaseBuilder(
                                context.applicationContext,
                                AppDatabase::class.java,
                                "environment_database",
                            )
                            .fallbackToDestructiveMigrationFrom(true, 1, 2, 3, 4, 5, 6, 7, 8)
                            .build()
                    cachedInstance = instance
                    instance
                }
        }
    }
}
