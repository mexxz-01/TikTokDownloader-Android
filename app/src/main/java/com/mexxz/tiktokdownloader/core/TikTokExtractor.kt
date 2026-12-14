package com.mexxz.tiktokdownloader.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object TikTokExtractor {
    private const val TIKWM_BASE = "https://www.tikwm.com"
    private const val TIKWM_VIDEO_API = "$TIKWM_BASE/api/"
    private const val TIKWM_USER_API = "$TIKWM_BASE/api/user/posts"
    private const val TIKWM_SEARCH_API = "$TIKWM_BASE/api/feed/search"

    @Volatile
    private lateinit var httpHelper: TikTokHttpClient

    fun init(helper: TikTokHttpClient) {
        httpHelper = helper
    }

    private fun client() = httpHelper.client
    private fun authCookies(): String = httpHelper.cookiesProvider().trim()

    suspend fun expandCanonicalUrl(rawUrl: String): String = withContext(Dispatchers.IO) {
        val clean = rawUrl.trim()
        val isShort = clean.contains("vm.tiktok.com", ignoreCase = true) ||
            clean.contains("vt.tiktok.com", ignoreCase = true) ||
            clean.contains("tiktok.com/t/", ignoreCase = true) ||
            clean.contains("m.tiktok.com/", ignoreCase = true)

        if (!isShort) return@withContext clean

        runCatching {
            val req = Request.Builder()
                .url(clean)
                .header("User-Agent", TikTokHttpClient.MOBILE_USER_AGENT)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .build()
            client().newCall(req).execute().use { resp ->
                resp.request.url.toString()
            }
        }.getOrDefault(clean)
    }

    fun extractVideoId(url: String): String? {
        Regex("""/(?:video|photo)/(\d{10,24})""").find(url)?.groupValues?.getOrNull(1)?.let { return it }
        Regex("""/v/(\d{10,24})""").find(url)?.groupValues?.getOrNull(1)?.let { return it }
        Regex("""[?&](?:item_id|aweme_id)=(\d{10,24})""").find(url)?.groupValues?.getOrNull(1)?.let { return it }
        return null
    }

    fun extractUsername(input: String): String? {
        val trimmed = input.trim()
        if (trimmed.startsWith("@") && !trimmed.contains(" ") && !trimmed.contains("/")) {
            return trimmed.removePrefix("@").trim()
        }
        val match = Regex("""tiktok\.com/@([A-Za-z0-9._]+)""", RegexOption.IGNORE_CASE)
            .find(trimmed)
            ?.groupValues
            ?.getOrNull(1)
        if (!match.isNullOrBlank() && !trimmed.contains("/video/") && !trimmed.contains("/photo/")) {
            return match
        }
        return null
    }

    suspend fun fetchVideoDetails(rawUrl: String): VideoDownloadDetails = withContext(Dispatchers.IO) {
        val canonicalUrl = expandCanonicalUrl(rawUrl)

        // Primary: TikWM API (fast, reliable HD No-Watermark + Standard + Watermarked + MP3 + Photo Carousel)
        val tikWmResult = runCatching { fetchFromTikWm(canonicalUrl) }
        val tikWmDetails = tikWmResult.getOrNull()
        if (tikWmDetails != null && tikWmDetails.options.isNotEmpty()) {
            return@withContext tikWmDetails
        }

        // Secondary: Direct TikTok Web Rehydration Scraper (supports user auth cookies for restricted clips)
        val webResult = runCatching { fetchFromTikTokWeb(canonicalUrl) }
        val webDetails = webResult.getOrNull()
        if (webDetails != null && webDetails.options.isNotEmpty()) {
            return@withContext webDetails
        }

        // Surface clearest error message
        val err = webResult.exceptionOrNull() ?: tikWmResult.exceptionOrNull()
        throw IllegalStateException(
            err?.message ?: "Unable to extract TikTok video. Check the link or sign in via TikTok Auth."
        )
    }

    private fun fetchFromTikWm(url: String): VideoDownloadDetails {
        val body = FormBody.Builder()
            .add("url", url)
            .add("hd", "1")
            .build()

        val req = Request.Builder()
            .url(TIKWM_VIDEO_API)
            .post(body)
            .header("User-Agent", TikTokHttpClient.USER_AGENT)
            .header("Accept", "application/json, text/plain, */*")
            .build()

        client().newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                error("TikTok resolver returned HTTP ${resp.code}")
            }
            val raw = resp.body?.string() ?: error("Empty response from TikTok resolver")
            if (!raw.trimStart().startsWith("{")) {
                error("Resolver returned non-JSON response")
            }
            val root = JSONObject(raw)
            if (root.optInt("code", -1) != 0) {
                val msg = root.optString("msg", "Failed to resolve TikTok post")
                error(msg)
            }
            val data = root.optJSONObject("data") ?: error("Missing video payload")
            return parseTikWmDataObject(data, fallbackUrl = url)
        }
    }

    private fun parseTikWmDataObject(data: JSONObject, fallbackUrl: String): VideoDownloadDetails {
        val id = data.optString("id").ifBlank { extractVideoId(fallbackUrl) ?: fallbackUrl.hashCode().toString() }
        val authorObj = data.optJSONObject("author")
        val uniqueId = authorObj?.optString("unique_id").orEmpty()
        val nickname = authorObj?.optString("nickname").orEmpty()
        val authorDisplay = when {
            uniqueId.isNotBlank() -> "@$uniqueId"
            nickname.isNotBlank() -> nickname
            else -> "TikTok Creator"
        }

        val rawTitle = data.optString("title", "").trim()
        val title = rawTitle.ifBlank { "TikTok by $authorDisplay ($id)" }
        val duration = data.optLong("duration", 0L)
        val cover = normalizeMediaUrl(
            data.optString("origin_cover").ifBlank { data.optString("cover") }
        ).takeIf { it.isNotBlank() }

        val createTime = data.optLong("create_time", 0L)
        val uploadDate = if (createTime > 0L) {
            SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(createTime * 1000L))
        } else null
        val playCount = data.optLong("play_count", -1L).takeIf { it >= 0L }

        val photoUrls = buildList {
            val images = data.optJSONArray("images")
            if (images != null) {
                for (i in 0 until images.length()) {
                    val imgUrl = normalizeMediaUrl(images.optString(i))
                    if (imgUrl.startsWith("http")) add(imgUrl)
                }
            }
        }

        val canonicalVideoUrl = if (uniqueId.isNotBlank() && id.all(Char::isDigit)) {
            if (photoUrls.isNotEmpty()) "https://www.tiktok.com/@$uniqueId/photo/$id"
            else "https://www.tiktok.com/@$uniqueId/video/$id"
        } else {
            fallbackUrl
        }

        val videoItem = VideoItem(
            id = id,
            url = canonicalVideoUrl,
            title = title,
            author = authorDisplay,
            durationSeconds = duration,
            thumbnailUrl = cover,
            uploadDate = uploadDate,
            viewCount = playCount,
            photoUrls = photoUrls
        )

        val options = mutableListOf<VideoDownloadOption>()
        val seenUrls = HashSet<String>()

        val hdPlay = normalizeMediaUrl(data.optString("hdplay"))
        val hdSize = data.optLong("hd_size", -1L)
        if (hdPlay.startsWith("http") && seenUrls.add(hdPlay)) {
            options += VideoDownloadOption(
                container = DownloadContainer.MP4,
                qualityLabel = "1080p HD • No Watermark",
                height = 1080,
                fps = 60,
                isMuxedAlready = true,
                videoStream = StreamSource(
                    url = hdPlay,
                    contentLength = hdSize,
                    bitrate = 0,
                    resolutionLabel = "1080p",
                    height = 1080,
                    fps = 60,
                    codec = "H.264",
                    formatSuffix = "mp4"
                ),
                audioStream = null,
                estimatedBytes = hdSize.coerceAtLeast(0L)
            )
        }

        val stdPlay = normalizeMediaUrl(data.optString("play"))
        val stdSize = data.optLong("size", -1L)
        if (stdPlay.startsWith("http") && seenUrls.add(stdPlay)) {
            options += VideoDownloadOption(
                container = DownloadContainer.MP4,
                qualityLabel = if (hdPlay.isBlank()) "720p HD • No Watermark" else "720p Standard • No Watermark",
                height = 720,
                fps = 30,
                isMuxedAlready = true,
                videoStream = StreamSource(
                    url = stdPlay,
                    contentLength = stdSize,
                    bitrate = 0,
                    resolutionLabel = "720p",
                    height = 720,
                    fps = 30,
                    codec = "H.264",
                    formatSuffix = "mp4"
                ),
                audioStream = null,
                estimatedBytes = stdSize.coerceAtLeast(0L)
            )
        }

        val wmPlay = normalizeMediaUrl(data.optString("wmplay"))
        val wmSize = data.optLong("wm_size", -1L)
        if (wmPlay.startsWith("http") && seenUrls.add(wmPlay)) {
            options += VideoDownloadOption(
                container = DownloadContainer.MP4,
                qualityLabel = "576p • With Watermark",
                height = 576,
                fps = 30,
                isMuxedAlready = true,
                videoStream = StreamSource(
                    url = wmPlay,
                    contentLength = wmSize,
                    bitrate = 0,
                    resolutionLabel = "576p",
                    height = 576,
                    fps = 30,
                    codec = "H.264",
                    formatSuffix = "mp4"
                ),
                audioStream = null,
                estimatedBytes = wmSize.coerceAtLeast(0L)
            )
        }

        if (photoUrls.isNotEmpty()) {
            options += VideoDownloadOption(
                container = DownloadContainer.MP4,
                qualityLabel = "Photo Carousel (${photoUrls.size} Slides)",
                height = 1080,
                fps = 30,
                isMuxedAlready = true,
                videoStream = null,
                audioStream = null,
                estimatedBytes = 0L,
                photoUrls = photoUrls
            )
        }

        val musicInfo = data.optJSONObject("music_info")
        val musicUrl = normalizeMediaUrl(
            data.optString("music").ifBlank { musicInfo?.optString("play").orEmpty() }
        )
        if (musicUrl.startsWith("http") && seenUrls.add(musicUrl)) {
            val musicTitle = musicInfo?.optString("title").orEmpty().ifBlank { "Original Sound" }
            options += VideoDownloadOption(
                container = DownloadContainer.MP3,
                qualityLabel = "128 kbps • $musicTitle",
                height = 0,
                fps = 0,
                isMuxedAlready = true,
                videoStream = null,
                audioStream = StreamSource(
                    url = musicUrl,
                    contentLength = -1L,
                    bitrate = 128_000,
                    resolutionLabel = null,
                    height = 0,
                    fps = 0,
                    codec = "MP3",
                    formatSuffix = "mp3"
                ),
                estimatedBytes = 0L
            )
        }

        return VideoDownloadDetails(
            video = videoItem,
            options = options,
            subtitles = emptyList()
        )
    }

    private fun fetchFromTikTokWeb(url: String): VideoDownloadDetails {
        val cookies = authCookies()
        val reqBuilder = Request.Builder()
            .url(url)
            .header("User-Agent", TikTokHttpClient.USER_AGENT)
            .header("Referer", "https://www.tiktok.com/")
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "en-US,en;q=0.9")

        if (cookies.isNotBlank()) {
            reqBuilder.header("Cookie", cookies)
        }

        val html: String
        val responseCookies: String
        client().newCall(reqBuilder.build()).execute().use { resp ->
            if (!resp.isSuccessful) {
                error("TikTok webpage returned HTTP ${resp.code}")
            }
            val setCookies = resp.headers("Set-Cookie").mapNotNull { raw ->
                raw.substringBefore(';').trim().takeIf { it.contains('=') }
            }
            responseCookies = mergeCookies(cookies, setCookies)
            html = resp.body?.string() ?: error("Empty TikTok page response")
        }

        val streamHeaders = buildMap {
            put("User-Agent", TikTokHttpClient.USER_AGENT)
            put("Referer", "https://www.tiktok.com/")
            if (responseCookies.isNotBlank()) {
                put("Cookie", responseCookies)
            }
        }

        val itemStruct = extractItemStructFromHtml(html)
            ?: error("Could not locate TikTok media payload in page.")

        return parseTikTokItemStruct(itemStruct, url, streamHeaders)
    }

    private fun extractItemStructFromHtml(html: String): JSONObject? {
        val universalRegex = Regex(
            """<script\s+id="__UNIVERSAL_DATA_FOR_REHYDRATION__"[^>]*>(.*?)</script>""",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
        )
        universalRegex.find(html)?.groupValues?.getOrNull(1)?.let { jsonStr ->
            runCatching {
                val root = JSONObject(jsonStr)
                val scope = root.optJSONObject("__DEFAULT_SCOPE__")
                val videoDetail = scope?.optJSONObject("webapp.video-detail")
                val itemStruct = videoDetail?.optJSONObject("itemInfo")?.optJSONObject("itemStruct")
                if (itemStruct != null) return itemStruct
            }
        }

        val sigiRegex = Regex(
            """<script\s+id="SIGI_STATE"[^>]*>(.*?)</script>""",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
        )
        sigiRegex.find(html)?.groupValues?.getOrNull(1)?.let { jsonStr ->
            runCatching {
                val root = JSONObject(jsonStr)
                val itemModule = root.optJSONObject("ItemModule")
                val firstKey = itemModule?.keys()?.asSequence()?.firstOrNull()
                if (firstKey != null) {
                    return itemModule.optJSONObject(firstKey)
                }
            }
        }
        return null
    }

    private fun parseTikTokItemStruct(
        item: JSONObject,
        canonicalUrl: String,
        streamHeaders: Map<String, String>
    ): VideoDownloadDetails {
        val id = item.optString("id").ifBlank { extractVideoId(canonicalUrl) ?: canonicalUrl.hashCode().toString() }
        val authorObj = item.optJSONObject("author")
        val uniqueId = authorObj?.optString("uniqueId").orEmpty()
        val nickname = authorObj?.optString("nickname").orEmpty()
        val authorDisplay = when {
            uniqueId.isNotBlank() -> "@$uniqueId"
            nickname.isNotBlank() -> nickname
            else -> "TikTok Creator"
        }
        val title = item.optString("desc", "").trim().ifBlank { "TikTok by $authorDisplay ($id)" }
        val videoObj = item.optJSONObject("video")
        val duration = videoObj?.optLong("duration", 0L) ?: 0L
        val cover = videoObj?.optString("originCover")?.ifBlank { videoObj.optString("cover") }
            ?.takeIf { it.isNotBlank() }

        val createTime = item.optLong("createTime", 0L)
        val uploadDate = if (createTime > 0L) {
            SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(createTime * 1000L))
        } else null
        val playCount = item.optJSONObject("stats")?.optLong("playCount", -1L)?.takeIf { it >= 0L }

        val photoUrls = buildList {
            val images = item.optJSONObject("imagePost")?.optJSONArray("images")
            if (images != null) {
                for (i in 0 until images.length()) {
                    val imgObj = images.optJSONObject(i) ?: continue
                    val urlList = imgObj.optJSONObject("imageURL")?.optJSONArray("urlList")
                    val first = urlList?.optString(0).orEmpty()
                    if (first.startsWith("http")) add(first)
                }
            }
        }

        val videoItem = VideoItem(
            id = id,
            url = canonicalUrl,
            title = title,
            author = authorDisplay,
            durationSeconds = duration,
            thumbnailUrl = cover,
            uploadDate = uploadDate,
            viewCount = playCount,
            photoUrls = photoUrls
        )

        val options = mutableListOf<VideoDownloadOption>()
        val seenKeys = HashSet<String>()

        // Parse adaptive bitrateInfo streams (best quality first)
        val bitrateInfo = videoObj?.optJSONArray("bitrateInfo")
        if (bitrateInfo != null) {
            val parsedStreams = mutableListOf<StreamSource>()
            for (i in 0 until bitrateInfo.length()) {
                val entry = bitrateInfo.optJSONObject(i) ?: continue
                val playAddr = entry.optJSONObject("PlayAddr") ?: continue
                val urlList = playAddr.optJSONArray("UrlList")
                val streamUrl = (0 until (urlList?.length() ?: 0))
                    .mapNotNull { urlList?.optString(it) }
                    .firstOrNull { it.startsWith("http") } ?: continue

                val w = playAddr.optInt("Width", 0)
                val h = playAddr.optInt("Height", 0)
                val qualityTier = when {
                    w > 0 && h > 0 -> minOf(w, h)
                    h > 0 -> h
                    else -> 720
                }
                val codecRaw = entry.optString("CodecType", "h264").lowercase(Locale.US)
                val codecTag = when {
                    codecRaw.contains("bytevc1") || codecRaw.contains("hevc") || codecRaw.contains("265") -> "HEVC"
                    else -> "H.264"
                }
                val bitrate = entry.optInt("Bitrate", 0)
                val dataSize = playAddr.optString("DataSize").toLongOrNull() ?: -1L
                parsedStreams += StreamSource(
                    url = streamUrl,
                    contentLength = dataSize,
                    bitrate = bitrate,
                    resolutionLabel = "${qualityTier}p",
                    height = qualityTier,
                    fps = 30,
                    codec = codecTag,
                    formatSuffix = "mp4",
                    headers = streamHeaders
                )
            }

            parsedStreams
                .sortedWith(compareByDescending<StreamSource> { it.height }.thenByDescending { it.bitrate })
                .forEach { src ->
                    val key = "${src.height}:${src.codec}"
                    if (seenKeys.add(key)) {
                        options += VideoDownloadOption(
                            container = DownloadContainer.MP4,
                            qualityLabel = "${src.height}p • ${src.codec ?: "H.264"} • No Watermark",
                            height = src.height,
                            fps = src.fps,
                            isMuxedAlready = true,
                            videoStream = src,
                            audioStream = null,
                            estimatedBytes = src.contentLength.coerceAtLeast(0L)
                        )
                    }
                }
        }

        // Fallback direct playAddr / downloadAddr
        val playAddrUrl = videoObj?.optString("playAddr").orEmpty()
        if (playAddrUrl.startsWith("http") && options.none { !it.container.isAudioOnly }) {
            options += VideoDownloadOption(
                container = DownloadContainer.MP4,
                qualityLabel = "HD • No Watermark",
                height = 720,
                fps = 30,
                isMuxedAlready = true,
                videoStream = StreamSource(
                    url = playAddrUrl,
                    contentLength = -1L,
                    bitrate = 0,
                    resolutionLabel = "720p",
                    height = 720,
                    fps = 30,
                    codec = "H.264",
                    formatSuffix = "mp4",
                    headers = streamHeaders
                ),
                audioStream = null,
                estimatedBytes = 0L
            )
        }

        val downloadAddrUrl = videoObj?.optString("downloadAddr").orEmpty()
        if (downloadAddrUrl.startsWith("http") && downloadAddrUrl != playAddrUrl) {
            options += VideoDownloadOption(
                container = DownloadContainer.MP4,
                qualityLabel = "576p • With Watermark",
                height = 576,
                fps = 30,
                isMuxedAlready = true,
                videoStream = StreamSource(
                    url = downloadAddrUrl,
                    contentLength = -1L,
                    bitrate = 0,
                    resolutionLabel = "576p",
                    height = 576,
                    fps = 30,
                    codec = "H.264",
                    formatSuffix = "mp4",
                    headers = streamHeaders
                ),
                audioStream = null,
                estimatedBytes = 0L
            )
        }

        if (photoUrls.isNotEmpty()) {
            options += VideoDownloadOption(
                container = DownloadContainer.MP4,
                qualityLabel = "Photo Carousel (${photoUrls.size} Slides)",
                height = 1080,
                fps = 30,
                isMuxedAlready = true,
                videoStream = null,
                audioStream = null,
                estimatedBytes = 0L,
                photoUrls = photoUrls
            )
        }

        // Original sound audio
        val musicObj = item.optJSONObject("music")
        val musicPlay = musicObj?.optString("playUrl").orEmpty()
        if (musicPlay.startsWith("http")) {
            val musicTitle = musicObj?.optString("title").orEmpty().ifBlank { "Original Sound" }
            val isM4a = musicPlay.contains("mp4", ignoreCase = true) || musicPlay.contains("m4a", ignoreCase = true)
            val audioContainer = if (isM4a) DownloadContainer.M4A else DownloadContainer.MP3
            options += VideoDownloadOption(
                container = audioContainer,
                qualityLabel = "128 kbps • $musicTitle",
                height = 0,
                fps = 0,
                isMuxedAlready = true,
                videoStream = null,
                audioStream = StreamSource(
                    url = musicPlay,
                    contentLength = -1L,
                    bitrate = 128_000,
                    resolutionLabel = null,
                    height = 0,
                    fps = 0,
                    codec = audioContainer.extension.uppercase(Locale.US),
                    formatSuffix = audioContainer.extension,
                    headers = streamHeaders
                ),
                estimatedBytes = 0L
            )
        }

        val subtitles = buildList {
            val subArr = videoObj?.optJSONArray("subtitleInfos")
            if (subArr != null) {
                for (i in 0 until subArr.length()) {
                    val sub = subArr.optJSONObject(i) ?: continue
                    val subUrl = sub.optString("Url")
                    if (!subUrl.startsWith("http")) continue
                    val lang = sub.optString("LanguageCodeName", "en")
                    val fmt = sub.optString("Format", "webvtt").lowercase(Locale.US)
                    val ext = if (fmt.contains("srt")) "srt" else "vtt"
                    add(
                        SubtitleOption(
                            languageTag = lang,
                            displayName = lang,
                            url = subUrl,
                            extension = ext,
                            isAutoGenerated = sub.optString("Source").equals("ASR", ignoreCase = true)
                        )
                    )
                }
            }
        }

        return VideoDownloadDetails(
            video = videoItem,
            options = options,
            subtitles = subtitles
        )
    }

    suspend fun fetchProfileVideos(usernameRaw: String): QueryResult = withContext(Dispatchers.IO) {
        val username = usernameRaw.removePrefix("@").trim()
        require(username.isNotBlank()) { "Enter a valid TikTok @username." }

        // Strategy 1: TikWM user posts API
        val tikWmList = runCatching {
            val encoded = URLEncoder.encode(username, "UTF-8")
            val req = Request.Builder()
                .url("$TIKWM_USER_API?unique_id=$encoded&count=30")
                .header("User-Agent", TikTokHttpClient.USER_AGENT)
                .header("Accept", "application/json")
                .build()
            client().newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                val raw = resp.body?.string().orEmpty()
                if (!raw.trimStart().startsWith("{")) error("Non-JSON response")
                val root = JSONObject(raw)
                if (root.optInt("code", -1) != 0) error(root.optString("msg", "Profile lookup failed"))
                val videosArr = root.optJSONObject("data")?.optJSONArray("videos") ?: JSONArray()
                parseTikWmVideoList(videosArr)
            }
        }.getOrNull()

        if (!tikWmList.isNullOrEmpty()) {
            return@withContext QueryResult(
                kind = QueryResultKind.PROFILE,
                title = "@$username",
                videos = tikWmList
            )
        }

        // Strategy 2: Direct TikTok profile webpage
        val webVideos = runCatching {
            val profileUrl = "https://www.tiktok.com/@$username"
            val reqBuilder = Request.Builder()
                .url(profileUrl)
                .header("User-Agent", TikTokHttpClient.USER_AGENT)
                .header("Referer", "https://www.tiktok.com/")
                .header("Accept-Language", "en-US,en;q=0.9")
            val cookies = authCookies()
            if (cookies.isNotBlank()) reqBuilder.header("Cookie", cookies)

            client().newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) error("TikTok profile returned HTTP ${resp.code}")
                val html = resp.body?.string().orEmpty()
                extractProfileVideosFromHtml(html, username)
            }
        }.getOrElse { emptyList() }

        if (webVideos.isEmpty()) {
            error("Unable to load videos for @$username. Try pasting an individual TikTok video link or sign in via TikTok Auth.")
        }

        QueryResult(
            kind = QueryResultKind.PROFILE,
            title = "@$username",
            videos = webVideos
        )
    }

    suspend fun searchVideos(keywords: String): QueryResult = withContext(Dispatchers.IO) {
        val term = keywords.trim()
        require(term.isNotBlank()) { "Enter a TikTok URL or search keywords." }

        val encoded = URLEncoder.encode(term, "UTF-8")
        val req = Request.Builder()
            .url("$TIKWM_SEARCH_API?keywords=$encoded&count=30")
            .header("User-Agent", TikTokHttpClient.USER_AGENT)
            .header("Accept", "application/json")
            .build()

        val videos = runCatching {
            client().newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                val raw = resp.body?.string().orEmpty()
                if (!raw.trimStart().startsWith("{")) error("Protected by challenge")
                val root = JSONObject(raw)
                if (root.optInt("code", -1) != 0) error(root.optString("msg", "Search failed"))
                val arr = root.optJSONObject("data")?.optJSONArray("videos") ?: JSONArray()
                parseTikWmVideoList(arr)
            }
        }.getOrElse {
            error("TikTok search is temporarily protected. Paste a TikTok video link, vm.tiktok.com / vt.tiktok.com short link, or @username.")
        }

        if (videos.isEmpty()) {
            error("No TikTok videos found for \"$term\".")
        }

        QueryResult(
            kind = QueryResultKind.SEARCH,
            title = "Search: $term",
            videos = videos.take(40)
        )
    }

    private fun parseTikWmVideoList(arr: JSONArray): List<VideoItem> {
        val list = mutableListOf<VideoItem>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val vidId = obj.optString("video_id").ifBlank { obj.optString("id") }
            if (vidId.isBlank()) continue
            val details = parseTikWmDataObject(obj, "https://www.tiktok.com/video/$vidId")
            list += details.video
        }
        return list
    }

    private fun extractProfileVideosFromHtml(html: String, username: String): List<VideoItem> {
        val result = mutableListOf<VideoItem>()
        val sigiRegex = Regex(
            """<script\s+id="SIGI_STATE"[^>]*>(.*?)</script>""",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
        )
        sigiRegex.find(html)?.groupValues?.getOrNull(1)?.let { jsonStr ->
            runCatching {
                val root = JSONObject(jsonStr)
                val itemModule = root.optJSONObject("ItemModule") ?: return@runCatching
                val keys = itemModule.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val item = itemModule.optJSONObject(k) ?: continue
                    val id = item.optString("id", k)
                    val url = "https://www.tiktok.com/@$username/video/$id"
                    result += parseTikTokItemStruct(item, url, emptyMap()).video
                }
            }
        }
        return result
    }

    private fun normalizeMediaUrl(url: String): String {
        val trimmed = url.trim()
        if (trimmed.isBlank()) return ""
        return if (trimmed.startsWith("/")) "$TIKWM_BASE$trimmed" else trimmed
    }

    private fun mergeCookies(baseCookies: String, setCookiePairs: List<String>): String {
        val map = LinkedHashMap<String, String>()
        baseCookies.split(';').forEach { part ->
            val idx = part.indexOf('=')
            if (idx > 0) {
                map[part.substring(0, idx).trim()] = part.substring(idx + 1).trim()
            }
        }
        setCookiePairs.forEach { part ->
            val idx = part.indexOf('=')
            if (idx > 0) {
                map[part.substring(0, idx).trim()] = part.substring(idx + 1).trim()
            }
        }
        return map.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }
}
