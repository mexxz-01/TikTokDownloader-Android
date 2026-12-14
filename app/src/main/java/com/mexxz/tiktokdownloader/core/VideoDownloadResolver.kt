package com.mexxz.tiktokdownloader.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

object VideoDownloadResolver {

    suspend fun getDownloadDetails(video: VideoItem): VideoDownloadDetails =
        withContext(Dispatchers.IO) {
            TikTokExtractor.fetchVideoDetails(video.url)
        }

    fun selectBestOption(
        options: List<VideoDownloadOption>,
        container: DownloadContainer,
        preference: VideoQualityPreference
    ): VideoDownloadOption {
        require(options.isNotEmpty()) { "No downloadable streams available for this TikTok." }

        val videoOptions = options.filter { !it.container.isAudioOnly }
        val containerMatches = options.filter { it.container == container }
        val pool = when {
            container.isAudioOnly -> containerMatches.ifEmpty { options.filter { it.container.isAudioOnly }.ifEmpty { options } }
            containerMatches.isNotEmpty() -> containerMatches
            else -> videoOptions.ifEmpty { options }
        }

        if (container.isAudioOnly) {
            return pool.maxByOrNull { it.estimatedBytes } ?: pool.first()
        }

        return when (preference) {
            VideoQualityPreference.HIGHEST ->
                pool.maxWithOrNull(compareBy<VideoDownloadOption> { it.height }.thenBy { it.fps })
                    ?: pool.first()

            VideoQualityPreference.LOWEST ->
                pool.minWithOrNull(compareBy<VideoDownloadOption> { it.height }.thenBy { it.fps })
                    ?: pool.first()

            else -> {
                val cap = preference.maxHeight ?: Int.MAX_VALUE
                val underCap = pool.filter { it.height <= cap }
                if (underCap.isNotEmpty()) {
                    underCap.maxWithOrNull(compareBy<VideoDownloadOption> { it.height }.thenBy { it.fps })!!
                } else {
                    pool.minByOrNull { abs(it.height - cap) } ?: pool.first()
                }
            }
        }
    }
}
