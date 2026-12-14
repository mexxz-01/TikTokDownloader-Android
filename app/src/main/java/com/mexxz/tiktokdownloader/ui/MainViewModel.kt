package com.mexxz.tiktokdownloader.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mexxz.tiktokdownloader.TikTokDownloaderApp
import com.mexxz.tiktokdownloader.core.AppSettings
import com.mexxz.tiktokdownloader.core.AppUpdateInfo
import com.mexxz.tiktokdownloader.core.AppUpdater
import com.mexxz.tiktokdownloader.core.CrashReport
import com.mexxz.tiktokdownloader.core.CrashReporter
import com.mexxz.tiktokdownloader.core.DownloadContainer
import com.mexxz.tiktokdownloader.core.DownloadTask
import com.mexxz.tiktokdownloader.core.FileNameTemplate
import com.mexxz.tiktokdownloader.core.HistoryItem
import com.mexxz.tiktokdownloader.core.QueryResolver
import com.mexxz.tiktokdownloader.core.QueryResult
import com.mexxz.tiktokdownloader.core.QueryResultKind
import com.mexxz.tiktokdownloader.core.ThemeMode
import com.mexxz.tiktokdownloader.core.VideoDownloadDetails
import com.mexxz.tiktokdownloader.core.VideoDownloadOption
import com.mexxz.tiktokdownloader.core.VideoDownloadResolver
import com.mexxz.tiktokdownloader.core.VideoItem
import com.mexxz.tiktokdownloader.core.VideoQualityPreference
import com.mexxz.tiktokdownloader.core.formatBytes
import com.mexxz.tiktokdownloader.download.DownloadForegroundService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

sealed interface ActiveDialog {
    data class SingleSetup(val details: VideoDownloadDetails) : ActiveDialog
    data class MultipleSetup(val result: QueryResult) : ActiveDialog
    data object Settings : ActiveDialog
    data object AuthSetup : ActiveDialog
}

data class PermissionHealth(
    val notificationsGranted: Boolean = true,
    val storageGranted: Boolean = true,
    val batteryUnrestricted: Boolean = true
) {
    val allGranted: Boolean
        get() = notificationsGranted && storageGranted && batteryUnrestricted
}

data class ForceUpdateState(
    val isChecking: Boolean = false,
    val updateInfo: AppUpdateInfo? = null,
    val isDownloading: Boolean = false,
    val progress: Float = 0f,
    val bytesStatus: String = "",
    val downloadedApk: File? = null,
    val needsInstallPermission: Boolean = false,
    val errorMessage: String? = null
)

data class MainUiState(
    val query: String = "",
    val isResolving: Boolean = false,
    val statusBanner: String? = null,
    val errorMessage: String? = null,
    val activeDialog: ActiveDialog? = null,
    val activePlayerTask: DownloadTask? = null,
    val forceUpdate: ForceUpdateState = ForceUpdateState(),
    val pendingCrashReport: CrashReport? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as TikTokDownloaderApp
    private val settingsRepo = app.settingsRepository
    private val historyRepo = app.historyRepository
    private val downloadManager = app.downloadManager
    private val httpClient = app.httpHelper.client

    val settings: StateFlow<AppSettings> = settingsRepo.settings
    val tasks: StateFlow<List<DownloadTask>> = downloadManager.tasks
    val history: StateFlow<List<HistoryItem>> = historyRepo.history

    private val _uiState = MutableStateFlow(
        MainUiState(pendingCrashReport = CrashReporter.getPendingCrash(application))
    )
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    init {
        checkForUpdates(manual = false)
    }

    fun checkForUpdates(manual: Boolean = false) {
        if (_uiState.value.forceUpdate.isChecking || _uiState.value.forceUpdate.isDownloading) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    forceUpdate = it.forceUpdate.copy(isChecking = true, errorMessage = null),
                    statusBanner = if (manual) "Scanning GitHub for updates..." else it.statusBanner
                )
            }
            runCatching {
                AppUpdater.checkForUpdate(httpClient)
            }.onSuccess { info ->
                if (info != null) {
                    DownloadForegroundService.notifyUpdateAvailable(
                        context = app,
                        version = info.latestVersion,
                        apkName = info.apkName
                    )
                    _uiState.update {
                        it.copy(
                            activeDialog = null,
                            statusBanner = null,
                            forceUpdate = ForceUpdateState(
                                isChecking = false,
                                updateInfo = info
                            )
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            forceUpdate = it.forceUpdate.copy(isChecking = false),
                            statusBanner = if (manual) "You are on the latest version." else it.statusBanner
                        )
                    }
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        forceUpdate = it.forceUpdate.copy(isChecking = false),
                        errorMessage = if (manual) {
                            "Update check failed: ${err.message ?: "Network error"}"
                        } else it.errorMessage
                    )
                }
            }
        }
    }

    fun startForceUpdateDownload() {
        val info = _uiState.value.forceUpdate.updateInfo ?: return
        if (_uiState.value.forceUpdate.isDownloading) return

        val existingApk = _uiState.value.forceUpdate.downloadedApk
        if (existingApk != null && existingApk.exists()) {
            triggerApkInstall(existingApk)
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    forceUpdate = it.forceUpdate.copy(
                        isDownloading = true,
                        progress = 0f,
                        bytesStatus = "Starting download...",
                        errorMessage = null
                    )
                )
            }
            runCatching {
                AppUpdater.downloadUpdateApk(
                    context = app,
                    client = httpClient,
                    update = info
                ) { frac, downloaded, total ->
                    val status = if (total > 0) {
                        "${formatBytes(downloaded)} / ${formatBytes(total)}"
                    } else {
                        formatBytes(downloaded)
                    }
                    _uiState.update {
                        it.copy(
                            forceUpdate = it.forceUpdate.copy(
                                isDownloading = true,
                                progress = frac,
                                bytesStatus = status
                            )
                        )
                    }
                }
            }.onSuccess { apkFile ->
                _uiState.update {
                    it.copy(
                        forceUpdate = it.forceUpdate.copy(
                            isDownloading = false,
                            progress = 1f,
                            downloadedApk = apkFile,
                            bytesStatus = "Ready to install"
                        )
                    )
                }
                triggerApkInstall(apkFile)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        forceUpdate = it.forceUpdate.copy(
                            isDownloading = false,
                            errorMessage = err.message ?: "Failed to download APK"
                        )
                    )
                }
            }
        }
    }

    fun retryInstallIfPending() {
        val state = _uiState.value.forceUpdate
        val apk = state.downloadedApk ?: return
        if (state.needsInstallPermission && apk.exists() && AppUpdater.canInstallPackages(app)) {
            _uiState.update {
                it.copy(forceUpdate = it.forceUpdate.copy(needsInstallPermission = false))
            }
            AppUpdater.launchApkInstaller(app, apk)
        }
    }

    private fun triggerApkInstall(apkFile: File) {
        if (AppUpdater.canInstallPackages(app)) {
            _uiState.update {
                it.copy(forceUpdate = it.forceUpdate.copy(needsInstallPermission = false))
            }
            AppUpdater.launchApkInstaller(app, apkFile)
        } else {
            _uiState.update {
                it.copy(forceUpdate = it.forceUpdate.copy(needsInstallPermission = true))
            }
            app.startActivity(AppUpdater.requestInstallPermissionIntent(app))
        }
    }

    fun updateQuery(newQuery: String) {
        _uiState.update { it.copy(query = newQuery, errorMessage = null) }
    }

    fun submitQuery(overrideQuery: String? = null) {
        val raw = (overrideQuery ?: _uiState.value.query).trim()
        if (raw.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Paste a TikTok link or @username.") }
            return
        }
        if (overrideQuery != null) {
            _uiState.update { it.copy(query = raw) }
        }
        if (_uiState.value.isResolving) return

        viewModelScope.launch {
            CrashReporter.logBreadcrumb("QUERY", "Resolving: ${raw.take(80)}")
            _uiState.update { it.copy(isResolving = true, errorMessage = null, statusBanner = null) }
            runCatching {
                val result = QueryResolver.resolve(raw)
                if (result.videos.isEmpty()) {
                    error("No downloadable TikTok clips found for that query.")
                }
                if (result.kind == QueryResultKind.VIDEO && result.videos.size == 1) {
                    val details = VideoDownloadResolver.getDownloadDetails(result.videos.first())
                    if (details.options.isEmpty()) {
                        error("No compatible streams found for this TikTok.")
                    }
                    ActiveDialog.SingleSetup(details)
                } else {
                    ActiveDialog.MultipleSetup(result)
                }
            }.onSuccess { dialog ->
                CrashReporter.logBreadcrumb("QUERY", "Resolved ${raw.take(40)}")
                _uiState.update { it.copy(isResolving = false, activeDialog = dialog) }
            }.onFailure { err ->
                CrashReporter.logBreadcrumb("QUERY_ERR", "${err::class.java.simpleName}: ${err.message}")
                _uiState.update {
                    it.copy(
                        isResolving = false,
                        errorMessage = err.message ?: "Failed to resolve TikTok link."
                    )
                }
            }
        }
    }

    fun dismissDialog() {
        _uiState.update { it.copy(activeDialog = null) }
    }

    fun openSettings() {
        _uiState.update { it.copy(activeDialog = ActiveDialog.Settings) }
    }

    fun openAuthSetup() {
        _uiState.update { it.copy(activeDialog = ActiveDialog.AuthSetup) }
    }

    fun clearBanner() {
        _uiState.update { it.copy(errorMessage = null, statusBanner = null) }
    }

    fun startSingleDownload(
        video: VideoItem,
        option: VideoDownloadOption,
        customFileName: String,
        downloadSubtitles: Boolean,
        injectMetadata: Boolean
    ) {
        runCatching {
            settingsRepo.update {
                it.copy(
                    lastContainer = option.container,
                    shouldDownloadSubtitles = downloadSubtitles,
                    shouldInjectMetadata = injectMetadata
                )
            }
            val cleanStem = FileNameTemplate.sanitize(customFileName)
                .ifBlank { FileNameTemplate.sanitize(video.title).ifBlank { video.id } }
            val ext = if (option.photoUrls.isNotEmpty()) "jpg" else option.container.extension
            val cleanName = "$cleanStem.$ext"

            downloadManager.enqueueSingle(
                DownloadTask(
                    video = video,
                    container = option.container,
                    qualityLabel = option.qualityLabel,
                    fileName = cleanName,
                    option = option,
                    downloadSubtitles = downloadSubtitles,
                    injectMetadata = injectMetadata,
                    totalBytes = option.estimatedBytes
                )
            )
            _uiState.update {
                it.copy(
                    activeDialog = null,
                    query = "",
                    statusBanner = "Queued \"${video.title}\""
                )
            }
        }.onFailure { err ->
            _uiState.update {
                it.copy(
                    activeDialog = null,
                    errorMessage = err.message ?: "Unable to start download."
                )
            }
        }
    }

    fun startMultipleDownloads(
        videos: List<VideoItem>,
        container: DownloadContainer,
        qualityPreference: VideoQualityPreference,
        downloadSubtitles: Boolean
    ) {
        if (videos.isEmpty()) return
        val currentSettings = settingsRepo.settings.value
        settingsRepo.update {
            it.copy(
                lastContainer = container,
                lastQualityPreference = qualityPreference,
                shouldDownloadSubtitles = downloadSubtitles
            )
        }

        val total = videos.size
        val tasks = videos.mapIndexed { idx, video ->
            val fileName = FileNameTemplate.apply(
                template = currentSettings.fileNameTemplate,
                video = video,
                extension = container.extension,
                index = idx + 1,
                total = total
            )
            DownloadTask(
                video = video,
                container = container,
                qualityLabel = if (container.isAudioOnly) container.label else qualityPreference.label,
                fileName = fileName,
                option = null,
                qualityPreference = qualityPreference,
                downloadSubtitles = downloadSubtitles,
                injectMetadata = currentSettings.shouldInjectMetadata
            )
        }

        downloadManager.enqueueBatch(tasks)
        _uiState.update {
            it.copy(
                activeDialog = null,
                query = "",
                statusBanner = "Queued ${tasks.size} downloads"
            )
        }
    }

    fun cancelTask(id: String) = downloadManager.cancel(id)
    fun retryTask(id: String) = downloadManager.retry(id)
    fun removeTask(id: String) = downloadManager.remove(id)
    fun clearFinishedTasks() = downloadManager.clearFinished()

    fun openDownloadedFile(task: DownloadTask) {
        if (task.outputUriString.isNullOrBlank()) {
            _uiState.update { it.copy(errorMessage = "Media file not available.") }
            return
        }
        if (task.fileName.endsWith(".jpg", ignoreCase = true) ||
            task.option?.photoUrls?.isNotEmpty() == true
        ) {
            openExternally(task)
            return
        }
        _uiState.update { it.copy(activePlayerTask = task) }
    }

    fun closePlayer() {
        _uiState.update { it.copy(activePlayerTask = null) }
    }

    fun openExternally(task: DownloadTask) {
        if (!downloadManager.openTask(task)) {
            _uiState.update { it.copy(errorMessage = "No external player app found.") }
        }
    }

    fun shareDownloadedFile(task: DownloadTask) {
        if (!downloadManager.shareTask(task)) {
            _uiState.update { it.copy(errorMessage = "Unable to share file.") }
        }
    }

    fun playHistoryItem(item: HistoryItem) {
        openDownloadedFile(item.toDownloadTask())
    }

    fun shareHistoryItem(item: HistoryItem) {
        shareDownloadedFile(item.toDownloadTask())
    }

    fun redownloadHistoryItem(item: HistoryItem) {
        if (item.video.url.isNotBlank()) {
            submitQuery(item.video.url)
        }
    }

    fun deleteHistoryItem(id: String) = historyRepo.remove(id)
    fun clearHistory() = historyRepo.clearAll()

    fun updateThemeMode(mode: ThemeMode) {
        settingsRepo.update { it.copy(themeMode = mode) }
    }

    fun updateParallelLimit(limit: Int) {
        settingsRepo.update { it.copy(parallelLimit = limit) }
    }

    fun updateFileNameTemplate(template: String) {
        settingsRepo.update { it.copy(fileNameTemplate = template) }
    }

    fun updateSkipExisting(enabled: Boolean) {
        settingsRepo.update { it.copy(shouldSkipExistingFiles = enabled) }
    }

    fun updateDefaultSubtitles(enabled: Boolean) {
        settingsRepo.update { it.copy(shouldDownloadSubtitles = enabled) }
    }

    fun updateDefaultMetadata(enabled: Boolean) {
        settingsRepo.update { it.copy(shouldInjectMetadata = enabled) }
    }

    fun saveAuthCookies(cookies: String) {
        settingsRepo.update { it.copy(authCookies = cookies.trim()) }
        _uiState.update {
            it.copy(
                activeDialog = null,
                statusBanner = if (cookies.isBlank()) "TikTok cookies cleared" else "TikTok cookies saved"
            )
        }
    }

    fun sendPendingCrashReport() {
        val report = _uiState.value.pendingCrashReport ?: return
        val launched = CrashReporter.sendCrashEmailIntent(app, report)
        CrashReporter.clearPendingCrash(app)
        _uiState.update {
            it.copy(
                pendingCrashReport = null,
                statusBanner = if (launched) {
                    "Email prepared for ${CrashReporter.DEVELOPER_EMAIL}"
                } else {
                    null
                },
                errorMessage = if (!launched) {
                    "No email app found. Copy the crash log from details or install Gmail."
                } else {
                    it.errorMessage
                }
            )
        }
    }

    fun dismissPendingCrashReport() {
        CrashReporter.clearPendingCrash(app)
        _uiState.update { it.copy(pendingCrashReport = null) }
    }

    fun reportBugFromSettings() {
        CrashReporter.logBreadcrumb("BUG_REPORT", "Opened Report a Bug from Settings")
        val launched = CrashReporter.sendBugReportEmailIntent(app, settings.value)
        _uiState.update {
            it.copy(
                activeDialog = null,
                statusBanner = if (launched) {
                    "Device details attached for ${CrashReporter.DEVELOPER_EMAIL}"
                } else {
                    it.statusBanner
                },
                errorMessage = if (!launched) {
                    "No email app found to send bug report to ${CrashReporter.DEVELOPER_EMAIL}."
                } else {
                    it.errorMessage
                }
            )
        }
    }
}
