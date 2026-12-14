package com.mexxz.tiktokdownloader.core

import android.app.ActivityManager
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.StatFs
import android.os.SystemClock
import android.util.Log
import androidx.core.content.FileProvider
import com.mexxz.tiktokdownloader.BuildConfig
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class CrashReport(
    val id: String,
    val timestampMs: Long,
    val exactTimeFormatted: String,
    val threadName: String,
    val exceptionSummary: String,
    val deviceDetails: String,
    val stackTrace: String,
    val fullLogText: String,
    val logFilePath: String
)

object CrashReporter {
    const val DEVELOPER_EMAIL = "mehfoozalamx01@gmail.com"

    private const val PREFS_NAME = "ttdl_crash_reporter"
    private const val KEY_PENDING_CRASH = "pending_crash_json"
    private const val REPORT_DIR = "crash_reports"
    private const val MAX_BREADCRUMBS = 60

    private val lock = Any()
    private val breadcrumbs = ArrayDeque<String>(MAX_BREADCRUMBS)
    @Volatile
    private var installed = false

    fun install(context: Context) {
        if (installed) return
        synchronized(lock) {
            if (installed) return
            installed = true
        }
        val appContext = context.applicationContext
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        logBreadcrumb("APP", "App started v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) Android ${Build.VERSION.RELEASE}")

        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                captureCrash(appContext, thread, throwable)
            }
            previousHandler?.uncaughtException(thread, throwable)
        }
    }

    fun logBreadcrumb(tag: String, message: String) {
        val line = "[${formatLocalTimestamp(System.currentTimeMillis())}] [$tag] $message"
        synchronized(lock) {
            if (breadcrumbs.size >= MAX_BREADCRUMBS) {
                breadcrumbs.removeFirst()
            }
            breadcrumbs.addLast(line)
        }
    }

    private fun captureCrash(context: Context, thread: Thread, throwable: Throwable) {
        val nowMs = System.currentTimeMillis()
        val exactTime = formatDualTimestamp(nowMs)
        val stackTrace = Log.getStackTraceString(throwable).ifBlank {
            throwable.stackTraceToString()
        }
        val summary = "${throwable::class.java.simpleName}: ${throwable.message ?: "Uncaught exception"}"
        val deviceInfo = buildDeviceDetailsBlock(context, nowMs, settings = null)
        val traceTrail = snapshotBreadcrumbs()

        val fullLog = buildString {
            appendLine("============================================================")
            appendLine("TIKTOKDOWNLOADER CRASH REPORT — MADE BY MEXXZ")
            appendLine("============================================================")
            appendLine("Crash Time    : $exactTime")
            appendLine("Thread        : ${thread.name} (id=${thread.id})")
            appendLine("Exception     : $summary")
            appendLine()
            appendLine("--- DEVICE & APP DETAILS ---")
            appendLine(deviceInfo)
            appendLine()
            appendLine("--- EXACT STACK TRACE ---")
            appendLine(stackTrace.trimEnd())
            appendLine()
            appendLine("--- RECENT APP LOGS ---")
            appendLine(if (traceTrail.isBlank()) "(none)" else traceTrail)
            appendLine("============================================================")
        }

        val dir = File(context.filesDir, REPORT_DIR).apply { mkdirs() }
        pruneOldFiles(dir, maxKeep = 10)
        val reportId = "crash_$nowMs"
        val logFile = File(dir, "$reportId.txt")
        logFile.writeText(fullLog, Charsets.UTF_8)

        val json = JSONObject().apply {
            put("id", reportId)
            put("timestampMs", nowMs)
            put("exactTimeFormatted", exactTime)
            put("threadName", "${thread.name} (id=${thread.id})")
            put("exceptionSummary", summary)
            put("deviceDetails", deviceInfo)
            put("stackTrace", stackTrace)
            put("logFilePath", logFile.absolutePath)
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PENDING_CRASH, json.toString())
            .commit()
    }

    fun getPendingCrash(context: Context): CrashReport? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_PENDING_CRASH, null) ?: return null
        return runCatching {
            val obj = JSONObject(raw)
            val path = obj.optString("logFilePath")
            val fileText = File(path).takeIf { it.exists() }?.readText(Charsets.UTF_8) ?: ""
            CrashReport(
                id = obj.getString("id"),
                timestampMs = obj.getLong("timestampMs"),
                exactTimeFormatted = obj.getString("exactTimeFormatted"),
                threadName = obj.getString("threadName"),
                exceptionSummary = obj.getString("exceptionSummary"),
                deviceDetails = obj.getString("deviceDetails"),
                stackTrace = obj.getString("stackTrace"),
                fullLogText = fileText.ifBlank {
                    "${obj.getString("exactTimeFormatted")}\n${obj.getString("deviceDetails")}\n\n${obj.getString("stackTrace")}"
                },
                logFilePath = path
            )
        }.getOrNull()
    }

    fun clearPendingCrash(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_PENDING_CRASH)
            .apply()
    }

    fun sendCrashEmailIntent(context: Context, report: CrashReport): Boolean {
        val logFile = File(report.logFilePath).takeIf { it.exists() } ?: run {
            val dir = File(context.filesDir, REPORT_DIR).apply { mkdirs() }
            File(dir, "${report.id}.txt").apply { writeText(report.fullLogText, Charsets.UTF_8) }
        }
        val subject = "[Crash Report] TikTokDownloader v${BuildConfig.VERSION_NAME} - ${report.exceptionSummary.take(64)}"
        val body = buildString {
            appendLine("Crash detected in TikTokDownloader v${BuildConfig.VERSION_NAME}.")
            appendLine("Exact Time: ${report.exactTimeFormatted}")
            appendLine("Thread: ${report.threadName}")
            appendLine()
            appendLine("=== DEVICE DETAILS ===")
            appendLine(report.deviceDetails)
            appendLine()
            appendLine("=== EXACT CRASH LOG ===")
            appendLine(report.fullLogText.take(12_000))
        }
        return launchEmailIntent(
            context = context,
            subject = subject,
            body = body,
            attachmentFile = logFile,
            chooserTitle = "Send crash log to developer"
        )
    }

    fun sendBugReportEmailIntent(context: Context, settings: AppSettings): Boolean {
        val nowMs = System.currentTimeMillis()
        val exactTime = formatDualTimestamp(nowMs)
        val deviceInfo = buildDeviceDetailsBlock(context, nowMs, settings)
        val recentLogs = snapshotBreadcrumbs()
        val latestCrash = findLatestCrashFile(context)?.let { file ->
            "\n--- LAST RECORDED CRASH (${file.name}) ---\n${file.readText(Charsets.UTF_8).take(8_000)}"
        }.orEmpty()

        val diagnosticReport = buildString {
            appendLine("============================================================")
            appendLine("TIKTOKDOWNLOADER BUG & DEVICE REPORT — MADE BY MEXXZ")
            appendLine("============================================================")
            appendLine("Report Time   : $exactTime")
            appendLine()
            appendLine("--- DEVICE & APP DETAILS ---")
            appendLine(deviceInfo)
            appendLine()
            appendLine("--- RECENT APP LOGS ---")
            appendLine(if (recentLogs.isBlank()) "(none)" else recentLogs)
            if (latestCrash.isNotBlank()) appendLine(latestCrash)
            appendLine("============================================================")
        }

        val dir = File(context.filesDir, REPORT_DIR).apply { mkdirs() }
        pruneOldFiles(dir, maxKeep = 10)
        val bugFile = File(dir, "device_details_$nowMs.txt").apply {
            writeText(diagnosticReport, Charsets.UTF_8)
        }

        val subject =
            "[Bug Report] TikTokDownloader v${BuildConfig.VERSION_NAME} (${Build.MANUFACTURER} ${Build.MODEL} • Android ${Build.VERSION.RELEASE})"

        // Autofill recipient, subject, and attached device details file, leaving body blank for the user.
        return launchEmailIntent(
            context = context,
            subject = subject,
            body = "",
            attachmentFile = bugFile,
            chooserTitle = "Send bug report to developer"
        )
    }

    private fun launchEmailIntent(
        context: Context,
        subject: String,
        body: String,
        attachmentFile: File,
        chooserTitle: String
    ): Boolean {
        val attachmentUri = runCatching {
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                attachmentFile
            )
        }.getOrNull()

        if (attachmentUri != null) {
            val sendEmailIntent = Intent(Intent.ACTION_SEND).apply {
                type = "message/rfc822"
                putExtra(Intent.EXTRA_EMAIL, arrayOf(DEVELOPER_EMAIL))
                putExtra(Intent.EXTRA_SUBJECT, subject)
                putExtra(Intent.EXTRA_TEXT, body)
                putExtra(Intent.EXTRA_STREAM, attachmentUri)
                clipData = ClipData.newRawUri("Log Attachment", attachmentUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val started = runCatching {
                context.startActivity(
                    Intent.createChooser(sendEmailIntent, chooserTitle)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                )
            }.isSuccess
            if (started) return true

            val genericSend = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_EMAIL, arrayOf(DEVELOPER_EMAIL))
                putExtra(Intent.EXTRA_SUBJECT, subject)
                putExtra(Intent.EXTRA_TEXT, body)
                putExtra(Intent.EXTRA_STREAM, attachmentUri)
                clipData = ClipData.newRawUri("Log Attachment", attachmentUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val genericStarted = runCatching {
                context.startActivity(
                    Intent.createChooser(genericSend, chooserTitle)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                )
            }.isSuccess
            if (genericStarted) return true
        }

        // Last resort fallback: mailto: URI
        val mailtoUri = Uri.parse(
            "mailto:$DEVELOPER_EMAIL?subject=${Uri.encode(subject)}&body=${Uri.encode(body)}"
        )
        return runCatching {
            context.startActivity(
                Intent(Intent.ACTION_SENDTO, mailtoUri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            true
        }.getOrDefault(false)
    }

    fun buildDeviceDetailsBlock(
        context: Context,
        timestampMs: Long = System.currentTimeMillis(),
        settings: AppSettings? = null
    ): String {
        val dm = context.resources.displayMetrics
        val am = context.getSystemService(ActivityManager::class.java)
        val memInfo = ActivityManager.MemoryInfo().also { am?.getMemoryInfo(it) }
        val statFs = runCatching { StatFs(context.filesDir.absolutePath) }.getOrNull()
        val uptimeSec = SystemClock.elapsedRealtime() / 1000L

        return buildString {
            appendLine("App Name       : TikTokDownloader (MADE BY MEXXZ)")
            appendLine("App Version    : ${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE})")
            appendLine("Package        : ${context.packageName}")
            appendLine("Exact Time     : ${formatDualTimestamp(timestampMs)}")
            appendLine("Device Uptime  : ${uptimeSec}s")
            appendLine("Android OS     : Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("Security Patch : ${Build.VERSION.SECURITY_PATCH}")
            appendLine("Build ID       : ${Build.DISPLAY} / ${Build.ID}")
            appendLine("Device         : ${Build.MANUFACTURER} ${Build.MODEL} (brand=${Build.BRAND}, product=${Build.PRODUCT})")
            appendLine("Hardware / ABI : ${Build.HARDWARE} / ${Build.SUPPORTED_ABIS.joinToString()}")
            appendLine("Screen         : ${dm.widthPixels}x${dm.heightPixels} @ ${dm.densityDpi}dpi")
            appendLine(
                "RAM            : ${formatBytes(memInfo.availMem)} free / ${formatBytes(memInfo.totalMem)} total (lowMem=${memInfo.lowMemory})"
            )
            if (statFs != null) {
                appendLine(
                    "Storage        : ${formatBytes(statFs.availableBytes)} free / ${formatBytes(statFs.totalBytes)} total"
                )
            }
            appendLine("Network        : ${describeNetwork(context)}")
            if (settings != null) {
                appendLine("Theme          : ${settings.themeMode.label}")
                appendLine("Parallel Queue : ${settings.parallelLimit} items x ${16} chunk threads")
                appendLine("Name Template  : ${settings.fileNameTemplate}")
                appendLine("Skip Existing  : ${settings.shouldSkipExistingFiles}")
                appendLine("Auto Subtitles : ${settings.shouldDownloadSubtitles}")
                appendLine("Metadata Tags  : ${settings.shouldInjectMetadata}")
                appendLine("TikTok Auth    : ${if (settings.authCookies.isNotBlank()) "Connected" else "Guest"}")
            }
        }.trimEnd()
    }

    private fun describeNetwork(context: Context): String {
        return runCatching {
            val cm = context.getSystemService(ConnectivityManager::class.java) ?: return "Unknown"
            val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return "Offline"
            buildList {
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) add("Wi-Fi")
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) add("Cellular")
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) add("VPN")
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) add("Ethernet")
            }.ifEmpty { listOf("Connected") }.joinToString(" + ")
        }.getOrDefault("Unknown")
    }

    private fun findLatestCrashFile(context: Context): File? {
        val dir = File(context.filesDir, REPORT_DIR)
        if (!dir.exists()) return null
        return dir.listFiles { f -> f.name.startsWith("crash_") && f.extension == "txt" }
            ?.maxByOrNull { it.lastModified() }
    }

    private fun pruneOldFiles(dir: File, maxKeep: Int) {
        val files = dir.listFiles()?.sortedByDescending { it.lastModified() } ?: return
        files.drop(maxKeep).forEach { runCatching { it.delete() } }
    }

    private fun snapshotBreadcrumbs(): String = synchronized(lock) {
        breadcrumbs.joinToString("\n")
    }

    private fun formatLocalTimestamp(ms: Long): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
        return fmt.format(Date(ms))
    }

    private fun formatDualTimestamp(ms: Long): String {
        val date = Date(ms)
        val localFmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS XXX (zzzz)", Locale.US)
        val utcFmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return "${localFmt.format(date)} | UTC: ${utcFmt.format(date)}"
    }
}
