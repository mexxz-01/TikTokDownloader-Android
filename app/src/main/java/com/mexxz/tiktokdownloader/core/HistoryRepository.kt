package com.mexxz.tiktokdownloader.core

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class HistoryItem(
    val id: String,
    val video: VideoItem,
    val container: DownloadContainer,
    val qualityLabel: String,
    val fileName: String,
    val totalBytes: Long,
    val status: DownloadStatus,
    val statusDetail: String,
    val outputUriString: String?,
    val outputFilePath: String?,
    val errorMessage: String?,
    val timestampMs: Long
) {
    val formattedDate: String
        get() = SimpleDateFormat("MMM d, hh:mm a", Locale.getDefault()).format(Date(timestampMs))

    fun toDownloadTask(): DownloadTask = DownloadTask(
        id = id,
        video = video,
        container = container,
        qualityLabel = qualityLabel,
        fileName = fileName,
        status = status,
        progress = if (status == DownloadStatus.COMPLETED) 1f else 0f,
        downloadedBytes = totalBytes,
        totalBytes = totalBytes,
        statusDetail = statusDetail,
        outputUriString = outputUriString,
        outputFilePath = outputFilePath,
        errorMessage = errorMessage,
        createdAt = timestampMs
    )
}

class HistoryRepository(context: Context) {
    private val historyFile = File(context.applicationContext.filesDir, "download_history.json")
    private val lock = Any()

    private val _history = MutableStateFlow(load())
    val history: StateFlow<List<HistoryItem>> = _history.asStateFlow()

    fun record(task: DownloadTask) {
        val item = HistoryItem(
            id = task.id,
            video = task.video,
            container = task.container,
            qualityLabel = task.qualityLabel,
            fileName = task.fileName,
            totalBytes = maxOf(task.totalBytes, task.downloadedBytes),
            status = task.status,
            statusDetail = task.statusDetail,
            outputUriString = task.outputUriString,
            outputFilePath = task.outputFilePath,
            errorMessage = task.errorMessage,
            timestampMs = System.currentTimeMillis()
        )
        _history.update { current ->
            val updated = (listOf(item) + current.filterNot { it.id == item.id }).take(200)
            save(updated)
            updated
        }
    }

    fun remove(id: String) {
        _history.update { current ->
            val updated = current.filterNot { it.id == id }
            save(updated)
            updated
        }
    }

    fun clearAll() {
        _history.value = emptyList()
        save(emptyList())
    }

    private fun load(): List<HistoryItem> = synchronized(lock) {
        if (!historyFile.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(historyFile.readText())
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val container = DownloadContainer.entries.firstOrNull {
                        it.name == obj.optString("container")
                    } ?: DownloadContainer.MP4
                    val status = DownloadStatus.entries.firstOrNull {
                        it.name == obj.optString("status")
                    } ?: DownloadStatus.COMPLETED
                    val video = VideoItem(
                        id = obj.optString("videoId"),
                        url = obj.optString("videoUrl"),
                        title = obj.optString("title", "TikTok Video"),
                        author = obj.optString("author", "Unknown"),
                        durationSeconds = obj.optLong("durationSeconds", 0L),
                        thumbnailUrl = obj.optString("thumbnailUrl").takeIf { it.isNotBlank() }
                    )
                    add(
                        HistoryItem(
                            id = obj.optString("id"),
                            video = video,
                            container = container,
                            qualityLabel = obj.optString("qualityLabel", ""),
                            fileName = obj.optString("fileName", ""),
                            totalBytes = obj.optLong("totalBytes", 0L),
                            status = status,
                            statusDetail = obj.optString("statusDetail", ""),
                            outputUriString = obj.optString("outputUriString").takeIf { it.isNotBlank() },
                            outputFilePath = obj.optString("outputFilePath").takeIf { it.isNotBlank() },
                            errorMessage = obj.optString("errorMessage").takeIf { it.isNotBlank() },
                            timestampMs = obj.optLong("timestampMs", System.currentTimeMillis())
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun save(items: List<HistoryItem>) = synchronized(lock) {
        runCatching {
            val arr = JSONArray()
            for (item in items) {
                arr.put(
                    JSONObject().apply {
                        put("id", item.id)
                        put("videoId", item.video.id)
                        put("videoUrl", item.video.url)
                        put("title", item.video.title)
                        put("author", item.video.author)
                        put("durationSeconds", item.video.durationSeconds)
                        put("thumbnailUrl", item.video.thumbnailUrl ?: "")
                        put("container", item.container.name)
                        put("qualityLabel", item.qualityLabel)
                        put("fileName", item.fileName)
                        put("totalBytes", item.totalBytes)
                        put("status", item.status.name)
                        put("statusDetail", item.statusDetail)
                        put("outputUriString", item.outputUriString ?: "")
                        put("outputFilePath", item.outputFilePath ?: "")
                        put("errorMessage", item.errorMessage ?: "")
                        put("timestampMs", item.timestampMs)
                    }
                )
            }
            historyFile.writeText(arr.toString())
        }
    }
}
