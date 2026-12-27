package io.github.amahteru.locationspoofer.utils

import android.content.Context
import android.text.format.DateUtils

fun Context.formatDateTime(millis: Long): String =
    DateUtils.formatDateTime(
        this,
        millis,
        DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_MONTH,
    )
