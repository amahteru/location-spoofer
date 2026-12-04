package io.github.amahteru.locationspoofer.utils

import android.content.Context
import io.github.amahteru.locationspoofer.data.model.AppInfoItem

class LSPosedManager {
    fun getHookedApps(context: Context): List<AppInfoItem> {
        val scope = XposedModuleStatus.mService?.scope ?: emptyList()
        val pm = context.packageManager
        return scope
            .mapNotNull { pkg ->
                try {
                    val info = pm.getApplicationInfo(pkg, 0)
                    AppInfoItem(pkg, pm.getApplicationLabel(info).toString())
                } catch (e: Exception) {
                    AppInfoItem(pkg, pkg)
                }
            }
            .sortedBy { it.appName }
    }
}
