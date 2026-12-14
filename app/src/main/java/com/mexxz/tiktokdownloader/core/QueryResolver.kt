package com.mexxz.tiktokdownloader.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object QueryResolver {

    fun extractIncomingQuery(sharedText: String): String {
        val trimmed = sharedText.trim()
        val ttUrl = Regex(
            """https?://(?:www\.|m\.|vm\.|vt\.)?tiktok\.com/\S+""",
            RegexOption.IGNORE_CASE
        )
            .find(trimmed)
            ?.value
            ?.trimEnd(',', '.', ')', ']', '"', '\'')
        if (!ttUrl.isNullOrBlank()) return ttUrl

        val anyUrl = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)
            .find(trimmed)
            ?.value
            ?.trimEnd(',', '.', ')', ']', '"', '\'')
        return if (!anyUrl.isNullOrBlank()) anyUrl else trimmed
    }

    suspend fun resolve(rawQuery: String): QueryResult = withContext(Dispatchers.IO) {
        val lines = rawQuery
            .lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        require(lines.isNotEmpty()) { "Enter a TikTok URL, @username, or search query." }

        if (lines.size == 1) {
            return@withContext resolveSingleQuery(lines.first())
        }

        val aggregatedVideos = mutableListOf<VideoItem>()
        val seenIds = HashSet<String>()
        for (line in lines) {
            val result = resolveSingleQuery(line)
            for (video in result.videos) {
                if (seenIds.add(video.id)) {
                    aggregatedVideos += video
                }
            }
        }
        QueryResult(
            kind = QueryResultKind.AGGREGATE,
            title = "${lines.size} links (${aggregatedVideos.size} videos)",
            videos = aggregatedVideos
        )
    }

    private suspend fun resolveSingleQuery(query: String): QueryResult {
        val trimmed = extractIncomingQuery(query)

        if (trimmed.startsWith("Search:", ignoreCase = true)) {
            val term = trimmed.substringAfter(":").trim()
            return TikTokExtractor.searchVideos(term)
        }

        val normalizedUrl = normalizeTikTokUrl(trimmed)
        if (normalizedUrl != null) {
            val profileUsername = TikTokExtractor.extractUsername(normalizedUrl)
            if (profileUsername != null) {
                return TikTokExtractor.fetchProfileVideos(profileUsername)
            }
            val details = TikTokExtractor.fetchVideoDetails(normalizedUrl)
            return QueryResult(
                kind = QueryResultKind.VIDEO,
                title = details.video.title,
                videos = listOf(details.video)
            )
        }

        val handle = TikTokExtractor.extractUsername(trimmed)
        if (handle != null) {
            return TikTokExtractor.fetchProfileVideos(handle)
        }

        return TikTokExtractor.searchVideos(trimmed)
    }

    private fun normalizeTikTokUrl(input: String): String? {
        if (input.startsWith("http://", ignoreCase = true) ||
            input.startsWith("https://", ignoreCase = true)
        ) {
            return input
        }
        if (input.contains("tiktok.com/", ignoreCase = true)) {
            return "https://$input"
        }
        return null
    }
}
