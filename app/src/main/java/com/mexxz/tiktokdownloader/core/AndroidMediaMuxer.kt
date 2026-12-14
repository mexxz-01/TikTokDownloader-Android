package com.mexxz.tiktokdownloader.core

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import kotlinx.coroutines.ensureActive
import java.io.File
import java.nio.ByteBuffer
import kotlin.coroutines.coroutineContext

object AndroidMediaMuxer {
    private const val BUFFER_SIZE = 1024 * 1024 // 1 MB

    suspend fun mux(
        videoFile: File,
        audioFile: File,
        outputFile: File,
        onProgress: (Float) -> Unit
    ) {
        val videoExtractor = MediaExtractor()
        val audioExtractor = MediaExtractor()
        var muxer: MediaMuxer? = null

        try {
            videoExtractor.setDataSource(videoFile.absolutePath)
            audioExtractor.setDataSource(audioFile.absolutePath)

            val videoTrackIdx = findTrackIndex(videoExtractor, "video/")
            val audioTrackIdx = findTrackIndex(audioExtractor, "audio/")

            require(videoTrackIdx >= 0) { "No video track found in stream." }
            require(audioTrackIdx >= 0) { "No audio track found in stream." }

            videoExtractor.selectTrack(videoTrackIdx)
            audioExtractor.selectTrack(audioTrackIdx)

            val videoFormat = videoExtractor.getTrackFormat(videoTrackIdx)
            val audioFormat = audioExtractor.getTrackFormat(audioTrackIdx)

            val videoDurationUs = if (videoFormat.containsKey(MediaFormat.KEY_DURATION)) {
                videoFormat.getLong(MediaFormat.KEY_DURATION)
            } else 0L
            val audioDurationUs = if (audioFormat.containsKey(MediaFormat.KEY_DURATION)) {
                audioFormat.getLong(MediaFormat.KEY_DURATION)
            } else 0L
            val totalDurationUs = maxOf(videoDurationUs, audioDurationUs, 1L)

            if (outputFile.exists()) outputFile.delete()
            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            val outVideoTrack = muxer.addTrack(videoFormat)
            val outAudioTrack = muxer.addTrack(audioFormat)
            muxer.start()

            val buffer = ByteBuffer.allocate(BUFFER_SIZE)
            val bufferInfo = MediaCodec.BufferInfo()

            copySamples(
                extractor = videoExtractor,
                muxer = muxer,
                outputTrack = outVideoTrack,
                buffer = buffer,
                bufferInfo = bufferInfo,
                totalDurationUs = totalDurationUs
            ) { frac ->
                onProgress(frac * 0.65f)
            }

            copySamples(
                extractor = audioExtractor,
                muxer = muxer,
                outputTrack = outAudioTrack,
                buffer = buffer,
                bufferInfo = bufferInfo,
                totalDurationUs = totalDurationUs
            ) { frac ->
                onProgress(0.65f + frac * 0.35f)
            }

            onProgress(1f)
        } finally {
            runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { videoExtractor.release() }
            runCatching { audioExtractor.release() }
        }
    }

    private fun findTrackIndex(extractor: MediaExtractor, mimePrefix: String): Int {
        for (i in 0 until extractor.trackCount) {
            val format = extractor.getTrackFormat(i)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
            if (mime.startsWith(mimePrefix)) return i
        }
        return -1
    }

    private suspend fun copySamples(
        extractor: MediaExtractor,
        muxer: MediaMuxer,
        outputTrack: Int,
        buffer: ByteBuffer,
        bufferInfo: MediaCodec.BufferInfo,
        totalDurationUs: Long,
        onProgress: (Float) -> Unit
    ) {
        var lastPts = -1L
        var sampleCounter = 0
        while (true) {
            coroutineContext.ensureActive()
            buffer.clear()
            val sampleSize = extractor.readSampleData(buffer, 0)
            if (sampleSize < 0) break

            val pts = extractor.sampleTime
            if (pts < lastPts) {
                extractor.advance()
                continue
            }
            lastPts = pts

            bufferInfo.offset = 0
            bufferInfo.size = sampleSize
            bufferInfo.presentationTimeUs = pts.coerceAtLeast(0L)
            @Suppress("DEPRECATION")
            bufferInfo.flags = extractor.sampleFlags

            muxer.writeSampleData(outputTrack, buffer, bufferInfo)
            extractor.advance()

            sampleCounter++
            if (sampleCounter % 50 == 0 && totalDurationUs > 0) {
                onProgress((pts.toFloat() / totalDurationUs.toFloat()).coerceIn(0f, 1f))
            }
        }
    }
}
