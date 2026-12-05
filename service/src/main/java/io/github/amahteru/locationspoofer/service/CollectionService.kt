package io.github.amahteru.locationspoofer.service

import android.annotation.SuppressLint
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.PowerManager

class CollectionService : Service() {
    private var wakeLock: PowerManager.WakeLock? = null

    @SuppressLint("WakelockTimeout")
    override fun onCreate() {
        super.onCreate()
        isRunning = true
        createServiceChannel(CHANNEL_ID, R.string.collection_service_channel_name)
        wakeLock =
            getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "LocationSpoofer:Collection")
                .apply { acquire() }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(
            NOTIFICATION_ID,
            serviceNotification(CHANNEL_ID, launchPendingIntent())
                .setContentTitle(getString(R.string.collection_notification_title))
                .build(),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
        )
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        isRunning = false
        wakeLock?.release()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val NOTIFICATION_ID = 1002
        private const val CHANNEL_ID = "CollectionServiceChannel"

        @Volatile
        var isRunning = false
            private set
    }
}
