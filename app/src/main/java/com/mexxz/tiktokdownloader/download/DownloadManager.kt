package com.mexxz.tiktokdownloader.download

import android.content.Context
import com.mexxz.tiktokdownloader.core.AndroidMediaMuxer
import com.mexxz.tiktokdownloader.core.CrashReporter
import com.mexxz.tiktokdownloader.core.DownloadStatus
import com.mexxz.tiktokdownloader.core.DownloadTask
import com.mexxz.tiktokdownloader.core.FileNameTemplate
import com.mexxz.tiktokdownloader.core.HistoryRepository
import com.mexxz.tiktokdownloader.core.MediaStorageHelper
import com.mexxz.tiktokdownloader.core.SettingsRepository
import com.mexxz.tiktokdownloader.core.StreamSource
import com.mexxz.tiktokdownloader.core.TikTokHttpClient
import com.mexxz.tiktokdownloader.core.VideoDownloadOption
import com.mexxz.tiktokdownloader.core.VideoDownloadResolver
import com.mexxz.tiktokdownloader.core.formatBytes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.coroutineContext

class DownloadManager(
    private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val historyRepository: HistoryRepository,
    private val httpClient: OkHttpClient
) {
    private val exceptionHandler = CoroutineExceptionHandler { _, _ -> }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO + exceptionHandler)
    private val activeJobs = ConcurrentHashMap<String, Job>()

    private val _tasks = MutableStateFlow<List<DownloadTask>>(emptyList())
    val tasks: StateFlow<List<DownloadTask>> = _tasks.asStateFlow()

    fun enqueueSingle(task: DownloadTask) {
        _tasks.update { listOf(task) + it }
        dispatchQueue()
    }

    fun enqueueBatch(newTasks: List<DownloadTask>) {
        if (newTasks.isEmpty()) return
        _tasks.update { newTasks + it }
        dispatchQueue()
    }

    fun cancel(taskId: String) {
        activeJobs.remove(taskId)?.cancel()
        updateTask(taskId) {
            it.copy(
                status = DownloadStatus.CANCELED,
                statusDetail = "Canceled",
                errorMessage = null
            )
        }
        syncForegroundNotification(force = true)
        dispatchQueue()
    }

    fun cancelAll() {
        val ids = _tasks.value
            .filter {
                it.status == DownloadStatus.ENQUEUED ||
                    it.status == DownloadStatus.STARTED ||
                    it.status == DownloadStatus.MUXING
            }
            .map { it.id }
        ids.forEach { id ->
            activeJobs.remove(id)?.cancel()
            updateTask(id) {
                it.copy(
                    status = DownloadStatus.CANCELED,
                    statusDetail = "Canceled",
                    errorMessage = null
                )
            }
        }
        syncForegroundNotification(force = true)
    }

    fun retry(taskId: String) {
        val current = _tasks.value.firstOrNull { it.id == taskId } ?: return
        if (current.status == DownloadStatus.STARTED || current.status == DownloadStatus.MUXING) return
        updateTask(taskId) {
            it.copy(
                status = DownloadStatus.ENQUEUED,
                progress = 0f,
                downloadedBytes = 0L,
                statusDetail = "Queued",
                errorMessage = null
            )
        }
        dispatchQueue()
    }

    fun remove(taskId: String) {
        activeJobs.remove(taskId)?.cancel()
        _tasks.update { list -> list.filterNot { it.id == taskId } }
        syncForegroundNotification(force = true)
        dispatchQueue()
    }

    fun clearFinished() {
        _tasks.update { list ->
            list.filter {
                it.status == DownloadStatus.ENQUEUED ||
                    it.status == DownloadStatus.STARTED ||
                    it.status == DownloadStatus.MUXING
            }
        }
    }

    fun openTask(task: DownloadTask): Boolean {
        val uri = task.outputUriString ?: return false
        return MediaStorageHelper.openMedia(context, uri, task.container.mimeType)
    }

    fun shareTask(task: DownloadTask): Boolean {
        val uri = task.outputUriString ?: return false
        return MediaStorageHelper.shareMedia(
            context,
            uri,
            task.container.mimeType,
            task.video.title
        )
    }

    @Synchronized
    private fun dispatchQueue() {
        val limit = settingsRepository.settings.value.parallelLimit.coerceIn(1, 5)
        val runningCount = activeJobs.size
        if (runningCount >= limit) return

        val availableSlots = limit - runningCount
        val candidates = _tasks.value
            .filter { it.status == DownloadStatus.ENQUEUED && !activeJobs.containsKey(it.id) }
            .takeLast(availableSlots)
            .reversed()

        for (task in candidates) {
            val job = scope.launch {
                runDownloadTask(task.id)
            }
            activeJobs[task.id] = job
        }
        if (activeJobs.isEmpty()) {
            syncForegroundNotification(force = true)
        }
    }

    private suspend fun runDownloadTask(taskId: String) {
        val tempDir = File(context.cacheDir, "ttdl_tmp_${taskId.take(8)}").apply { mkdirs() }
        try {
            val initialTask = _tasks.value.firstOrNull { it.id == taskId } ?: return
            val settings = settingsRepository.settings.value

            if (settings.shouldSkipExistingFiles &&
                MediaStorageHelper.existsInDownloads(context, initialTask.fileName)
            ) {
                updateTask(taskId) {
                    it.copy(
                        status = DownloadStatus.COMPLETED,
                        progress = 1f,
                        statusDetail = "Skipped (already in Downloads)"
                    )
                }
                return
            }

            CrashReporter.logBreadcrumb("DL", "Start $taskId (${initialTask.video.title})")
            updateTask(taskId) {
                it.copy(
                    status = DownloadStatus.STARTED,
                    progress = 0.02f,
                    statusDetail = "Preparing 16-thread streams..."
                )
            }
            syncForegroundNotification(force = true)

            val resolvedDetails = if (initialTask.option == null || initialTask.downloadSubtitles) {
                VideoDownloadResolver.getDownloadDetails(initialTask.video)
            } else null

            val selectedOption: VideoDownloadOption = initialTask.option
                ?: VideoDownloadResolver.selectBestOption(
                    options = resolvedDetails!!.options,
                    container = initialTask.container,
                    preference = initialTask.qualityPreference
                )

            // Handle TikTok Photo Carousel option cleanly
            if (selectedOption.photoUrls.isNotEmpty()) {
                val stem = initialTask.fileName.substringBeforeLast('.')
                var savedCount = 0
                var firstSavedUri: String? = null
                var totalPhotoBytes = 0L
                val totalPhotos = selectedOption.photoUrls.size
                selectedOption.photoUrls.forEachIndexed { idx, imgUrl ->
                    coroutineContext.ensureActive()
                    val imgFile = File(tempDir, "slide_${idx + 1}.jpg")
                    downloadSingleStream(imgUrl, emptyMap(), imgFile, null)
                    totalPhotoBytes += imgFile.length()
                    val slideName = "${stem}_${(idx + 1).toString().padStart(2, '0')}.jpg"
                    val res = MediaStorageHelper.saveToDownloads(
                        context = context,
                        sourceFile = imgFile,
                        fileName = slideName,
                        mimeType = "image/jpeg"
                    )
                    if (firstSavedUri == null) firstSavedUri = res.uri.toString()
                    savedCount++
                    updateTask(taskId) {
                        it.copy(
                            status = DownloadStatus.STARTED,
                            progress = (savedCount.toFloat() / totalPhotos.toFloat()).coerceIn(0.05f, 0.98f),
                            downloadedBytes = totalPhotoBytes,
                            totalBytes = totalPhotoBytes,
                            statusDetail = "Saving slide $savedCount / $totalPhotos..."
                        )
                    }
                }
                updateTask(taskId) {
                    it.copy(
                        status = DownloadStatus.COMPLETED,
                        progress = 1f,
                        downloadedBytes = totalPhotoBytes,
                        totalBytes = totalPhotoBytes,
                        statusDetail = "Saved $savedCount photos • Downloads/${MediaStorageHelper.SUBFOLDER}",
                        outputUriString = firstSavedUri,
                        errorMessage = null
                    )
                }
                _tasks.value.firstOrNull { it.id == taskId }?.let { historyRepository.record(it) }
                DownloadForegroundService.notifyFinished(
                    context = context,
                    taskId = taskId,
                    title = initialTask.video.title,
                    success = true,
                    detail = "Saved $savedCount carousel photos",
                    uriString = firstSavedUri,
                    mimeType = "image/jpeg"
                )
                return
            }

            val finalContainer = selectedOption.container
            val finalFileName = if (finalContainer != initialTask.container) {
                FileNameTemplate.apply(
                    template = settings.fileNameTemplate,
                    video = initialTask.video,
                    extension = finalContainer.extension
                )
            } else {
                initialTask.fileName
            }

            updateTask(taskId) {
                it.copy(
                    container = finalContainer,
                    qualityLabel = selectedOption.qualityLabel,
                    fileName = finalFileName,
                    totalBytes = selectedOption.estimatedBytes
                )
            }

            val outputTempFile = File(tempDir, "final.${finalContainer.extension}")

            if (selectedOption.isMuxedAlready) {
                val singleStream = selectedOption.videoStream ?: selectedOption.audioStream
                    ?: error("Stream URL missing.")
                downloadStreamFast(
                    stream = singleStream,
                    destFile = outputTempFile
                ) { downloaded, total, speedBps ->
                    val frac = if (total > 0) (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 0.96f) else 0.5f
                    val speedStr = if (speedBps > 0) "${formatBytes(speedBps)}/s • " else ""
                    val sizeStr = if (total > 0) "${formatBytes(downloaded)} / ${formatBytes(total)}" else formatBytes(downloaded)
                    updateTask(taskId) {
                        it.copy(
                            status = DownloadStatus.STARTED,
                            progress = frac,
                            downloadedBytes = downloaded,
                            totalBytes = if (total > 0) total else it.totalBytes,
                            statusDetail = "$speedStr$sizeStr"
                        )
                    }
                }
            } else {
                val vStream = selectedOption.videoStream ?: error("Video stream missing.")
                val aStream = selectedOption.audioStream ?: error("Audio stream missing.")

                val videoTemp = File(tempDir, "video.${vStream.formatSuffix}")
                val audioTemp = File(tempDir, "audio.${aStream.formatSuffix}")

                val vLen = resolveContentLength(vStream)
                val aLen = resolveContentLength(aStream)
                val estTotal = (vLen.coerceAtLeast(0L) + aLen.coerceAtLeast(0L))

                val vDownloaded = AtomicLong(0L)
                val aDownloaded = AtomicLong(0L)
                val vSpeed = AtomicLong(0L)
                val aSpeed = AtomicLong(0L)
                val lastUiTick = AtomicLong(0L)

                fun publishCombinedProgress(force: Boolean = false) {
                    val now = System.currentTimeMillis()
                    val prev = lastUiTick.get()
                    if (!force && now - prev < 180L) return
                    if (!force && !lastUiTick.compareAndSet(prev, now)) return

                    val done = vDownloaded.get() + aDownloaded.get()
                    val total = if (estTotal > 0L) estTotal else done.coerceAtLeast(1L)
                    val frac = (done.toFloat() / total.toFloat()).coerceIn(0.02f, 0.88f)
                    val spd = vSpeed.get() + aSpeed.get()
                    val speedStr = if (spd > 0L) "${formatBytes(spd)}/s • " else ""
                    val sizeStr = if (estTotal > 0L) "${formatBytes(done)} / ${formatBytes(estTotal)}" else formatBytes(done)

                    updateTask(taskId) {
                        it.copy(
                            status = DownloadStatus.STARTED,
                            progress = frac,
                            downloadedBytes = done,
                            totalBytes = if (estTotal > 0L) estTotal else done,
                            statusDetail = "$speedStr$sizeStr"
                        )
                    }
                }

                coroutineScope {
                    val videoJob = async {
                        downloadStreamFast(
                            stream = vStream.copy(contentLength = vLen),
                            destFile = videoTemp
                        ) { d, _, spd ->
                            vDownloaded.set(d)
                            vSpeed.set(spd)
                            publishCombinedProgress()
                        }
                    }
                    val audioJob = async {
                        downloadStreamFast(
                            stream = aStream.copy(contentLength = aLen),
                            destFile = audioTemp
                        ) { d, _, spd ->
                            aDownloaded.set(d)
                            aSpeed.set(spd)
                            publishCombinedProgress()
                        }
                    }
                    awaitAll(videoJob, audioJob)
                }
                publishCombinedProgress(force = true)

                updateTask(taskId) {
                    it.copy(
                        status = DownloadStatus.MUXING,
                        progress = 0.89f,
                        statusDetail = "Muxing video & audio..."
                    )
                }
                syncForegroundNotification(force = true)

                AndroidMediaMuxer.mux(
                    videoFile = videoTemp,
                    audioFile = audioTemp,
                    outputFile = outputTempFile,
                    onProgress = { frac ->
                        updateTask(taskId) {
                            it.copy(
                                status = DownloadStatus.MUXING,
                                progress = (0.89f + frac * 0.09f).coerceIn(0.89f, 0.98f),
                                statusDetail = "Muxing ${(frac * 100).toInt()}%"
                            )
                        }
                    }
                )
            }

            updateTask(taskId) {
                it.copy(
                    progress = 0.98f,
                    statusDetail = "Saving to Downloads..."
                )
            }

            val saved = MediaStorageHelper.saveToDownloads(
                context = context,
                sourceFile = outputTempFile,
                fileName = finalFileName,
                mimeType = finalContainer.mimeType
            )

            // Optional subtitles sidecar
            if (initialTask.downloadSubtitles && resolvedDetails != null) {
                val sub = resolvedDetails.subtitles.firstOrNull { !it.isAutoGenerated }
                    ?: resolvedDetails.subtitles.firstOrNull()
                if (sub != null) {
                    runCatching {
                        val subFile = File(tempDir, "sub.${sub.extension}")
                        downloadSingleStream(sub.url, emptyMap(), subFile, null)
                        val stem = finalFileName.substringBeforeLast('.')
                        MediaStorageHelper.saveToDownloads(
                            context = context,
                            sourceFile = subFile,
                            fileName = "$stem.${sub.languageTag}.${sub.extension}",
                            mimeType = "text/plain"
                        )
                    }
                }
            }

            updateTask(taskId) {
                it.copy(
                    status = DownloadStatus.COMPLETED,
                    progress = 1f,
                    statusDetail = "Saved • ${saved.displayPath}",
                    outputUriString = saved.uri.toString(),
                    outputFilePath = saved.rawFilePath,
                    errorMessage = null
                )
            }
            _tasks.value.firstOrNull { it.id == taskId }?.let { historyRepository.record(it) }
            DownloadForegroundService.notifyFinished(
                context = context,
                taskId = taskId,
                title = initialTask.video.title,
                success = true,
                detail = "Saved to ${saved.displayPath}",
                uriString = saved.uri.toString(),
                mimeType = finalContainer.mimeType
            )
        } catch (_: CancellationException) {
            updateTask(taskId) {
                it.copy(
                    status = DownloadStatus.CANCELED,
                    statusDetail = "Canceled"
                )
            }
        } catch (t: Throwable) {
            CrashReporter.logBreadcrumb("DL_ERR", "$taskId failed: ${t::class.java.simpleName}: ${t.message}")
            updateTask(taskId) {
                it.copy(
                    status = DownloadStatus.FAILED,
                    statusDetail = "Failed",
                    errorMessage = t.message ?: "Download failed"
                )
            }
            _tasks.value.firstOrNull { it.id == taskId }?.let { historyRepository.record(it) }
            DownloadForegroundService.notifyFinished(
                context = context,
                taskId = taskId,
                title = _tasks.value.firstOrNull { it.id == taskId }?.video?.title ?: "Download",
                success = false,
                detail = t.message ?: "Download failed",
                uriString = null,
                mimeType = "*/*"
            )
        } finally {
            activeJobs.remove(taskId)
            runCatching { tempDir.deleteRecursively() }
            syncForegroundNotification(force = true)
            dispatchQueue()
        }
    }

    private fun Request.Builder.applyHeaders(headers: Map<String, String>): Request.Builder {
        header("User-Agent", headers["User-Agent"] ?: TikTokHttpClient.USER_AGENT)
        for ((k, v) in headers) {
            if (!k.equals("User-Agent", ignoreCase = true) && v.isNotBlank()) {
                header(k, v)
            }
        }
        return this
    }

    private fun resolveContentLength(stream: StreamSource): Long {
        if (stream.contentLength > 0L) return stream.contentLength
        return runCatching {
            val probeReq = Request.Builder()
                .url(stream.url)
                .applyHeaders(stream.headers)
                .header("Range", "bytes=0-0")
                .build()
            httpClient.newCall(probeReq).execute().use { resp ->
                val contentRange = resp.header("Content-Range")
                val totalFromRange = contentRange
                    ?.substringAfter('/', "")
                    ?.trim()
                    ?.toLongOrNull()
                if (totalFromRange != null && totalFromRange > 0L) {
                    totalFromRange
                } else {
                    resp.header("Content-Length")?.toLongOrNull() ?: -1L
                }
            }
        }.getOrDefault(-1L)
    }

    private suspend fun downloadStreamFast(
        stream: StreamSource,
        destFile: File,
        onProgress: (downloaded: Long, total: Long, speedBytesPerSec: Long) -> Unit
    ) {
        val total = resolveContentLength(stream)
        if (total < 512L * 1024L) {
            downloadSingleStream(stream.url, stream.headers, destFile, onProgress)
            return
        }

        val segmentCount = CHUNK_THREADS.coerceAtMost((total / (32L * 1024L)).toInt().coerceAtLeast(1))
        val segmentSize = total / segmentCount

        RandomAccessFile(destFile, "rw").use { raf ->
            raf.setLength(total)
            val channel = raf.channel
            val totalDownloaded = AtomicLong(0L)
            val startTimeMs = System.currentTimeMillis()
            val lastTickMs = AtomicLong(startTimeMs)
            val lastTickBytes = AtomicLong(0L)

            val ranges = (0 until segmentCount).map { idx ->
                val start = idx * segmentSize
                val end = if (idx == segmentCount - 1) total - 1L else (start + segmentSize - 1L)
                start to end
            }

            try {
                coroutineScope {
                    ranges.map { (start, end) ->
                        async(Dispatchers.IO) {
                            downloadRangeIntoChannel(
                                url = stream.url,
                                headers = stream.headers,
                                start = start,
                                end = end,
                                channel = channel
                            ) { delta ->
                                val done = totalDownloaded.addAndGet(delta)
                                val now = System.currentTimeMillis()
                                val prev = lastTickMs.get()
                                val elapsed = now - prev
                                if (elapsed >= 180L && lastTickMs.compareAndSet(prev, now)) {
                                    val prevBytes = lastTickBytes.getAndSet(done)
                                    val speed = ((done - prevBytes) * 1000L) / elapsed.coerceAtLeast(1L)
                                    onProgress(done, total, speed.coerceAtLeast(0L))
                                }
                            }
                        }
                    }.awaitAll()
                }
                channel.force(true)
                val totalElapsed = (System.currentTimeMillis() - startTimeMs).coerceAtLeast(1L)
                val avgSpeed = (total * 1000L) / totalElapsed
                onProgress(total, total, avgSpeed)
            } catch (_: RangeNotSupportedException) {
                downloadSingleStream(stream.url, stream.headers, destFile, onProgress)
            }
        }
    }

    private class RangeNotSupportedException : Exception()

    private suspend fun downloadRangeIntoChannel(
        url: String,
        headers: Map<String, String>,
        start: Long,
        end: Long,
        channel: java.nio.channels.FileChannel,
        onDelta: (Long) -> Unit
    ) {
        val maxSubChunk = 8L * 1024L * 1024L
        var pos = start
        val buffer = ByteArray(128 * 1024)
        var transientFailures = 0

        while (pos <= end) {
            coroutineContext.ensureActive()
            val subEnd = minOf(pos + maxSubChunk - 1L, end)
            val req = Request.Builder()
                .url(url)
                .applyHeaders(headers)
                .header("Range", "bytes=$pos-$subEnd")
                .build()

            try {
                httpClient.newCall(req).execute().use { resp ->
                    if (resp.code == 200 && pos == 0L) {
                        throw RangeNotSupportedException()
                    }
                    if (!resp.isSuccessful && resp.code != 206) {
                        error("HTTP ${resp.code} while downloading segment")
                    }
                    val body = resp.body ?: error("Empty segment response")
                    body.byteStream().use { input ->
                        while (true) {
                            coroutineContext.ensureActive()
                            val read = input.read(buffer)
                            if (read == -1) break
                            val bb = ByteBuffer.wrap(buffer, 0, read)
                            var written = 0
                            while (bb.hasRemaining()) {
                                written += channel.write(bb, pos + written)
                            }
                            pos += read
                            transientFailures = 0
                            onDelta(read.toLong())
                        }
                    }
                }
            } catch (e: RangeNotSupportedException) {
                throw e
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                transientFailures++
                if (transientFailures >= 3) throw e
            }
        }
    }

    companion object {
        const val CHUNK_THREADS = 16
    }

    private suspend fun downloadSingleStream(
        url: String,
        headers: Map<String, String>,
        destFile: File,
        onProgress: ((downloaded: Long, total: Long, speedBytesPerSec: Long) -> Unit)?
    ) {
        val req = Request.Builder()
            .url(url)
            .applyHeaders(headers)
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("HTTP ${resp.code} while downloading")
            val body = resp.body ?: error("Empty response body")
            val total = body.contentLength()
            var downloaded = 0L
            val startMs = System.currentTimeMillis()
            var lastUiTick = startMs
            var lastBytes = 0L
            val buffer = ByteArray(128 * 1024)
            FileOutputStream(destFile, false).use { out ->
                body.byteStream().use { input ->
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        out.write(buffer, 0, read)
                        downloaded += read
                        val now = System.currentTimeMillis()
                        val elapsed = now - lastUiTick
                        if (onProgress != null && elapsed >= 180L) {
                            val speed = ((downloaded - lastBytes) * 1000L) / elapsed.coerceAtLeast(1L)
                            lastUiTick = now
                            lastBytes = downloaded
                            onProgress(downloaded, total, speed.coerceAtLeast(0L))
                        }
                    }
                }
                out.flush()
            }
            val totalElapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            onProgress?.invoke(downloaded, total, (downloaded * 1000L) / totalElapsed)
        }
    }

    private var lastNotificationTick = 0L

    private fun updateTask(taskId: String, transform: (DownloadTask) -> DownloadTask) {
        _tasks.update { list ->
            list.map { if (it.id == taskId) transform(it) else it }
        }
        val now = System.currentTimeMillis()
        if (now - lastNotificationTick >= 600L) {
            syncForegroundNotification(force = false)
        }
    }

    private fun syncForegroundNotification(force: Boolean = true) {
        val now = System.currentTimeMillis()
        if (!force && now - lastNotificationTick < 600L) return
        lastNotificationTick = now

        val active = _tasks.value.filter {
            it.status == DownloadStatus.STARTED || it.status == DownloadStatus.MUXING
        }
        if (active.isEmpty()) {
            DownloadForegroundService.stop(context)
        } else {
            val lead = active.first()
            val pct = (lead.progress * 100f).toInt().coerceIn(0, 100)
            DownloadForegroundService.update(
                context = context,
                activeCount = active.size,
                title = lead.video.title,
                detail = lead.statusDetail,
                progress = pct
            )
        }
    }
}
