package com.example.media

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.text.Html
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.ByteBuffer
import java.nio.ByteOrder

enum class ImportLinkKind(val label: String, val isDirectStream: Boolean, val supportsPageExtract: Boolean) {
    DIRECT_MEDIA("ÁUDIO / VÍDEO DIRETO", true, true),
    SOUNDCLOUD_PAGE("SOUNDCLOUD", false, true),
    YOUTUBE_PAGE("YOUTUBE", false, true),
    BANDCAMP_PAGE("BANDCAMP", false, true),
    INVALID("LINK INVÁLIDO", false, false)
}

private val URL_EXTRACT_REGEX = Regex("""https?://[^\s<>"')\]}]+""", RegexOption.IGNORE_CASE)
private val YOUTUBE_ID_REGEXES = listOf(
    Regex("""(?:youtu\.be/|youtube\.com/(?:shorts|live|embed|v)/)([A-Za-z0-9_-]{11})"""),
    Regex("""[?&]v=([A-Za-z0-9_-]{11})""")
)
private val SC_CLIENT_ID_REGEX = Regex("""client_id["']?\s*[:=]\s*["']([A-Za-z0-9]{20,40})["']""")
private val SC_SCRIPT_SRC_REGEX = Regex("""<script[^>]+src=["'](https://[^"']*sndcdn\.com/assets/[^"']+\.js)["']""", RegexOption.IGNORE_CASE)
private val BC_TRALBUM_REGEX = Regex("""data-tralbum=(["'])(.*?)\1""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
private val YT_INITIAL_PLAYER_REGEX = Regex("""ytInitialPlayerResponse\s*=\s*(\{.+?\})\s*;""", RegexOption.DOT_MATCHES_ALL)
private val HTML_TITLE_REGEX = Regex("""<title[^>]*>(.*?)</title>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))

private const val MOBILE_UA =
    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
private const val DESKTOP_UA =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

/**
 * Extracts the first HTTP/HTTPS URL from arbitrary mobile share text
 * (e.g. "Ouça Beat X de Y no #SoundCloud https://on.soundcloud.com/abc123!").
 */
fun extractFirstUrl(rawInput: String): String? {
    val match = URL_EXTRACT_REGEX.find(rawInput)?.value ?: return null
    return match.trimEnd('.', ',', ';', ':', '!', '?')
}

fun classifyImportUrl(rawInput: String): ImportLinkKind {
    val extracted = extractFirstUrl(rawInput) ?: return ImportLinkKind.INVALID
    val clean = extracted.trim().lowercase()
    val pathNoQuery = clean.substringBefore('?').substringBefore('#')
    val mediaExts = listOf(".wav", ".mp3", ".m4a", ".aac", ".ogg", ".flac", ".mp4", ".webm", ".mov", ".opus")
    if (mediaExts.any { pathNoQuery.endsWith(it) }) return ImportLinkKind.DIRECT_MEDIA
    return when {
        "soundcloud.com" in clean ||
            "on.soundcloud.com" in clean ||
            "soundcloud.app.goo.gl" in clean ||
            "snd.click" in clean -> ImportLinkKind.SOUNDCLOUD_PAGE
        "youtube.com" in clean || "youtu.be" in clean -> ImportLinkKind.YOUTUBE_PAGE
        "bandcamp.com" in clean -> ImportLinkKind.BANDCAMP_PAGE
        else -> ImportLinkKind.DIRECT_MEDIA
    }
}

fun extractYouTubeVideoId(url: String): String? {
    for (rx in YOUTUBE_ID_REGEXES) {
        val id = rx.find(url)?.groupValues?.getOrNull(1)
        if (!id.isNullOrBlank()) return id
    }
    return null
}

fun normalizeMobileMediaUrl(rawUrl: String): String {
    var u = rawUrl.trim()
    u = u.replace("://m.soundcloud.com/", "://soundcloud.com/", ignoreCase = true)
    u = u.replace("://m.youtube.com/", "://www.youtube.com/", ignoreCase = true)
    u = u.replace("://music.youtube.com/", "://www.youtube.com/", ignoreCase = true)
    return u
}

object MediaVideoImportHelper {

    /**
     * Extracts the audio track from any local video or audio URI (MP4/MOV/MKV/WebM/M4A/etc.)
     * using Android MediaExtractor + MediaCodec into a 16-bit PCM WAV file in app cache.
     */
    suspend fun extractAudioToWav(
        context: Context,
        sourceUri: Uri,
        outputBaseName: String = "video_import",
        onProgress: (Float) -> Unit = {}
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val outDir = File(context.cacheDir, "imports").apply { mkdirs() }
            val safeName = sanitizeBaseName(outputBaseName, "video_import")
            val outFile = File(outDir, "${safeName}_${System.currentTimeMillis()}.wav")

            val extractor = MediaExtractor()
            var codec: MediaCodec? = null
            var raf: RandomAccessFile? = null
            try {
                extractor.setDataSource(context, sourceUri, null)
                var audioTrackIdx = -1
                var audioFormat: MediaFormat? = null
                for (i in 0 until extractor.trackCount) {
                    val fmt = extractor.getTrackFormat(i)
                    val mime = fmt.getString(MediaFormat.KEY_MIME) ?: ""
                    if (mime.startsWith("audio/")) {
                        audioTrackIdx = i
                        audioFormat = fmt
                        break
                    }
                }
                if (audioTrackIdx < 0 || audioFormat == null) {
                    error("Nenhuma faixa de áudio encontrada neste arquivo.")
                }
                extractor.selectTrack(audioTrackIdx)
                val mime = audioFormat.getString(MediaFormat.KEY_MIME) ?: error("MIME inválido")
                val sampleRate = if (audioFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                    audioFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceIn(8000, 96000)
                } else 44100
                val channels = if (audioFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                    audioFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)
                } else 2
                val durationUs = if (audioFormat.containsKey(MediaFormat.KEY_DURATION)) {
                    audioFormat.getLong(MediaFormat.KEY_DURATION).coerceAtLeast(1L)
                } else 1L

                codec = MediaCodec.createDecoderByType(mime)
                codec.configure(audioFormat, null, null, 0)
                codec.start()

                raf = RandomAccessFile(outFile, "rw")
                raf.write(ByteArray(44))

                val info = MediaCodec.BufferInfo()
                var inputDone = false
                var outputDone = false
                var totalPcmBytes = 0L
                var outChannels = channels
                var outSampleRate = sampleRate

                while (!outputDone) {
                    if (!inputDone) {
                        val inIdx = codec.dequeueInputBuffer(10_000L)
                        if (inIdx >= 0) {
                            val inBuf = codec.getInputBuffer(inIdx)
                            if (inBuf != null) {
                                val read = extractor.readSampleData(inBuf, 0)
                                if (read < 0) {
                                    codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                    inputDone = true
                                } else {
                                    val pts = extractor.sampleTime.coerceAtLeast(0L)
                                    codec.queueInputBuffer(inIdx, 0, read, pts, 0)
                                    extractor.advance()
                                    onProgress(((pts.toFloat() / durationUs.toFloat()) * 0.9f).coerceIn(0f, 0.9f))
                                }
                            }
                        }
                    }

                    val outIdx = codec.dequeueOutputBuffer(info, 10_000L)
                    when {
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val newFmt = codec.outputFormat
                            if (newFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                                outSampleRate = newFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                            }
                            if (newFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                                outChannels = newFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)
                            }
                        }
                        outIdx >= 0 -> {
                            val outBuf = codec.getOutputBuffer(outIdx)
                            if (outBuf != null && info.size > 0) {
                                val chunk = ByteArray(info.size)
                                outBuf.position(info.offset)
                                outBuf.limit(info.offset + info.size)
                                outBuf.get(chunk)
                                raf.write(chunk)
                                totalPcmBytes += chunk.size
                            }
                            codec.releaseOutputBuffer(outIdx, false)
                            if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                outputDone = true
                            }
                        }
                    }
                }

                raf.seek(0)
                raf.write(buildWavHeader(totalPcmBytes, outSampleRate, outChannels, 16))
                onProgress(1f)
                outFile
            } finally {
                runCatching { codec?.stop() }
                runCatching { codec?.release() }
                runCatching { extractor.release() }
                runCatching { raf?.close() }
            }
        }
    }

    /**
     * Resolves mobile/shared links (SoundCloud mobile/on.soundcloud.com, Bandcamp, YouTube/Shorts/Music,
     * and direct audio/video URLs) and downloads the real audio stream (MP3/M4A/WAV).
     * Never fabricates audio: returns honest errors if a platform blocks or requires DRM/login.
     */
    suspend fun resolveAndExtractMediaUrl(
        context: Context,
        rawInput: String,
        onStatus: (String) -> Unit = {},
        onProgress: (Float) -> Unit = {}
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val extractedUrl = extractFirstUrl(rawInput)
                ?: error("URL inválida. Cole um link http:// ou https:// (SoundCloud, Bandcamp, YouTube ou áudio direto).")
            onStatus("Resolvendo link...")
            onProgress(0.05f)
            val resolvedUrl = normalizeMobileMediaUrl(resolveRedirects(extractedUrl))
            val kind = classifyImportUrl(resolvedUrl)

            when (kind) {
                ImportLinkKind.BANDCAMP_PAGE -> extractBandcampAudio(context, resolvedUrl, onStatus, onProgress)
                ImportLinkKind.SOUNDCLOUD_PAGE -> extractSoundCloudAudio(context, resolvedUrl, onStatus, onProgress)
                ImportLinkKind.YOUTUBE_PAGE -> extractYouTubeAudio(context, resolvedUrl, onStatus, onProgress)
                ImportLinkKind.DIRECT_MEDIA -> downloadAndConvertIfVideo(context, resolvedUrl, "url_import", null, onStatus, onProgress)
                ImportLinkKind.INVALID -> error("URL inválida.")
            }
        }
    }

    suspend fun downloadDirectMediaUrl(
        context: Context,
        rawUrl: String,
        onProgress: (Float) -> Unit = {}
    ): Result<File> = resolveAndExtractMediaUrl(context, rawUrl, {}, onProgress)

    // ── Bandcamp Public Track/Album Audio Extractor (.mp3) ─────────────────

    private suspend fun extractBandcampAudio(
        context: Context,
        pageUrl: String,
        onStatus: (String) -> Unit,
        onProgress: (Float) -> Unit
    ): File {
        onStatus("Lendo faixa no Bandcamp...")
        val html = httpGetText(pageUrl, DESKTOP_UA)
        val match = BC_TRALBUM_REGEX.find(html)
            ?: error("Bandcamp: não foi possível localizar dados de áudio públicos nesta página.")
        val rawJson = decodeHtmlEntities(match.groupValues[2])
        val obj = JSONObject(rawJson)
        val trackInfo = obj.optJSONArray("trackinfo")
            ?: error("Bandcamp: esta página não possui faixas com stream público.")
        var streamUrl: String? = null
        var trackTitle = obj.optJSONObject("current")?.optString("title").orEmpty()
        for (i in 0 until trackInfo.length()) {
            val t = trackInfo.optJSONObject(i) ?: continue
            val fileObj = t.optJSONObject("file") ?: continue
            val mp3 = fileObj.optString("mp3-128").takeIf { it.startsWith("http") }
                ?: fileObj.optString("mp3-v0").takeIf { it.startsWith("http") }
            if (mp3 != null) {
                streamUrl = mp3
                if (t.optString("title").isNotBlank()) trackTitle = t.optString("title")
                break
            }
        }
        if (streamUrl.isNullOrBlank()) {
            error("Bandcamp: faixa sem preview/stream MP3 público liberado.")
        }
        onStatus("Baixando MP3 do Bandcamp...")
        return downloadAndConvertIfVideo(
            context = context,
            mediaUrl = streamUrl,
            baseName = trackTitle.ifBlank { "bandcamp_track" },
            forcedExt = "mp3",
            onStatus = onStatus,
            onProgress = onProgress
        )
    }

    // ── SoundCloud Mobile / Web Track Extractor (.mp3 / progressive) ───────

    private suspend fun extractSoundCloudAudio(
        context: Context,
        pageUrl: String,
        onStatus: (String) -> Unit,
        onProgress: (Float) -> Unit
    ): File {
        val canonical = pageUrl.substringBefore('?').substringBefore('#')
        onStatus("Lendo SoundCloud...")
        val html = httpGetText(canonical, DESKTOP_UA)
        val title = extractHtmlTitle(html)
            .replace("Stream ", "", ignoreCase = true)
            .replace(" | Listen online for free on SoundCloud", "", ignoreCase = true)
            .ifBlank { canonical.substringAfterLast('/', "soundcloud_track") }

        val clientId = extractSoundCloudClientId(html)
            ?: error("SoundCloud: não foi possível obter o client_id público do player.")

        val resolveEndpoint =
            "https://api-v2.soundcloud.com/resolve?url=${URLEncoder.encode(canonical, "UTF-8")}&client_id=$clientId"
        onStatus("Obtendo stream do SoundCloud...")
        val resolveJson = JSONObject(httpGetText(resolveEndpoint, DESKTOP_UA))
        val trackObj = if (resolveJson.optString("kind") == "playlist") {
            resolveJson.optJSONArray("tracks")?.optJSONObject(0) ?: resolveJson
        } else {
            resolveJson
        }
        val finalTitle = trackObj.optString("title").ifBlank { title }
        val transcodings = trackObj.optJSONObject("media")?.optJSONArray("transcodings")
            ?: error("SoundCloud: esta faixa não disponibilizou transcodings (pode ser Go+/privada).")

        val chosen = pickBestSoundCloudTranscoding(transcodings)
            ?: error("SoundCloud: formato de áudio progressivo indisponível (faixa protegida ou Go+).")

        val apiMediaUrl = chosen.first
        val ext = chosen.second
        val sep = if ('?' in apiMediaUrl) '&' else '?'
        val mediaJson = JSONObject(httpGetText("$apiMediaUrl${sep}client_id=$clientId", DESKTOP_UA))
        val directUrl = mediaJson.optString("url")
        if (!directUrl.startsWith("http")) {
            error("SoundCloud: resposta de stream inválida.")
        }

        if (chosen.third) {
            onStatus("Baixando áudio HLS (SoundCloud)...")
            return downloadHlsSegmentsToFile(context, directUrl, finalTitle, ext, onProgress)
        }
        onStatus("Baixando MP3 do SoundCloud...")
        return downloadAndConvertIfVideo(
            context = context,
            mediaUrl = directUrl,
            baseName = finalTitle,
            forcedExt = ext,
            onStatus = onStatus,
            onProgress = onProgress
        )
    }

    private fun extractSoundCloudClientId(html: String): String? {
        SC_CLIENT_ID_REGEX.find(html)?.groupValues?.getOrNull(1)?.let { return it }
        val scripts = SC_SCRIPT_SRC_REGEX.findAll(html).map { it.groupValues[1] }.toList().distinct().reversed().take(12)
        for (src in scripts) {
            val js = runCatching { httpGetText(src, DESKTOP_UA) }.getOrNull() ?: continue
            val cid = SC_CLIENT_ID_REGEX.find(js)?.groupValues?.getOrNull(1)
            if (!cid.isNullOrBlank()) return cid
        }
        return null
    }

    /** Returns Triple(url, ext, isHls) preferring progressive MP3, then HLS MP3/M4A. */
    private fun pickBestSoundCloudTranscoding(transcodings: JSONArray): Triple<String, String, Boolean>? {
        var progressiveMp3: Triple<String, String, Boolean>? = null
        var hlsMp3: Triple<String, String, Boolean>? = null
        var hlsAny: Triple<String, String, Boolean>? = null
        for (i in 0 until transcodings.length()) {
            val t = transcodings.optJSONObject(i) ?: continue
            val url = t.optString("url")
            if (!url.startsWith("http")) continue
            val fmt = t.optJSONObject("format") ?: continue
            val protocol = fmt.optString("protocol").lowercase()
            val mime = fmt.optString("mime_type").lowercase()
            if (protocol == "progressive" && "mpeg" in mime) {
                progressiveMp3 = Triple(url, "mp3", false)
            } else if (protocol == "hls" && "mpeg" in mime) {
                hlsMp3 = Triple(url, "mp3", true)
            } else if (protocol == "hls" && ("mp4" in mime || "aac" in mime)) {
                hlsAny = Triple(url, "m4a", true)
            }
        }
        return progressiveMp3 ?: hlsMp3 ?: hlsAny
    }

    private fun downloadHlsSegmentsToFile(
        context: Context,
        m3u8Url: String,
        baseName: String,
        ext: String,
        onProgress: (Float) -> Unit
    ): File {
        val playlist = httpGetText(m3u8Url, DESKTOP_UA)
        val base = m3u8Url.substringBeforeLast('/')
        val segments = playlist.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .map { line -> if (line.startsWith("http")) line else "$base/$line" }
            .toList()
        if (segments.isEmpty()) error("Playlist HLS vazia.")

        val outDir = File(context.cacheDir, "imports").apply { mkdirs() }
        val outFile = File(outDir, "${sanitizeBaseName(baseName, "soundcloud")}_${System.currentTimeMillis()}.$ext")
        FileOutputStream(outFile).use { out ->
            segments.forEachIndexed { idx, segUrl ->
                val conn = openConn(segUrl, DESKTOP_UA)
                try {
                    if (conn.responseCode in 200..299) {
                        conn.inputStream.use { inp -> inp.copyTo(out) }
                    }
                } finally {
                    conn.disconnect()
                }
                onProgress(((idx + 1).toFloat() / segments.size.toFloat()).coerceIn(0f, 1f))
            }
        }
        if (outFile.length() == 0L) error("Nenhum dado de áudio retornado pelo HLS.")
        return outFile
    }

    // ── YouTube / Shorts / Music Extractor (.m4a preferred) ────────────────

    private data class YtClientResult(val json: JSONObject, val userAgent: String)

    private suspend fun extractYouTubeAudio(
        context: Context,
        pageUrl: String,
        onStatus: (String) -> Unit,
        onProgress: (Float) -> Unit
    ): File {
        val videoId = extractYouTubeVideoId(pageUrl)
            ?: error("YouTube: não foi possível identificar o ID do vídeo neste link.")

        onStatus("Consultando stream de áudio do YouTube...")
        val playerResult = fetchYouTubePlayerJson(videoId)
        if (playerResult != null) {
            val playerJson = playerResult.json
            val playStatus = playerJson.optJSONObject("playabilityStatus")?.optString("status").orEmpty()
            if (playStatus.isBlank() || playStatus == "OK") {
                val title = playerJson.optJSONObject("videoDetails")?.optString("title").orEmpty()
                    .ifBlank { "youtube_$videoId" }
                val adaptive = playerJson.optJSONObject("streamingData")?.optJSONArray("adaptiveFormats")
                    ?: JSONArray()
                val formats = playerJson.optJSONObject("streamingData")?.optJSONArray("formats")
                    ?: JSONArray()

                val chosen = pickBestYouTubeAudioFormat(adaptive) ?: pickBestYouTubeAudioFormat(formats)
                if (chosen != null) {
                    onStatus("Baixando áudio ${chosen.second.uppercase()} do YouTube...")
                    val dlRes = runCatching {
                        downloadAndConvertIfVideo(
                            context = context,
                            mediaUrl = chosen.first,
                            baseName = title,
                            forcedExt = chosen.second,
                            onStatus = onStatus,
                            onProgress = onProgress,
                            userAgent = playerResult.userAgent,
                            sendRangeHeader = true
                        )
                    }
                    if (dlRes.isSuccess) return dlRes.getOrThrow()
                }
            }
        }

        // Fallback: try public read-only Piped / Invidious audio stream APIs
        onStatus("Tentando rota alternativa para YouTube...")
        val altStream = fetchPublicFallbackYouTubeAudio(videoId)
        if (altStream != null) {
            val (streamUrl, title, ext) = altStream
            onStatus("Baixando áudio ${ext.uppercase()} do YouTube...")
            return downloadAndConvertIfVideo(
                context = context,
                mediaUrl = streamUrl,
                baseName = title.ifBlank { "youtube_$videoId" },
                forcedExt = ext,
                onStatus = onStatus,
                onProgress = onProgress,
                userAgent = MOBILE_UA,
                sendRangeHeader = true
            )
        }

        error(
            "YouTube bloqueou este vídeo (verificação/assinatura ou proteção DRM/cipher). " +
                "Tente outro link público (SoundCloud/Bandcamp/YouTube) ou baixe o arquivo localmente e use 'Escolher vídeo'."
        )
    }

    private data class YtClientSpec(
        val name: String,
        val id: String,
        val version: String,
        val userAgent: String,
        val extraClientFields: Map<String, Any> = emptyMap()
    )

    private fun fetchYouTubePlayerJson(videoId: String): YtClientResult? {
        val clients = listOf(
            YtClientSpec(
                name = "ANDROID_VR",
                id = "28",
                version = "1.60.19",
                userAgent = "com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
                extraClientFields = mapOf("deviceMake" to "Oculus", "deviceModel" to "Quest 3", "androidSdkVersion" to 32)
            ),
            YtClientSpec(
                name = "IOS",
                id = "5",
                version = "20.10.4",
                userAgent = "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)",
                extraClientFields = mapOf("deviceMake" to "Apple", "deviceModel" to "iPhone16,2")
            ),
            YtClientSpec(
                name = "ANDROID",
                id = "3",
                version = "20.10.38",
                userAgent = "com.google.android.youtube/20.10.38 (Linux; U; Android 14) gzip",
                extraClientFields = mapOf("androidSdkVersion" to 34)
            ),
            YtClientSpec(
                name = "TVHTML5_SIMPLY_EMBEDDED_PLAYER",
                id = "85",
                version = "2.0",
                userAgent = DESKTOP_UA
            )
        )
        for (spec in clients) {
            val json = runCatching {
                val clientObj = JSONObject()
                    .put("clientName", spec.name)
                    .put("clientVersion", spec.version)
                    .put("hl", "pt")
                    .put("gl", "BR")
                spec.extraClientFields.forEach { (k, v) -> clientObj.put(k, v) }
                val payload = JSONObject().apply {
                    put("videoId", videoId)
                    put("contentCheckOk", true)
                    put("racyCheckOk", true)
                    put("context", JSONObject().put("client", clientObj))
                }
                val conn = (URL("https://www.youtube.com/youtubei/v1/player?prettyPrint=false").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    doOutput = true
                    connectTimeout = 10_000
                    readTimeout = 12_000
                    setRequestProperty("Content-Type", "application/json")
                    setRequestProperty("User-Agent", spec.userAgent)
                    setRequestProperty("X-YouTube-Client-Name", spec.id)
                    setRequestProperty("X-YouTube-Client-Version", spec.version)
                    setRequestProperty("Origin", "https://www.youtube.com")
                    setRequestProperty("Referer", "https://www.youtube.com/watch?v=$videoId")
                }
                try {
                    OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(payload.toString()) }
                    if (conn.responseCode in 200..299) {
                        val txt = conn.inputStream.bufferedReader().use { it.readText() }
                        val parsed = JSONObject(txt)
                        val sd = parsed.optJSONObject("streamingData")
                        val hasDirectAudio = sd != null && (
                            pickBestYouTubeAudioFormat(sd.optJSONArray("adaptiveFormats") ?: JSONArray()) != null ||
                                pickBestYouTubeAudioFormat(sd.optJSONArray("formats") ?: JSONArray()) != null
                            )
                        if (hasDirectAudio) parsed else null
                    } else null
                } finally {
                    conn.disconnect()
                }
            }.getOrNull()
            if (json != null) return YtClientResult(json, spec.userAgent)
        }

        // Fallback: scrape ytInitialPlayerResponse from watch HTML
        val scraped = runCatching {
            val html = httpGetText("https://www.youtube.com/watch?v=$videoId", DESKTOP_UA)
            val m = YT_INITIAL_PLAYER_REGEX.find(html) ?: return@runCatching null
            JSONObject(m.groupValues[1])
        }.getOrNull()
        return scraped?.let { YtClientResult(it, DESKTOP_UA) }
    }

    /** Public read-only Piped/Invidious fallback when direct YouTube Innertube denies mobile IP. */
    private fun fetchPublicFallbackYouTubeAudio(videoId: String): Triple<String, String, String>? {
        val pipedBases = listOf(
            "https://api.piped.private.coffee",
            "https://pipedapi.kavin.rocks",
            "https://pipedapi.adminforge.de"
        )
        for (base in pipedBases) {
            val hit = runCatching {
                val txt = httpGetText("$base/streams/$videoId", DESKTOP_UA, timeoutMs = 8_000)
                val obj = JSONObject(txt)
                val title = obj.optString("title")
                val streams = obj.optJSONArray("audioStreams") ?: return@runCatching null
                var bestM4a: Pair<Int, String>? = null
                var bestAny: Pair<Int, String>? = null
                for (i in 0 until streams.length()) {
                    val s = streams.optJSONObject(i) ?: continue
                    val u = s.optString("url")
                    if (!u.startsWith("http")) continue
                    val mime = s.optString("mimeType").lowercase()
                    val br = s.optInt("bitrate", 0)
                    if ("mp4" in mime || "m4a" in mime) {
                        if (bestM4a == null || br > bestM4a.first) bestM4a = br to u
                    } else {
                        if (bestAny == null || br > bestAny.first) bestAny = br to u
                    }
                }
                when {
                    bestM4a != null -> Triple(bestM4a.second, title, "m4a")
                    bestAny != null -> Triple(bestAny.second, title, "webm")
                    else -> null
                }
            }.getOrNull()
            if (hit != null) return hit
        }

        val invidiousBases = listOf(
            "https://inv.nadeko.net",
            "https://invidious.nerdvpn.de",
            "https://yewtu.be"
        )
        for (base in invidiousBases) {
            val hit = runCatching {
                val txt = httpGetText("$base/api/v1/videos/$videoId", DESKTOP_UA, timeoutMs = 8_000)
                val obj = JSONObject(txt)
                val title = obj.optString("title")
                val adaptive = obj.optJSONArray("adaptiveFormats") ?: return@runCatching null
                val picked = pickBestYouTubeAudioFormat(adaptive) ?: return@runCatching null
                Triple(picked.first, title, picked.second)
            }.getOrNull()
            if (hit != null) return hit
        }
        return null
    }

    /** Returns Pair(directUrl, ext) preferring M4A/AAC, then other audio formats, then progressive MP4 (audio stripped via MediaExtractor). */
    private fun pickBestYouTubeAudioFormat(formats: JSONArray): Pair<String, String>? {
        var bestM4a: Pair<Int, String>? = null
        var bestOtherAudio: Pair<Int, String>? = null
        var bestMuxedMp4: Pair<Int, String>? = null
        for (i in 0 until formats.length()) {
            val f = formats.optJSONObject(i) ?: continue
            val directUrl = f.optString("url")
            if (!directUrl.startsWith("http")) continue
            val mime = f.optString("mimeType").lowercase()
            val bitrate = f.optInt("bitrate", 0)
            val itag = f.optInt("itag", -1)
            when {
                mime.startsWith("audio/mp4") -> {
                    if (bestM4a == null || bitrate > bestM4a.first) bestM4a = bitrate to directUrl
                }
                mime.startsWith("audio/") -> {
                    if (bestOtherAudio == null || bitrate > bestOtherAudio.first) bestOtherAudio = bitrate to directUrl
                }
                mime.startsWith("video/mp4") && (itag == 18 || itag == 22 || mime.contains("mp4a")) -> {
                    if (bestMuxedMp4 == null || bitrate < bestMuxedMp4.first) bestMuxedMp4 = bitrate to directUrl
                }
            }
        }
        return when {
            bestM4a != null -> bestM4a.second to "m4a"
            bestOtherAudio != null -> bestOtherAudio.second to "webm"
            bestMuxedMp4 != null -> bestMuxedMp4.second to "mp4"
            else -> null
        }
    }

    // ── Shared Download & Auto Video→WAV Conversion ────────────────────────

    private suspend fun downloadAndConvertIfVideo(
        context: Context,
        mediaUrl: String,
        baseName: String,
        forcedExt: String?,
        onStatus: (String) -> Unit,
        onProgress: (Float) -> Unit,
        userAgent: String = MOBILE_UA,
        sendRangeHeader: Boolean = false
    ): File {
        val conn = openConn(mediaUrl, userAgent).apply {
            if (sendRangeHeader) {
                setRequestProperty("Range", "bytes=0-")
            }
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                error("Servidor retornou HTTP $code")
            }
            val contentType = (conn.contentType ?: "").lowercase()
            if (contentType.contains("text/html")) {
                error("O link retornou uma página HTML em vez de áudio/vídeo direto.")
            }
            val outDir = File(context.cacheDir, "imports").apply { mkdirs() }
            val ext = forcedExt ?: mediaUrl.substringBefore('?').substringAfterLast('.', "")
                .lowercase()
                .takeIf { it in setOf("wav", "mp3", "m4a", "aac", "ogg", "flac", "mp4", "webm", "mov", "opus") }
                ?: when {
                    contentType.contains("wav") -> "wav"
                    contentType.contains("ogg") -> "ogg"
                    contentType.contains("mp4") || contentType.contains("aac") -> "m4a"
                    contentType.contains("webm") -> "webm"
                    else -> "mp3"
                }
            val rawFile = File(outDir, "${sanitizeBaseName(baseName, "audio")}_${System.currentTimeMillis()}.$ext")
            val totalLen = conn.contentLengthLong
            BufferedInputStream(conn.inputStream).use { input ->
                FileOutputStream(rawFile).use { output ->
                    val buf = ByteArray(16 * 1024)
                    var copied = 0L
                    while (true) {
                        val r = input.read(buf)
                        if (r <= 0) break
                        output.write(buf, 0, r)
                        copied += r
                        if (totalLen > 0) {
                            onProgress((copied.toFloat() / totalLen.toFloat() * 0.85f).coerceIn(0f, 0.85f))
                        }
                    }
                }
            }
            if (ext in setOf("mp4", "webm", "mov")) {
                onStatus("Convertendo vídeo/webm para WAV...")
                val wavRes = extractAudioToWav(context, Uri.fromFile(rawFile), baseName) { p ->
                    onProgress(0.85f + p * 0.15f)
                }
                val wav = wavRes.getOrNull()
                if (wav != null && wav.length() > 44L) {
                    runCatching { rawFile.delete() }
                    return wav
                }
            }
            onProgress(1f)
            return rawFile
        } finally {
            conn.disconnect()
        }
    }

    private fun resolveRedirects(startUrl: String, maxHops: Int = 8): String {
        var current = startUrl
        repeat(maxHops) {
            val nextUrl = runCatching {
                val headConn = (URL(current).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    requestMethod = "HEAD"
                    connectTimeout = 8_000
                    readTimeout = 8_000
                    setRequestProperty("User-Agent", MOBILE_UA)
                }
                val (code, headLocation) = try {
                    val rc = headConn.responseCode
                    rc to if (rc in 300..399) headConn.getHeaderField("Location") else null
                } finally {
                    headConn.disconnect()
                }
                val location = when {
                    code in 300..399 -> headLocation
                    code == 400 || code == 403 || code == 405 -> {
                        val getConn = (URL(current).openConnection() as HttpURLConnection).apply {
                            instanceFollowRedirects = false
                            requestMethod = "GET"
                            connectTimeout = 8_000
                            readTimeout = 8_000
                            setRequestProperty("User-Agent", MOBILE_UA)
                        }
                        try {
                            val gc = getConn.responseCode
                            if (gc in 300..399) getConn.getHeaderField("Location") else null
                        } finally {
                            getConn.disconnect()
                        }
                    }
                    else -> null
                } ?: return@runCatching null
                val resolved = URL(URL(current), location).toString()
                if (resolved.startsWith("http://") || resolved.startsWith("https://")) resolved else null
            }.getOrNull() ?: return current
            current = nextUrl
        }
        return current
    }

    private fun httpGetText(urlStr: String, userAgent: String, timeoutMs: Int = 15_000): String {
        val conn = openConn(urlStr, userAgent, timeoutMs)
        try {
            val code = conn.responseCode
            if (code !in 200..299) error("HTTP $code ao acessar $urlStr")
            return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun openConn(urlStr: String, userAgent: String, timeoutMs: Int = 15_000): HttpURLConnection =
        (URL(urlStr).openConnection() as HttpURLConnection).apply {
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", userAgent)
            setRequestProperty("Accept", "*/*")
            setRequestProperty("Accept-Language", "pt-BR,pt;q=0.9,en-US;q=0.8,en;q=0.7")
        }

    private fun extractHtmlTitle(html: String): String {
        val raw = HTML_TITLE_REGEX.find(html)?.groupValues?.getOrNull(1).orEmpty()
        return decodeHtmlEntities(raw).trim()
    }

    private fun decodeHtmlEntities(raw: String): String =
        Html.fromHtml(raw, Html.FROM_HTML_MODE_LEGACY).toString()

    private fun sanitizeBaseName(raw: String, fallback: String): String =
        raw.replace(Regex("[^A-Za-z0-9_\\- ]"), "_")
            .trim()
            .replace(Regex("\\s+"), "_")
            .take(36)
            .ifBlank { fallback }

    private fun buildWavHeader(dataLen: Long, sampleRate: Int, channels: Int, bitsPerSample: Int): ByteArray {
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = channels * bitsPerSample / 8
        val bb = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        bb.put("RIFF".toByteArray())
        bb.putInt((36 + dataLen).toInt())
        bb.put("WAVE".toByteArray())
        bb.put("fmt ".toByteArray())
        bb.putInt(16)
        bb.putShort(1)
        bb.putShort(channels.toShort())
        bb.putInt(sampleRate)
        bb.putInt(byteRate)
        bb.putShort(blockAlign.toShort())
        bb.putShort(bitsPerSample.toShort())
        bb.put("data".toByteArray())
        bb.putInt(dataLen.toInt())
        return bb.array()
    }
}
