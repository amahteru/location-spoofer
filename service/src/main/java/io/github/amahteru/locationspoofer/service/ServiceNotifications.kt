package io.github.amahteru.locationspoofer.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import androidx.annotation.StringRes
import androidx.core.app.NotificationCompat

internal fun Service.createServiceChannel(
    id: String,
    @StringRes name: Int,
    description: String? = null,
) {
    val channel =
        NotificationChannel(id, getString(name), NotificationManager.IMPORTANCE_LOW).apply {
            this.description = description
            setShowBadge(false)
        }
    getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
}

internal fun Service.launchPendingIntent(): PendingIntent =
    PendingIntent.getActivity(
        this,
        0,
        (packageManager.getLaunchIntentForPackage(packageName) ?: Intent()).setFlags(
            Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        ),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

internal fun Service.serviceNotification(
    channelId: String,
    contentIntent: PendingIntent,
): NotificationCompat.Builder =
    NotificationCompat.Builder(this, channelId)
        .setSmallIcon(android.R.drawable.ic_menu_mylocation)
        .setContentIntent(contentIntent)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setCategory(NotificationCompat.CATEGORY_SERVICE)
        .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
