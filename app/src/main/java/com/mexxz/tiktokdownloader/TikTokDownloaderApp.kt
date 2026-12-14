package com.mexxz.tiktokdownloader

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import com.mexxz.tiktokdownloader.core.CrashReporter
import com.mexxz.tiktokdownloader.core.HistoryRepository
import com.mexxz.tiktokdownloader.core.SettingsRepository
import com.mexxz.tiktokdownloader.core.TikTokExtractor
import com.mexxz.tiktokdownloader.core.TikTokHttpClient
import com.mexxz.tiktokdownloader.download.DownloadManager

class TikTokDownloaderApp : Application() {

    lateinit var settingsRepository: SettingsRepository
        private set

    lateinit var historyRepository: HistoryRepository
        private set

    lateinit var httpHelper: TikTokHttpClient
        private set

    lateinit var downloadManager: DownloadManager
        private set

    override fun onCreate() {
        super.onCreate()
        CrashReporter.install(this)
        settingsRepository = SettingsRepository(this)
        historyRepository = HistoryRepository(this)
        httpHelper = TikTokHttpClient { settingsRepository.settings.value.authCookies }
        TikTokExtractor.init(httpHelper)

        createNotificationChannels()
        downloadManager = DownloadManager(
            context = this,
            settingsRepository = settingsRepository,
            historyRepository = historyRepository,
            httpClient = httpHelper.client
        )
    }

    private fun createNotificationChannels() {
        val nm = getSystemService(NotificationManager::class.java) ?: return

        val progressChannel = NotificationChannel(
            DOWNLOAD_CHANNEL_ID,
            getString(R.string.download_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.download_channel_desc)
            setShowBadge(false)
        }

        val completedChannel = NotificationChannel(
            COMPLETED_CHANNEL_ID,
            getString(R.string.completed_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = getString(R.string.completed_channel_desc)
        }

        nm.createNotificationChannel(progressChannel)
        nm.createNotificationChannel(completedChannel)
    }

    companion object {
        const val DOWNLOAD_CHANNEL_ID = "ttdl_downloads"
        const val COMPLETED_CHANNEL_ID = "ttdl_completed"
    }
}
