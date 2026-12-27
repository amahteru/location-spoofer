package io.github.amahteru.locationspoofer.utils

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.os.Environment
import androidx.core.net.toUri

class UpdateManager(private val context: Context) {
    private val dm = context.getSystemService(DownloadManager::class.java)

    fun downloadApk(url: String, fileName: String, description: String): Long {
        val request =
            DownloadManager.Request(url.toUri())
                .setTitle("LocationSpoofer $fileName")
                .setDescription(description)
                .setNotificationVisibility(
                    DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
                )
                .setDestinationInExternalFilesDir(
                    context,
                    Environment.DIRECTORY_DOWNLOADS,
                    fileName,
                )
                .setAllowedOverMetered(true)
                .setAllowedOverRoaming(true)
        return dm.enqueue(request)
    }

    fun getDownloadState(downloadId: Long): Pair<Int, Int> =
        dm.query(DownloadManager.Query().setFilterById(downloadId)).use { cursor ->
            if (cursor == null || !cursor.moveToFirst()) return DownloadManager.STATUS_FAILED to 0
            fun column(name: String) = cursor.getColumnIndexOrThrow(name)
            val downloaded = cursor.getLong(column(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
            val total = cursor.getLong(column(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
            cursor.getInt(column(DownloadManager.COLUMN_STATUS)) to
                if (total > 0) (downloaded * 100 / total).toInt() else 0
        }

    fun installApk(downloadId: Long) {
        val uri = dm.getUriForDownloadedFile(downloadId) ?: return
        val intent =
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION
            }
        context.startActivity(intent)
    }

    fun cancelDownload(downloadId: Long) {
        dm.remove(downloadId)
    }
}
