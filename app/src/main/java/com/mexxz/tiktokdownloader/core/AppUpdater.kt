package com.mexxz.tiktokdownloader.core

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.mexxz.tiktokdownloader.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.CacheControl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.coroutineContext

data class AppUpdateInfo(
    val latestVersion: String,
    val tagName: String,
    val releaseNotes: String,
    val apkName: String,
    val apkDownloadUrl: String,
    val apkSizeBytes: Long
)

object AppUpdater {
    private const val RELEASES_LATEST_URL =
        "https://api.github.com/repos/mexxz-01/TikTokDownloader-Android/releases/latest"

    suspend fun checkForUpdate(client: OkHttpClient): AppUpdateInfo? = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url(RELEASES_LATEST_URL)
            .cacheControl(CacheControl.FORCE_NETWORK)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "TikTokDownloader-Android/${BuildConfig.VERSION_NAME}")
            .build()

        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@withContext null
            val raw = resp.body?.string() ?: return@withContext null
            val json = JSONObject(raw)
            if (json.optBoolean("draft", false) || json.optBoolean("prerelease", false)) {
                return@withContext null
            }

            val tag = json.optString("tag_name", "").trim()
            val cleanRemote = tag.removePrefix("v").removePrefix("V").trim()
            val cleanCurrent = BuildConfig.VERSION_NAME
                .substringBefore('-')
                .removePrefix("v")
                .removePrefix("V")
                .trim()

            if (cleanRemote.isEmpty() || compareSemver(cleanRemote, cleanCurrent) <= 0) {
                return@withContext null
            }

            val assets = json.optJSONArray("assets") ?: return@withContext null
            var apkName = ""
            var apkUrl = ""
            var apkSize = 0L

            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name", "")
                if (name.endsWith(".apk", ignoreCase = true)) {
                    apkName = name
                    apkUrl = asset.optString("browser_download_url", "")
                    apkSize = asset.optLong("size", 0L)
                    break
                }
            }

            if (apkUrl.isBlank()) return@withContext null

            AppUpdateInfo(
                latestVersion = cleanRemote,
                tagName = tag,
                releaseNotes = json.optString("body", "").trim(),
                apkName = apkName,
                apkDownloadUrl = apkUrl,
                apkSizeBytes = apkSize
            )
        }
    }

    suspend fun downloadUpdateApk(
        context: Context,
        client: OkHttpClient,
        update: AppUpdateInfo,
        onProgress: (progress: Float, downloaded: Long, total: Long) -> Unit
    ): File = withContext(Dispatchers.IO) {
        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        updatesDir.listFiles()?.forEach { old -> old.delete() }

        val targetName = update.apkName.ifBlank { "TikTokDownloader-${update.tagName}-By-Mexxz.apk" }
        val destFile = File(updatesDir, targetName)

        val req = Request.Builder()
            .url(update.apkDownloadUrl)
            .header("User-Agent", "TikTokDownloader-Android/${BuildConfig.VERSION_NAME}")
            .build()

        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                error("Failed to download update (HTTP ${resp.code})")
            }
            val body = resp.body ?: error("Empty update response")
            val total = body.contentLength().takeIf { it > 0 } ?: update.apkSizeBytes
            var downloaded = 0L
            val buffer = ByteArray(32 * 1024)

            FileOutputStream(destFile, false).use { out ->
                body.byteStream().use { input ->
                    var lastTick = System.currentTimeMillis()
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        out.write(buffer, 0, read)
                        downloaded += read
                        val now = System.currentTimeMillis()
                        if (now - lastTick >= 100L) {
                            lastTick = now
                            val frac = if (total > 0) (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0.5f
                            onProgress(frac, downloaded, total)
                        }
                    }
                }
                out.flush()
            }
            onProgress(1f, downloaded, total)
        }
        destFile
    }

    fun canInstallPackages(context: Context): Boolean {
        return context.packageManager.canRequestPackageInstalls()
    }

    fun requestInstallPermissionIntent(context: Context): Intent {
        return Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun launchApkInstaller(context: Context, apkFile: File) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    internal fun compareSemver(a: String, b: String): Int {
        val pa = a.split('.').map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
        val pb = b.split('.').map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
        val maxLen = maxOf(pa.size, pb.size)
        for (i in 0 until maxLen) {
            val va = pa.getOrElse(i) { 0 }
            val vb = pb.getOrElse(i) { 0 }
            if (va != vb) return va.compareTo(vb)
        }
        return 0
    }
}
