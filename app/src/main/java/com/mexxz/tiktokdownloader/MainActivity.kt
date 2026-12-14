package com.mexxz.tiktokdownloader

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.mexxz.tiktokdownloader.core.QueryResolver
import com.mexxz.tiktokdownloader.ui.MainScreen
import com.mexxz.tiktokdownloader.ui.MainViewModel
import com.mexxz.tiktokdownloader.ui.PermissionHealth
import com.mexxz.tiktokdownloader.ui.theme.TikTokDownloaderTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()
    private var permissionHealth by mutableStateOf(PermissionHealth())
    private var promptedBatteryThisSession = false

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        refreshPermissionHealth()
        maybePromptBatteryOptimization()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        applyFullscreenMode()

        refreshPermissionHealth()
        requestRuntimePermissions()
        handleIncomingIntent(intent)

        setContent {
            val settings by viewModel.settings.collectAsState()
            val uiState by viewModel.uiState.collectAsState()
            val tasks by viewModel.tasks.collectAsState()
            val history by viewModel.history.collectAsState()

            TikTokDownloaderTheme(themeMode = settings.themeMode) {
                MainScreen(
                    uiState = uiState,
                    settings = settings,
                    tasks = tasks,
                    history = history,
                    permissionHealth = permissionHealth,
                    onRequestNotificationPermission = ::openOrRequestNotificationPermission,
                    onRequestStoragePermission = ::requestRuntimePermissions,
                    onRequestBatteryUnrestricted = ::requestBatteryUnrestricted,
                    onQueryChange = viewModel::updateQuery,
                    onSubmitQuery = { viewModel.submitQuery() },
                    onOpenSettings = viewModel::openSettings,
                    onOpenAuth = viewModel::openAuthSetup,
                    onDismissDialog = viewModel::dismissDialog,
                    onClearBanner = viewModel::clearBanner,
                    onStartSingle = viewModel::startSingleDownload,
                    onStartMultiple = viewModel::startMultipleDownloads,
                    onCancelTask = viewModel::cancelTask,
                    onRetryTask = viewModel::retryTask,
                    onRemoveTask = viewModel::removeTask,
                    onClearFinished = viewModel::clearFinishedTasks,
                    onOpenFile = viewModel::openDownloadedFile,
                    onOpenExternally = viewModel::openExternally,
                    onClosePlayer = viewModel::closePlayer,
                    onShareFile = viewModel::shareDownloadedFile,
                    onPlayHistoryItem = viewModel::playHistoryItem,
                    onShareHistoryItem = viewModel::shareHistoryItem,
                    onRedownloadHistoryItem = viewModel::redownloadHistoryItem,
                    onDeleteHistoryItem = viewModel::deleteHistoryItem,
                    onClearHistory = viewModel::clearHistory,
                    onThemeChange = viewModel::updateThemeMode,
                    onParallelChange = viewModel::updateParallelLimit,
                    onTemplateChange = viewModel::updateFileNameTemplate,
                    onSkipExistingChange = viewModel::updateSkipExisting,
                    onSubtitlesChange = viewModel::updateDefaultSubtitles,
                    onMetadataChange = viewModel::updateDefaultMetadata,
                    onSaveAuthCookies = viewModel::saveAuthCookies,
                    onCheckForUpdates = {
                        viewModel.dismissDialog()
                        viewModel.checkForUpdates(manual = true)
                    },
                    onReportBug = viewModel::reportBugFromSettings,
                    onSendCrashReport = viewModel::sendPendingCrashReport,
                    onDismissCrashReport = viewModel::dismissPendingCrashReport,
                    onForceUpdateNow = viewModel::startForceUpdateDownload,
                    onExitApp = {
                        finishAffinity()
                        kotlin.system.exitProcess(0)
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        applyFullscreenMode()
        refreshPermissionHealth()
        viewModel.retryInstallIfPending()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            applyFullscreenMode()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun applyFullscreenMode() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.statusBars())
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val rawIncoming = when (intent.action) {
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)
            Intent.ACTION_VIEW -> intent.dataString
            else -> null
        }?.trim()

        if (!rawIncoming.isNullOrEmpty()) {
            val extracted = QueryResolver.extractIncomingQuery(rawIncoming)
            viewModel.submitQuery(extracted)
        }
    }

    private fun refreshPermissionHealth() {
        val notificationsGranted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED &&
            NotificationManagerCompat.from(this).areNotificationsEnabled()

        val storageGranted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.READ_MEDIA_VIDEO
        ) == PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.READ_MEDIA_AUDIO
            ) == PackageManager.PERMISSION_GRANTED

        val pm = getSystemService(PowerManager::class.java)
        val batteryUnrestricted = pm?.isIgnoringBatteryOptimizations(packageName) ?: true

        permissionHealth = PermissionHealth(
            notificationsGranted = notificationsGranted,
            storageGranted = storageGranted,
            batteryUnrestricted = batteryUnrestricted
        )
    }

    private fun requestRuntimePermissions() {
        val needed = buildList {
            if (ContextCompat.checkSelfPermission(
                    this@MainActivity,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
            if (ContextCompat.checkSelfPermission(
                    this@MainActivity,
                    Manifest.permission.READ_MEDIA_VIDEO
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                add(Manifest.permission.READ_MEDIA_VIDEO)
            }
            if (ContextCompat.checkSelfPermission(
                    this@MainActivity,
                    Manifest.permission.READ_MEDIA_AUDIO
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                add(Manifest.permission.READ_MEDIA_AUDIO)
            }
        }

        if (needed.isNotEmpty()) {
            permissionLauncher.launch(needed.toTypedArray())
        } else {
            maybePromptBatteryOptimization()
        }
    }

    private fun openOrRequestNotificationPermission() {
        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            permissionLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
        } else {
            runCatching {
                startActivity(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                        putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                    }
                )
            }
        }
    }

    private fun maybePromptBatteryOptimization() {
        if (promptedBatteryThisSession) return
        val pm = getSystemService(PowerManager::class.java) ?: return
        if (!pm.isIgnoringBatteryOptimizations(packageName)) {
            promptedBatteryThisSession = true
            requestBatteryUnrestricted()
        }
    }

    @SuppressLint("BatteryLife")
    private fun requestBatteryUnrestricted() {
        val pm = getSystemService(PowerManager::class.java)
        if (pm != null && pm.isIgnoringBatteryOptimizations(packageName)) {
            refreshPermissionHealth()
            return
        }
        runCatching {
            startActivity(
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                    data = Uri.parse("package:$packageName")
                }
            )
        }.onFailure {
            runCatching {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }
        }
    }
}
