package com.example.network

import android.content.Context
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.os.Build
import android.webkit.CookieManager
import com.example.core.DeviceCapabilitiesInspector
import com.example.core.DeviceMediaCapabilities
import com.example.data.model.HdrFormat
import com.example.data.model.InspectedMedia
import com.example.data.model.QualityTier
import com.example.data.model.VideoStreamInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLDecoder
import java.util.UUID
import java.util.concurrent.TimeUnit

sealed class ExtractionResult {
    data class Success(val media: InspectedMedia) : ExtractionResult()
    data class Error(val message: String, val requiresBrowserAuth: Boolean = false) : ExtractionResult()
}

class VideoStreamExtractor(
    private val context: Context,
    val okHttpClient: OkHttpClient = defaultOkHttpClient()
) {

    suspend fun inspectUrl(rawUrl: String): ExtractionResult = withContext(Dispatchers.IO) {
        val cleanedUrl = normalizeInputUrl(rawUrl)
        if (cleanedUrl == null) {
            return@withContext ExtractionResult.Error("Please enter a valid http/https Facebook or direct video URL.")
        }

        val capabilities = DeviceCapabilitiesInspector.inspect(context)

        // First, check if the URL itself points directly to a video resource.
        val headInfo = probeHttpHeaders(cleanedUrl)
        if (headInfo.contentType.startsWith("video/", ignoreCase = true) ||
            looksLikeDirectVideoUrl(cleanedUrl)
        ) {
            val probed = probeSingleStream(
                candidate = CandidateStream(
                    url = headInfo.finalUrl,
                    hintWidth = 0,
                    hintHeight = 0,
                    hintFps = 0f,
                    hintBitrate = 0L,
                    hintCodec = null,
                    labelHint = "Direct Stream"
                ),
                capabilities = capabilities,
                isOriginal = true
            )
            return@withContext ExtractionResult.Success(
                InspectedMedia(
                    sourceUrl = rawUrl.trim(),
                    canonicalUrl = headInfo.finalUrl,
                    title = guessTitleFromUrl(headInfo.finalUrl),
                    author = "Direct Video Stream",
                    thumbnailUrl = null,
                    durationMs = probed.durationMs,
                    streams = listOf(probed),
                    extractionSource = "Direct Media Probe"
                )
            )
        }

        // Fetch HTML page (honoring WebView cookies if user signed in via WebView helper).
        val cookies = runCatching { CookieManager.getInstance().getCookie(cleanedUrl) }.getOrNull()
        val requestBuilder = Request.Builder()
            .url(cleanedUrl)
            .header("User-Agent", DESKTOP_USER_AGENT)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "en-US,en;q=0.9")
            .header("Sec-Fetch-Mode", "navigate")
        if (!cookies.isNullOrBlank()) {
            requestBuilder.header("Cookie", cookies)
        }

        val response = runCatching { okHttpClient.newCall(requestBuilder.build()).execute() }.getOrElse { err ->
            return@withContext ExtractionResult.Error("Network error while fetching URL: ${err.localizedMessage ?: "Connection failed"}")
        }

        val finalUrl = response.request.url.toString()
        val body = response.use { res ->
            if (!res.isSuccessful) {
                return@withContext ExtractionResult.Error(
                    "Server returned HTTP ${res.code}. The post may be private or rate-limited.",
                    requiresBrowserAuth = res.code == 401 || res.code == 403
                )
            }
            val ct = res.header("Content-Type").orEmpty()
            if (ct.startsWith("video/", ignoreCase = true)) {
                val probed = probeSingleStream(
                    candidate = CandidateStream(finalUrl, 0, 0, 0f, 0L, null, "Direct Stream"),
                    capabilities = capabilities,
                    isOriginal = true
                )
                return@withContext ExtractionResult.Success(
                    InspectedMedia(
                        sourceUrl = rawUrl.trim(),
                        canonicalUrl = finalUrl,
                        title = guessTitleFromUrl(finalUrl),
                        author = "Direct Video Stream",
                        thumbnailUrl = null,
                        durationMs = probed.durationMs,
                        streams = listOf(probed),
                        extractionSource = "Direct Redirect Stream"
                    )
                )
            }
            res.body?.string().orEmpty()
        }

        if (body.isBlank()) {
            return@withContext ExtractionResult.Error("Empty response received from URL.")
        }

        val parsed = parseFacebookHtml(body, finalUrl)
        if (parsed.candidates.isEmpty()) {
            val isLoginWall = body.contains("login_form", ignoreCase = true) ||
                body.contains("/login/", ignoreCase = true) ||
                body.contains("checkpoint", ignoreCase = true)
            return@withContext ExtractionResult.Error(
                message = if (isLoginWall) {
                    "This Facebook video requires an active session or is private. Open Web Browser to sign in and capture the video page, or paste a public/direct stream URL."
                } else {
                    "No downloadable video streams were exposed on this page. Try opening it in Web Browser or pasting a direct video stream URL."
                },
                requiresBrowserAuth = true
            )
        }

        // Probe every discovered stream concurrently for true resolution, FPS, HDR, codec, bitrate, size.
        val probedStreams = coroutineScope {
            parsed.candidates.distinctBy { it.url }.take(10).map { candidate ->
                async {
                    probeSingleStream(candidate, capabilities, isOriginal = false)
                }
            }.awaitAll()
        }

        val sorted = probedStreams
            .sortedWith(
                compareByDescending<VideoStreamInfo> { minOf(it.width, it.height) }
                    .thenByDescending { it.fps }
                    .thenByDescending { it.bitrateBps }
                    .thenByDescending { it.fileSizeBytes }
            )
            .mapIndexed { index, stream ->
                if (index == 0) stream.copy(isOriginalSource = true) else stream
            }

        val durationMs = sorted.maxOfOrNull { it.durationMs } ?: 0L

        ExtractionResult.Success(
            InspectedMedia(
                sourceUrl = rawUrl.trim(),
                canonicalUrl = finalUrl,
                title = parsed.title.ifBlank { guessTitleFromUrl(finalUrl) },
                author = parsed.author.ifBlank { "Facebook Video" },
                thumbnailUrl = parsed.thumbnailUrl,
                durationMs = durationMs,
                streams = sorted,
                extractionSource = "Facebook Stream Parser"
            )
        )
    }

    suspend fun inspectHtmlCapture(
        pageUrl: String,
        htmlContent: String,
        discoveredVideoUrls: List<String> = emptyList()
    ): ExtractionResult = withContext(Dispatchers.IO) {
        val capabilities = DeviceCapabilitiesInspector.inspect(context)
        val parsed = parseFacebookHtml(htmlContent, pageUrl)
        val extraCandidates = discoveredVideoUrls
            .filter { it.startsWith("http") }
            .map { CandidateStream(it, 0, 0, 0f, 0L, null, "Captured Stream") }

        val combined = if (parsed.candidates.isNotEmpty()) {
            parsed.candidates.distinctBy { it.url }
        } else {
            extraCandidates.distinctBy { it.url }
        }
        if (combined.isEmpty()) {
            return@withContext ExtractionResult.Error(
                "No video stream detected yet on this page. Start playing the video inside the browser and tap Capture."
            )
        }

        val probed = coroutineScope {
            combined.take(8).map { candidate ->
                async { probeSingleStream(candidate, capabilities, isOriginal = false) }
            }.awaitAll()
        }

        val sorted = probed
            .sortedWith(
                compareByDescending<VideoStreamInfo> { minOf(it.width, it.height) }
                    .thenByDescending { it.fps }
                    .thenByDescending { it.bitrateBps }
            )
            .mapIndexed { index, stream ->
                if (index == 0) stream.copy(isOriginalSource = true) else stream
            }

        ExtractionResult.Success(
            InspectedMedia(
                sourceUrl = pageUrl,
                canonicalUrl = pageUrl,
                title = parsed.title.ifBlank { "Captured Facebook Video" },
                author = parsed.author.ifBlank { "Facebook" },
                thumbnailUrl = parsed.thumbnailUrl,
                durationMs = sorted.maxOfOrNull { it.durationMs } ?: 0L,
                streams = sorted,
                extractionSource = "In-App Web Capture"
            )
        )
    }

    private data class CandidateStream(
        val url: String,
        val hintWidth: Int,
        val hintHeight: Int,
        val hintFps: Float,
        val hintBitrate: Long,
        val hintCodec: String?,
        val labelHint: String
    )

    private data class ParsedHtmlResult(
        val title: String,
        val author: String,
        val thumbnailUrl: String?,
        val candidates: List<CandidateStream>
    )

    private data class HttpHeaderInfo(
        val finalUrl: String,
        val contentLength: Long,
        val contentType: String,
        val supportsRange: Boolean,
        val eTag: String?
    )

    private fun parseFacebookHtml(html: String, baseUrl: String): ParsedHtmlResult {
        val candidates = mutableListOf<CandidateStream>()
        val canonicalUrl = extractMetaContent(html, "og:url")
            ?: extractMetaContent(html, "al:android:url")
            ?: Regex("""<link[^>]+rel=["']canonical["'][^>]+href=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
                .find(html)?.groupValues?.get(1)
        val targetVideoId = extractFacebookVideoId(baseUrl)
            ?: canonicalUrl?.let { extractFacebookVideoId(it) }

        val jsonKeys = listOf(
            "browser_native_hd_url" to "Native HD",
            "playable_url_quality_hd" to "HD Stream",
            "hd_src_no_ratelimit" to "HD Original",
            "hd_src" to "HD",
            "browser_native_sd_url" to "Native SD",
            "playable_url" to "SD Stream",
            "sd_src_no_ratelimit" to "SD",
            "sd_src" to "SD"
        )

        // Scope extraction tightly to the requested target video node so suggested "Up Next" reels never hijack downloads
        val scopedSlices = if (!targetVideoId.isNullOrBlank()) {
            extractSlicesForVideoId(html, targetVideoId)
        } else {
            emptyList()
        }

        val activeSlices = if (scopedSlices.isNotEmpty()) {
            scopedSlices
        } else {
            val firstAnchor = Regex(""""(?:browser_native_hd_url|browser_native_sd_url|playable_url_quality_hd|playable_url|hd_src)"\s*:""")
                .find(html)?.range?.first
            if (firstAnchor != null) {
                val start = (firstAnchor - 3500).coerceAtLeast(0)
                val end = (firstAnchor + 14_000).coerceAtMost(html.length)
                listOf(html.substring(start, end))
            } else {
                emptyList()
            }
        }

        for (slice in activeSlices) {
            for ((key, label) in jsonKeys) {
                val regex = Regex(""""$key"\s*:\s*"((?:\\.|[^"\\])*)"""")
                val match = regex.find(slice)
                if (match != null) {
                    val raw = unescapeJsonUrl(match.groupValues[1])
                    if (raw.startsWith("http")) {
                        candidates += CandidateStream(raw, 0, 0, 0f, 0L, null, label)
                    }
                }
            }

            val unescapedSlice = slice.replace("\\u003C", "<")
                .replace("\\u003E", ">")
                .replace("\\/", "/")
                .replace("&amp;", "&")
            val mpdBlock = Regex("""<MPD\b.*?</MPD>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
                .find(unescapedSlice)?.value ?: unescapedSlice
            val repRegex = Regex(
                """<Representation[^>]*mimeType="video/[^"]*"[^>]*>.*?</Representation>""",
                setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
            )
            repRegex.findAll(mpdBlock).forEach { match ->
                val block = match.value
                val baseUrlMatch = Regex("""<BaseURL>([^<]+)</BaseURL>""").find(block)
                if (baseUrlMatch != null) {
                    val streamUrl = unescapeJsonUrl(baseUrlMatch.groupValues[1].trim())
                    if (streamUrl.startsWith("http")) {
                        val w = Regex("""width="(\d+)"""").find(block)?.groupValues?.get(1)?.toIntOrNull() ?: 0
                        val h = Regex("""height="(\d+)"""").find(block)?.groupValues?.get(1)?.toIntOrNull() ?: 0
                        val bw = Regex("""bandwidth="(\d+)"""").find(block)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
                        val fps = Regex("""frameRate="(\d+(?:\.\d+)?)"""").find(block)?.groupValues?.get(1)?.toFloatOrNull() ?: 0f
                        val codecs = Regex("""codecs="([^"]+)"""").find(block)?.groupValues?.get(1)
                        candidates += CandidateStream(streamUrl, w, h, fps, bw, codecs, "DASH Video")
                    }
                }
            }
        }

        // OpenGraph meta tags strictly belong to the requested primary post
        val ogVideo = extractMetaContent(html, "og:video:secure_url")
            ?: extractMetaContent(html, "og:video")
            ?: extractMetaContent(html, "og:video:url")
        if (!ogVideo.isNullOrBlank() && ogVideo.startsWith("http")) {
            val ogW = extractMetaContent(html, "og:video:width")?.toIntOrNull() ?: 0
            val ogH = extractMetaContent(html, "og:video:height")?.toIntOrNull() ?: 0
            candidates += CandidateStream(unescapeJsonUrl(ogVideo), ogW, ogH, 0f, 0L, null, "OG Stream")
        }

        val title = extractMetaContent(html, "og:title")
            ?: Regex("""<title[^>]*>([^<]+)</title>""", RegexOption.IGNORE_CASE)
                .find(html)?.groupValues?.get(1)?.trim()
            ?: ""

        val author = extractMetaContent(html, "og:site_name")
            ?: Regex(""""ownerName"\s*:\s*"([^"]+)"""").find(html)?.groupValues?.get(1)
            ?: if (baseUrl.contains("facebook.com", ignoreCase = true)) "Facebook" else ""

        val thumbnail = extractMetaContent(html, "og:image")?.let { unescapeJsonUrl(it) }

        return ParsedHtmlResult(
            title = decodeHtmlEntities(title),
            author = decodeHtmlEntities(author),
            thumbnailUrl = thumbnail,
            candidates = candidates
        )
    }

    private fun extractSlicesForVideoId(html: String, targetVideoId: String): List<String> {
        val escapedId = Regex.escape(targetVideoId)
        val idRegex = Regex(""""(?:video_id|id)"\s*:\s*"$escapedId"""")
        val otherIdRegex = Regex(""""video_id"\s*:\s*"(\d+)"""")
        val slices = mutableListOf<String>()

        idRegex.findAll(html).take(4).forEach { match ->
            val anchor = match.range.first
            var start = (anchor - 4_500).coerceAtLeast(0)
            var end = (anchor + 14_000).coerceAtMost(html.length)

            // Trim slice boundaries at any neighboring foreign video_id so Up-Next streams stay excluded
            otherIdRegex.findAll(html.substring(start, end)).forEach { other ->
                val otherId = other.groupValues[1]
                if (otherId != targetVideoId) {
                    val absPos = start + other.range.first
                    if (absPos < anchor && absPos + other.value.length > start) {
                        start = absPos + other.value.length
                    } else if (absPos > anchor && absPos < end) {
                        end = absPos
                    }
                }
            }
            if (end > start) {
                slices += html.substring(start, end)
            }
        }
        return slices
    }

    private suspend fun probeSingleStream(
        candidate: CandidateStream,
        capabilities: DeviceMediaCapabilities,
        isOriginal: Boolean
    ): VideoStreamInfo {
        val headersInfo = probeHttpHeaders(candidate.url)
        val mediaMeta = withTimeoutOrNull(7_000L) {
            inspectRemoteMediaTracks(headersInfo.finalUrl)
        }

        val width = (mediaMeta?.width ?: 0).takeIf { it > 0 } ?: candidate.hintWidth
        val height = (mediaMeta?.height ?: 0).takeIf { it > 0 } ?: candidate.hintHeight
        val fps = (mediaMeta?.fps ?: 0f).takeIf { it > 0f } ?: candidate.hintFps
        val bitrate = (mediaMeta?.bitrateBps ?: 0L).takeIf { it > 0L } ?: candidate.hintBitrate
        val durationMs = mediaMeta?.durationMs ?: 0L
        val videoMime = mediaMeta?.videoMime ?: inferMimeFromCodec(candidate.hintCodec)
        val hdrFormat = mediaMeta?.hdrFormat ?: HdrFormat.SDR
        val colorLabel = mediaMeta?.colorSpaceLabel ?: if (hdrFormat.isHdr) hdrFormat.detailLabel else "SDR (Rec.709)"
        val bitDepth = mediaMeta?.bitDepth ?: if (hdrFormat.isHdr) 10 else 8
        val videoCodecLabel = readableVideoCodec(videoMime, candidate.hintCodec)
        val audioCodecLabel = readableAudioCodec(mediaMeta?.audioMime)
        val extension = detectExtension(headersInfo.contentType, headersInfo.finalUrl)
        val qualityTier = QualityTier.fromDimensions(width, height)
        val (hwSupported, hwNote) = capabilities.canHardwareDecode(videoMime, width, height, hdrFormat)

        return VideoStreamInfo(
            id = UUID.randomUUID().toString(),
            url = headersInfo.finalUrl,
            qualityTier = qualityTier,
            isOriginalSource = isOriginal,
            width = width,
            height = height,
            fps = fps,
            hdrFormat = hdrFormat,
            colorSpaceLabel = colorLabel,
            bitDepth = bitDepth,
            videoCodec = videoCodecLabel,
            audioCodec = audioCodecLabel,
            bitrateBps = bitrate,
            fileSizeBytes = headersInfo.contentLength,
            fileExtension = extension,
            mimeType = headersInfo.contentType.ifBlank { "video/$extension" },
            supportsRange = headersInfo.supportsRange,
            eTag = headersInfo.eTag,
            durationMs = durationMs,
            isHardwareSupported = hwSupported,
            hardwareNote = hwNote
        )
    }

    private fun probeHttpHeaders(url: String): HttpHeaderInfo {
        val cookies = runCatching { CookieManager.getInstance().getCookie(url) }.getOrNull()
        val headReq = Request.Builder()
            .url(url)
            .head()
            .header("User-Agent", DESKTOP_USER_AGENT)
            .apply { if (!cookies.isNullOrBlank()) header("Cookie", cookies) }
            .build()

        runCatching {
            okHttpClient.newCall(headReq).execute().use { res ->
                if (res.isSuccessful) {
                    val length = res.header("Content-Length")?.toLongOrNull() ?: -1L
                    val ct = res.header("Content-Type")?.substringBefore(';')?.trim().orEmpty()
                    val acceptRanges = res.header("Accept-Ranges")?.contains("bytes", ignoreCase = true) == true
                    val eTag = res.header("ETag")
                    if (length > 0L || ct.startsWith("video/", ignoreCase = true)) {
                        return HttpHeaderInfo(
                            finalUrl = res.request.url.toString(),
                            contentLength = length,
                            contentType = ct,
                            supportsRange = acceptRanges,
                            eTag = eTag
                        )
                    }
                }
            }
        }

        // Fallback: small Range GET (bytes=0-0) for servers rejecting HEAD
        val rangeReq = Request.Builder()
            .url(url)
            .get()
            .header("User-Agent", DESKTOP_USER_AGENT)
            .header("Range", "bytes=0-0")
            .apply { if (!cookies.isNullOrBlank()) header("Cookie", cookies) }
            .build()

        return runCatching {
            okHttpClient.newCall(rangeReq).execute().use { res ->
                val contentRange = res.header("Content-Range")
                val totalFromRange = contentRange?.substringAfter('/')?.toLongOrNull() ?: -1L
                val length = if (totalFromRange > 0L) {
                    totalFromRange
                } else {
                    res.header("Content-Length")?.toLongOrNull() ?: -1L
                }
                val ct = res.header("Content-Type")?.substringBefore(';')?.trim().orEmpty()
                val supportsRange = res.code == 206 || res.header("Accept-Ranges")?.contains("bytes", ignoreCase = true) == true
                HttpHeaderInfo(
                    finalUrl = res.request.url.toString(),
                    contentLength = length,
                    contentType = ct,
                    supportsRange = supportsRange,
                    eTag = res.header("ETag")
                )
            }
        }.getOrElse {
            HttpHeaderInfo(url, -1L, "", false, null)
        }
    }

    private data class TrackInspection(
        val width: Int,
        val height: Int,
        val fps: Float,
        val bitrateBps: Long,
        val durationMs: Long,
        val videoMime: String,
        val audioMime: String?,
        val hdrFormat: HdrFormat,
        val colorSpaceLabel: String,
        val bitDepth: Int
    )

    private fun inspectRemoteMediaTracks(url: String): TrackInspection? {
        val headers = buildMap {
            put("User-Agent", DESKTOP_USER_AGENT)
            val cookies = runCatching { CookieManager.getInstance().getCookie(url) }.getOrNull()
            if (!cookies.isNullOrBlank()) put("Cookie", cookies)
        }

        var width = 0
        var height = 0
        var fps = 0f
        var bitrate = 0L
        var durationMs = 0L
        var videoMime = MediaFormat.MIMETYPE_VIDEO_AVC
        var audioMime: String? = null
        var hdrFormat = HdrFormat.SDR
        var colorLabel = "SDR (Rec.709)"
        var bitDepth = 8

        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(url, headers)
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("video/")) {
                    videoMime = mime
                    if (format.containsKey(MediaFormat.KEY_WIDTH)) {
                        width = format.getInteger(MediaFormat.KEY_WIDTH)
                    }
                    if (format.containsKey(MediaFormat.KEY_HEIGHT)) {
                        height = format.getInteger(MediaFormat.KEY_HEIGHT)
                    }
                    if (format.containsKey(MediaFormat.KEY_FRAME_RATE)) {
                        fps = runCatching { format.getFloat(MediaFormat.KEY_FRAME_RATE) }
                            .getOrElse { format.getInteger(MediaFormat.KEY_FRAME_RATE).toFloat() }
                    }
                    if (format.containsKey(MediaFormat.KEY_BIT_RATE)) {
                        bitrate = format.getInteger(MediaFormat.KEY_BIT_RATE).toLong()
                    }
                    if (format.containsKey(MediaFormat.KEY_DURATION)) {
                        durationMs = format.getLong(MediaFormat.KEY_DURATION) / 1000L
                    }

                    val colorTransfer = if (format.containsKey(MediaFormat.KEY_COLOR_TRANSFER)) {
                        format.getInteger(MediaFormat.KEY_COLOR_TRANSFER)
                    } else -1
                    val colorStandard = if (format.containsKey(MediaFormat.KEY_COLOR_STANDARD)) {
                        format.getInteger(MediaFormat.KEY_COLOR_STANDARD)
                    } else -1
                    val profile = if (format.containsKey(MediaFormat.KEY_PROFILE)) {
                        format.getInteger(MediaFormat.KEY_PROFILE)
                    } else -1

                    hdrFormat = detectHdrFromFormat(mime, colorTransfer, colorStandard, profile)
                    bitDepth = if (hdrFormat.isHdr) 10 else 8
                    colorLabel = buildColorSpaceLabel(hdrFormat, colorStandard, colorTransfer)
                } else if (mime.startsWith("audio/") && audioMime == null) {
                    audioMime = mime
                }
            }
        } catch (_: Exception) {
            // Fall through to MediaMetadataRetriever below if extractor fails on a stream
        } finally {
            runCatching { extractor.release() }
        }

        if (width <= 0 || height <= 0 || durationMs <= 0L) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(url, headers)
                if (width <= 0) {
                    width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                }
                if (height <= 0) {
                    height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                }
                if (durationMs <= 0L) {
                    durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                }
                if (bitrate <= 0L) {
                    bitrate = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull() ?: 0L
                }
                if (fps <= 0f) {
                    fps = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)?.toFloatOrNull() ?: 0f
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !hdrFormat.isHdr) {
                    val ct = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_COLOR_TRANSFER)?.toIntOrNull() ?: -1
                    val cs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_COLOR_STANDARD)?.toIntOrNull() ?: -1
                    val detected = detectHdrFromFormat(videoMime, ct, cs, -1)
                    if (detected.isHdr) {
                        hdrFormat = detected
                        bitDepth = 10
                        colorLabel = buildColorSpaceLabel(detected, cs, ct)
                    }
                }
            } catch (_: Exception) {
                // Ignore if remote server refuses metadata retrieval
            } finally {
                runCatching { retriever.release() }
            }
        }

        return if (width > 0 || height > 0 || durationMs > 0L) {
            TrackInspection(
                width = width,
                height = height,
                fps = fps,
                bitrateBps = bitrate,
                durationMs = durationMs,
                videoMime = videoMime,
                audioMime = audioMime,
                hdrFormat = hdrFormat,
                colorSpaceLabel = colorLabel,
                bitDepth = bitDepth
            )
        } else null
    }

    companion object {
        const val DESKTOP_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

        fun defaultOkHttpClient(): OkHttpClient {
            return OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .followRedirects(true)
                .followSslRedirects(true)
                .build()
        }

        fun extractSharedUrl(rawText: String): String? {
            val urls = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)
                .findAll(rawText)
                .map { match ->
                    match.value.trimEnd(',', '.', ')', ']', '>', '"', '\'', ';', '!')
                }
                .filter { it.startsWith("http://", true) || it.startsWith("https://", true) }
                .toList()
            if (urls.isNotEmpty()) {
                return urls.firstOrNull { url ->
                    url.contains("facebook.com", ignoreCase = true) ||
                        url.contains("fb.watch", ignoreCase = true) ||
                        url.contains("fb.me", ignoreCase = true)
                } ?: urls.first()
            }
            return normalizeInputUrl(rawText)
        }

        fun normalizeInputUrl(raw: String): String? {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return null
            val candidate = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
                trimmed
            } else if (trimmed.contains("facebook.com", ignoreCase = true) ||
                trimmed.contains("fb.watch", ignoreCase = true) ||
                trimmed.contains("fb.me", ignoreCase = true)
            ) {
                "https://$trimmed"
            } else {
                return null
            }
            return candidate
        }

        fun detectHdrFromFormat(
            mime: String,
            colorTransfer: Int,
            colorStandard: Int,
            profile: Int
        ): HdrFormat {
            if (mime.equals(MediaFormat.MIMETYPE_VIDEO_DOLBY_VISION, ignoreCase = true)) {
                return HdrFormat.DOLBY_VISION
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                if ((mime.equals(MediaFormat.MIMETYPE_VIDEO_HEVC, true) &&
                        profile == MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10HDR10Plus) ||
                    (mime.equals(MediaFormat.MIMETYPE_VIDEO_AV1, true) &&
                        profile == MediaCodecInfo.CodecProfileLevel.AV1ProfileMain10HDR10Plus) ||
                    (mime.equals(MediaFormat.MIMETYPE_VIDEO_VP9, true) &&
                        profile == MediaCodecInfo.CodecProfileLevel.VP9Profile2HDR10Plus)
                ) {
                    return HdrFormat.HDR10_PLUS
                }
            }
            return when (colorTransfer) {
                MediaFormat.COLOR_TRANSFER_ST2084 -> HdrFormat.HDR10
                MediaFormat.COLOR_TRANSFER_HLG -> HdrFormat.HLG
                else -> {
                    if (colorStandard == MediaFormat.COLOR_STANDARD_BT2020 &&
                        (profile == MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10HDR10 ||
                            profile == MediaCodecInfo.CodecProfileLevel.VP9Profile2HDR)
                    ) {
                        HdrFormat.HDR10
                    } else {
                        HdrFormat.SDR
                    }
                }
            }
        }

        fun buildColorSpaceLabel(hdrFormat: HdrFormat, colorStandard: Int, colorTransfer: Int): String {
            val gamut = when (colorStandard) {
                MediaFormat.COLOR_STANDARD_BT2020 -> "BT.2020"
                MediaFormat.COLOR_STANDARD_BT709 -> "Rec.709"
                MediaFormat.COLOR_STANDARD_BT601_NTSC, MediaFormat.COLOR_STANDARD_BT601_PAL -> "BT.601"
                else -> if (hdrFormat.isHdr) "BT.2020" else "Rec.709"
            }
            val transfer = when (colorTransfer) {
                MediaFormat.COLOR_TRANSFER_ST2084 -> "PQ / ST2084"
                MediaFormat.COLOR_TRANSFER_HLG -> "HLG"
                else -> if (hdrFormat == HdrFormat.DOLBY_VISION) "Dolby Vision" else "SDR Gamma"
            }
            return "$gamut • $transfer"
        }

        fun readableVideoCodec(mime: String, fallbackHint: String?): String {
            return when {
                mime.equals(MediaFormat.MIMETYPE_VIDEO_HEVC, true) -> "H.265 / HEVC"
                mime.equals(MediaFormat.MIMETYPE_VIDEO_AV1, true) -> "AV1"
                mime.equals(MediaFormat.MIMETYPE_VIDEO_VP9, true) -> "VP9"
                mime.equals(MediaFormat.MIMETYPE_VIDEO_DOLBY_VISION, true) -> "Dolby Vision"
                mime.equals(MediaFormat.MIMETYPE_VIDEO_AVC, true) -> "H.264 / AVC"
                !fallbackHint.isNullOrBlank() -> fallbackHint.uppercase()
                else -> mime.substringAfter('/').uppercase().ifBlank { "H.264" }
            }
        }

        fun readableAudioCodec(mime: String?): String {
            if (mime.isNullOrBlank()) return "AAC / Embedded"
            return when {
                mime.contains("mp4a", true) -> "AAC-LC"
                mime.contains("opus", true) -> "Opus"
                mime.contains("eac3", true) -> "Dolby Digital Plus (E-AC-3)"
                mime.contains("ac3", true) -> "Dolby Digital (AC-3)"
                mime.contains("flac", true) -> "FLAC Lossless"
                mime.contains("vorbis", true) -> "Vorbis"
                else -> mime.substringAfter('/').uppercase()
            }
        }

        fun inferMimeFromCodec(codec: String?): String {
            val c = codec?.lowercase().orEmpty()
            return when {
                c.startsWith("hvc") || c.startsWith("hev") -> MediaFormat.MIMETYPE_VIDEO_HEVC
                c.startsWith("av01") -> MediaFormat.MIMETYPE_VIDEO_AV1
                c.startsWith("vp09") || c.startsWith("vp9") -> MediaFormat.MIMETYPE_VIDEO_VP9
                c.startsWith("dvhe") || c.startsWith("dvh1") -> MediaFormat.MIMETYPE_VIDEO_DOLBY_VISION
                else -> MediaFormat.MIMETYPE_VIDEO_AVC
            }
        }

        fun detectExtension(contentType: String, url: String): String {
            val ct = contentType.lowercase()
            return when {
                ct.contains("mp4") -> "mp4"
                ct.contains("webm") -> "webm"
                ct.contains("matroska") -> "mkv"
                ct.contains("quicktime") -> "mov"
                else -> {
                    val pathExt = url.substringBefore('?').substringAfterLast('.', "").lowercase()
                    if (pathExt in setOf("mp4", "webm", "mkv", "mov", "m4v")) pathExt else "mp4"
                }
            }
        }

        private fun looksLikeDirectVideoUrl(url: String): Boolean {
            val path = url.substringBefore('?').lowercase()
            return path.endsWith(".mp4") || path.endsWith(".mov") ||
                path.endsWith(".webm") || path.endsWith(".mkv") || path.endsWith(".m4v")
        }

        private fun guessTitleFromUrl(url: String): String {
            val segment = url.substringBefore('?').trimEnd('/').substringAfterLast('/')
            val decoded = runCatching { URLDecoder.decode(segment, "UTF-8") }.getOrDefault(segment)
            return decoded.substringBefore('.').take(48).ifBlank { "Facebook Video" }
        }

        private fun unescapeJsonUrl(raw: String): String {
            var out = raw
                .replace("\\/", "/")
                .replace("\\u0025", "%")
                .replace("\\u0026", "&")
                .replace("\\u003d", "=")
                .replace("\\u003F", "?")
                .replace("\\u002F", "/")
                .replace("&amp;", "&")
            // Decode remaining \uXXXX escapes if present
            val unicodeRegex = Regex("""\\u([0-9a-fA-F]{4})""")
            out = unicodeRegex.replace(out) { m ->
                m.groupValues[1].toInt(16).toChar().toString()
            }
            return out.trim()
        }

        private fun extractMetaContent(html: String, property: String): String? {
            val p1 = Regex(
                """<meta[^>]+(?:property|name)=["']${Regex.escape(property)}["'][^>]+content=["']([^"']+)["']""",
                RegexOption.IGNORE_CASE
            ).find(html)?.groupValues?.get(1)
            if (p1 != null) return p1
            return Regex(
                """<meta[^>]+content=["']([^"']+)["'][^>]+(?:property|name)=["']${Regex.escape(property)}["']""",
                RegexOption.IGNORE_CASE
            ).find(html)?.groupValues?.get(1)
        }

        fun extractFacebookVideoId(url: String): String? {
            val patterns = listOf(
                Regex("""/reel/(\d+)"""),
                Regex("""/videos/(?:[^/]+/)?(\d+)"""),
                Regex("""/watch/?\?(?:[^#]*&)?v=(\d+)"""),
                Regex("""[?&]v=(\d+)"""),
                Regex("""/video/(\d+)""")
            )
            for (pattern in patterns) {
                val match = pattern.find(url)
                if (match != null) return match.groupValues[1]
            }
            return null
        }

        fun decodeHtmlEntities(input: String): String {
            var out = input
                .replace("&amp;", "&")
                .replace("&quot;", "\"")
                .replace("&#039;", "'")
                .replace("&#x27;", "'")
                .replace("&apos;", "'")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&nbsp;", " ")
                .replace("&middot;", "·")
                .replace("&ndash;", "–")
                .replace("&mdash;", "—")
                .replace("&hellip;", "…")
                .replace("&rsquo;", "’")
                .replace("&lsquo;", "‘")
                .replace("&rdquo;", "”")
                .replace("&ldquo;", "“")

            val hexRegex = Regex("""&#[xX]([0-9a-fA-F]+);""")
            out = hexRegex.replace(out) { m ->
                val cp = m.groupValues[1].toIntOrNull(16)
                if (cp != null && Character.isValidCodePoint(cp)) String(Character.toChars(cp)) else m.value
            }
            val decRegex = Regex("""&#(\d+);""")
            out = decRegex.replace(out) { m ->
                val cp = m.groupValues[1].toIntOrNull()
                if (cp != null && Character.isValidCodePoint(cp)) String(Character.toChars(cp)) else m.value
            }
            return out.trim()
        }
    }
}
