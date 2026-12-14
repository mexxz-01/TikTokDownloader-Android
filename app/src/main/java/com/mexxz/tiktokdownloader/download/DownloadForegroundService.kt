package com.mexxz.tiktokdownloader.download

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.mexxz.tiktokdownloader.MainActivity
import com.mexxz.tiktokdownloader.R
import com.mexxz.tiktokdownloader.TikTokDownloaderApp
import java.util.concurrent.atomic.AtomicBoolean

class DownloadForegroundService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            when (intent?.action) {
                ACTION_CANCEL_ALL -> {
                    (application as? TikTokDownloaderApp)?.downloadManager?.cancelAll()
                    stopSafely()
                    return START_NOT_STICKY
                }
                ACTION_STOP -> {
                    stopSafely()
                    return START_NOT_STICKY
                }
                else -> {
                    val activeCount = intent?.getIntExtra(EXTRA_ACTIVE_COUNT, 1) ?: 1
                    val title = intent?.getStringExtra(EXTRA_TITLE) ?: "Downloading TikTok media..."
                    val detail = intent?.getStringExtra(EXTRA_DETAIL) ?: "Working in background..."
                    val progress = intent?.getIntExtra(EXTRA_PROGRESS, -1) ?: -1
                    val notification = buildProgressNotification(this, title, detail, activeCount, progress)

                    startForeground(
                        NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                    )
                    isForegroundRunning.set(true)
                    acquireWakeLock()
                }
            }
        } catch (_: Throwable) {
            isForegroundRunning.set(false)
            runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
            runCatching { stopSelf() }
        }
        return START_NOT_STICKY
    }

    private fun stopSafely() {
        isForegroundRunning.set(false)
        releaseWakeLock()
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        runCatching { stopSelf() }
    }

    override fun onDestroy() {
        isForegroundRunning.set(false)
        releaseWakeLock()
        super.onDestroy()
    }

    private fun acquireWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) return
            val pm = getSystemService(PowerManager::class.java) ?: return
            wakeLock = pm.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "TikTokDownloader:BackgroundDownload"
            ).apply {
                setReferenceCounted(false)
                acquire(30 * 60 * 1000L)
            }
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        }
        wakeLock = null
    }

    companion object {
        private const val NOTIFICATION_ID = 4110
        private const val ACTION_START_OR_UPDATE = "com.mexxz.tiktokdownloader.ACTION_UPDATE_FG"
        private const val ACTION_STOP = "com.mexxz.tiktokdownloader.ACTION_STOP_FG"
        private const val ACTION_CANCEL_ALL = "com.mexxz.tiktokdownloader.ACTION_CANCEL_ALL"
        private const val EXTRA_ACTIVE_COUNT = "active_count"
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_DETAIL = "detail"
        private const val EXTRA_PROGRESS = "progress"

        private val isForegroundRunning = AtomicBoolean(false)

        private fun buildProgressNotification(
            context: Context,
            title: String,
            detail: String,
            activeCount: Int,
            progress: Int
        ): Notification {
            val openIntent = PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val cancelIntent = PendingIntent.getService(
                context,
                1,
                Intent(context, DownloadForegroundService::class.java).apply {
                    action = ACTION_CANCEL_ALL
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val contentText = buildString {
                if (activeCount > 1) append("[$activeCount active] ")
                append(detail)
                if (progress in 0..100) append(" • $progress%")
            }

            return NotificationCompat.Builder(context, TikTokDownloaderApp.DOWNLOAD_CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle(title)
                .setContentText(contentText)
                .setSubText(context.getString(R.string.watermark_text))
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(openIntent)
                .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Cancel", cancelIntent)
                .apply {
                    if (progress in 0..100) {
                        setProgress(100, progress, false)
                    } else {
                        setProgress(0, 0, true)
                    }
                }
                .build()
        }

        fun update(
            context: Context,
            activeCount: Int,
            title: String,
            detail: String,
            progress: Int
        ) {
            if (isForegroundRunning.get()) {
                runCatching {
                    val nm = context.getSystemService(NotificationManager::class.java)
                    val notif = buildProgressNotification(context, title, detail, activeCount, progress)
                    nm?.notify(NOTIFICATION_ID, notif)
                }
                return
            }

            val intent = Intent(context, DownloadForegroundService::class.java).apply {
                action = ACTION_START_OR_UPDATE
                putExtra(EXTRA_ACTIVE_COUNT, activeCount)
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_DETAIL, detail)
                putExtra(EXTRA_PROGRESS, progress)
            }
            runCatching {
                context.startForegroundService(intent)
            }.onFailure {
                runCatching {
                    val nm = context.getSystemService(NotificationManager::class.java)
                    val notif = buildProgressNotification(context, title, detail, activeCount, progress)
                    nm?.notify(NOTIFICATION_ID, notif)
                }
            }
        }

        fun stop(context: Context) {
            if (!isForegroundRunning.getAndSet(false)) {
                runCatching {
                    context.getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID)
                }
                return
            }
            runCatching {
                context.stopService(Intent(context, DownloadForegroundService::class.java))
            }
            runCatching {
                context.getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID)
            }
        }

        fun notifyFinished(
            context: Context,
            taskId: String,
            title: String,
            success: Boolean,
            detail: String,
            uriString: String?,
            mimeType: String
        ) {
            runCatching {
                val nm = context.getSystemService(NotificationManager::class.java) ?: return
                val tapIntent = if (success && !uriString.isNullOrBlank()) {
                    Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(Uri.parse(uriString), mimeType)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                } else {
                    Intent(context, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    }
                }
                val pending = PendingIntent.getActivity(
                    context,
                    taskId.hashCode(),
                    tapIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val notif = NotificationCompat.Builder(context, TikTokDownloaderApp.COMPLETED_CHANNEL_ID)
                    .setSmallIcon(
                        if (success) android.R.drawable.stat_sys_download_done
                        else android.R.drawable.stat_notify_error
                    )
                    .setContentTitle(if (success) "Saved: $title" else "Failed: $title")
                    .setContentText(detail)
                    .setSubText(context.getString(R.string.watermark_text))
                    .setAutoCancel(true)
                    .setContentIntent(pending)
                    .build()
                nm.notify(taskId.hashCode(), notif)
            }
        }

        fun notifyUpdateAvailable(context: Context, version: String, apkName: String) {
            runCatching {
                val nm = context.getSystemService(NotificationManager::class.java) ?: return
                val tapIntent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val pending = PendingIntent.getActivity(
                    context,
                    9922,
                    tapIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val notif = NotificationCompat.Builder(context, TikTokDownloaderApp.COMPLETED_CHANNEL_ID)
                    .setSmallIcon(android.R.drawable.stat_sys_download)
                    .setContentTitle("New Update Found: v$version")
                    .setContentText("Tap to download & install $apkName")
                    .setSubText(context.getString(R.string.watermark_text))
                    .setAutoCancel(true)
                    .setContentIntent(pending)
                    .build()
                nm.notify(9922, notif)
            }
        }
    }
}
