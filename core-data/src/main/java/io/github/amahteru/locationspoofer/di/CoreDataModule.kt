package io.github.amahteru.locationspoofer.di

import io.github.amahteru.locationspoofer.data.db.AppDatabase
import io.github.amahteru.locationspoofer.data.motion.ConfigMotionSink
import io.github.amahteru.locationspoofer.data.motion.MotionController
import io.github.amahteru.locationspoofer.data.repository.LocationRepository
import io.github.amahteru.locationspoofer.data.repository.SettingsRepository
import io.github.amahteru.locationspoofer.data.repository.WifiRepository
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
    single { WifiRepository(get()) }

    single { LocationRepository(get(), get(), get(), get(), get()) }
    single { SettingsRepository(get()) }
    single {
        val config = get<ConfigManager>()
        MotionController(
                sink = ConfigMotionSink(get(), config),
                realismParams = config::realismParams,
            )
            .apply { config.desiredConfig()?.takeIf { it.active }?.let(::restore) }
    }

    single { AppDatabase.getDatabase(androidContext()) }
    single { get<AppDatabase>().environmentDao() }
    single { get<AppDatabase>().savedRouteDao() }
}
