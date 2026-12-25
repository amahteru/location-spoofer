package io.github.amahteru.locationspoofer.ui.screen.settings

import android.annotation.SuppressLint
import android.content.Intent
import android.provider.Settings
import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AppSettingsAlt
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.AppSnackbar
import io.github.amahteru.locationspoofer.ui.components.ListSection
import io.github.amahteru.locationspoofer.ui.components.NavigationItem
import io.github.amahteru.locationspoofer.ui.components.ShapeBadge
import io.github.amahteru.locationspoofer.ui.components.SubPage

@SuppressLint("BatteryLife")
@Composable
fun BackgroundKeepAliveScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val packageUri = "package:${context.packageName}".toUri()

    // 有的系统缺少其中某个设置页，依次尝试，全都打不开才提示。
    fun open(@StringRes failedMessage: Int, vararg intents: Intent) {
        val opened = intents.any { runCatching { context.startActivity(it) }.isSuccess }
        if (!opened) AppSnackbar.show(resources.getString(failedMessage), long = true)
    }

    SubPage(title = stringResource(R.string.background_keep_alive_title), onBack = onClose) {
        ListSection {
            item { shapes ->
                NavigationItem(
                    shapes = shapes,
                    title = stringResource(R.string.ignore_battery_optimizations_title),
                    summary = stringResource(R.string.ignore_battery_optimizations_desc),
                    onClick = {
                        open(
                            R.string.open_battery_opt_failed,
                            Intent(
                                Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                packageUri,
                            ),
                            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
                        )
                    },
                ) {
                    ShapeBadge(Icons.Rounded.BatteryChargingFull)
                }
            }
            item { shapes ->
                NavigationItem(
                    shapes = shapes,
                    title = stringResource(R.string.app_info_settings_title),
                    summary = stringResource(R.string.app_info_settings_desc),
                    onClick = {
                        open(
                            R.string.open_app_info_failed,
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri),
                        )
                    },
                ) {
                    ShapeBadge(Icons.Rounded.AppSettingsAlt)
                }
            }
        }
    }
}
