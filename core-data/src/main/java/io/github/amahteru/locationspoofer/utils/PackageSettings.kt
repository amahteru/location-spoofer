package io.github.amahteru.locationspoofer.utils

import android.content.Context
import android.content.Intent
import android.net.Uri

fun Context.packageSettingsIntent(action: String): Intent =
    Intent(action, Uri.fromParts("package", packageName, null))
