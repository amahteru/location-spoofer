package io.github.amahteru.locationspoofer.di

import androidx.room.Room
import io.github.amahteru.locationspoofer.data.db.AppDatabase
import io.github.amahteru.locationspoofer.data.motion.ConfigMotionSink
import io.github.amahteru.locationspoofer.data.motion.MotionController
import io.github.amahteru.locationspoofer.data.repository.LocationRepository
import io.github.amahteru.locationspoofer.utils.*
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

val coreDataModule = module {
    single { RootManager() }
    single { ConfigManager(androidContext(), get()) }
    single { LSPosedManager() }
    single { SettingsManager(androidContext()) }
    single { EnvironmentScanner(androidContext()) }

    single { WigleClient() }
    single { OpenCellIdClient() }

    single { LocationRepository(get(), get(), get(), get(), get()) }
    single {
        val config = get<ConfigManager>()
        MotionController(
                sink = ConfigMotionSink(get(), config),
                realismParams = config::realismParams,
            )
            .apply { config.desiredConfig()?.takeIf { it.active }?.let(::restore) }
    }

    single {
        Room.databaseBuilder(androidContext(), AppDatabase::class.java, "environment_database")
            .fallbackToDestructiveMigration(dropAllTables = true)
            .build()
    }
    single { get<AppDatabase>().environmentDao() }
    single { get<AppDatabase>().savedRouteDao() }
}
