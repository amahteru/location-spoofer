package io.github.amahteru.locationspoofer

import android.app.Application
import android.util.Log
import com.amap.api.location.AMapLocationClient
import com.amap.api.maps.MapsInitializer
import com.amap.api.services.core.ServiceSettings
import com.google.android.libraries.places.api.Places
import io.github.amahteru.locationspoofer.di.appModules
import io.github.amahteru.locationspoofer.utils.ConfigManager
import io.github.amahteru.locationspoofer.utils.XposedModuleStatus
import io.github.libxposed.service.XposedService
import io.github.libxposed.service.XposedServiceHelper
import org.koin.android.ext.koin.androidContext
import org.koin.android.ext.koin.androidLogger
import org.koin.core.context.startKoin
import org.koin.java.KoinJavaComponent

class LocationApp : Application(), XposedServiceHelper.OnServiceListener {

    override fun onCreate() {
        super.onCreate()

        val prefs = getSharedPreferences("app_settings", MODE_PRIVATE)
        MapsInitializer.updatePrivacyShow(this, true, true)
        MapsInitializer.updatePrivacyAgree(this, true)
        ServiceSettings.updatePrivacyShow(this, true, true)
        ServiceSettings.updatePrivacyAgree(this, true)
        AMapLocationClient.updatePrivacyShow(this, true, true)
        AMapLocationClient.updatePrivacyAgree(this, true)

        val customApiKey = prefs.getString("amap_api_key", "")
        if (!customApiKey.isNullOrEmpty()) {
            MapsInitializer.setApiKey(customApiKey)
            AMapLocationClient.setApiKey(customApiKey)
            ServiceSettings.getInstance().setApiKey(customApiKey)
        }

        val baiduApiKey = prefs.getString("baidu_api_key", "")
        if (!baiduApiKey.isNullOrEmpty()) {
            com.baidu.mapapi.SDKInitializer.setApiKey(baiduApiKey)
        }

        try {
            com.baidu.mapapi.SDKInitializer.setAgreePrivacy(this, true)
            com.baidu.mapapi.SDKInitializer.setCoordType(com.baidu.mapapi.CoordType.GCJ02)
            com.baidu.mapapi.SDKInitializer.initialize(this)
        } catch (e: Exception) {
            Log.w("LocationSpoofer", "Baidu SDK init failed", e)
        }

        val googleApiKey = prefs.getString("google_api_key", "")
        if (!Places.isInitialized() && !googleApiKey.isNullOrBlank()) {
            try {
                Places.initializeWithNewPlacesApiEnabled(this, googleApiKey)
            } catch (e: Exception) {
                Log.w("LocationSpoofer", "Places init failed", e)
            }
        }

        startKoin {
            androidLogger()
            androidContext(this@LocationApp)
            modules(appModules)
        }

        KoinJavaComponent.get<ConfigManager>(ConfigManager::class.java)
        Thread {
            try {
                XposedServiceHelper.registerListener(this@LocationApp)
            } catch (e: Throwable) {
                Log.w("LocationSpoofer", "Xposed service listener registration failed", e)
            }
        }
            .start()
    }

    override fun onServiceBind(service: XposedService) {
        XposedModuleStatus.update(service)
    }

    override fun onServiceDied(service: XposedService) {
        XposedModuleStatus.clear(service)
    }
}
