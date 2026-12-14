package com.example.data.youtube

import android.util.Log
import com.example.domain.TranscriptStatus
import com.example.domain.YouTubeVideoInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

private const val TAG = "YouTubeExtractor"

class YouTubeExtractor {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun extractVideoId(rawUrl: String): String? {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return null
        val patterns = listOf(
            Regex("""(?:youtube\.com/watch\?(?:.*&)?v=|youtu\.be/|youtube\.com/shorts/|youtube\.com/embed/|youtube\.com/live/)([a-zA-Z0-9_-]{11})"""),
            Regex("""^([a-zA-Z0-9_-]{11})$""")
        )
        for (pattern in patterns) {
            val match = pattern.find(trimmed)
            if (match != null) {
                return match.groupValues[1]
            }
        }
        return null
    }

    fun isValidYouTubeUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) return false
        val lower = trimmed.lowercase()
        val isYoutubeHost = "youtube.com" in lower || "youtu.be" in lower || "m.youtube.com" in lower
        return isYoutubeHost && extractVideoId(trimmed) != null
    }

    suspend fun fetchVideoInfo(rawUrl: String, preferredLanguage: String = "pt"): Result<YouTubeVideoInfo> =
        withContext(Dispatchers.IO) {
            try {
                val videoId = extractVideoId(rawUrl)
                    ?: return@withContext Result.failure(
                        IllegalArgumentException("Link do YouTube inválido. Utilize um URL público como https://www.youtube.com/watch?v=... ou https://youtu.be/...")
                    )

                val canonicalUrl = "https://www.youtube.com/watch?v=$videoId"
                val oembedInfo = fetchOEmbed(canonicalUrl)
                val playerJson = fetchPlayerResponse(videoId)

                val videoDetails = playerJson?.optJSONObject("videoDetails")
                val title = videoDetails?.optString("title")?.takeIf { it.isNotBlank() }
                    ?: oembedInfo.first
                    ?: "Vídeo do YouTube ($videoId)"
                val channel = videoDetails?.optString("author")?.takeIf { it.isNotBlank() }
                    ?: oembedInfo.second
                    ?: "Canal público do YouTube"
                val lengthSeconds = videoDetails?.optString("lengthSeconds")?.toIntOrNull() ?: 0
                val durationLabel = if (lengthSeconds > 0) formatDuration(lengthSeconds) else "Duração não informada"
                val description = videoDetails?.optString("shortDescription").orEmpty()
                val thumbnailUrl = "https://img.youtube.com/vi/$videoId/hqdefault.jpg"

                val langCode = mapLanguageToIso(preferredLanguage)
                val captionResult = extractCaptionsFromPlayer(playerJson, langCode)

                val transcript = captionResult.first
                val status = if (transcript.isNotBlank()) {
                    TranscriptStatus.FULL_CAPTIONS
                } else {
                    TranscriptStatus.METADATA_ONLY
                }
                val limitationNote = if (transcript.isNotBlank()) {
                    "Transcrição obtida via legendas públicas do YouTube (${captionResult.second})."
                } else {
                    "Este vídeo não disponibiliza legendas públicas acessíveis automaticamente. Podes carregar o áudio/notas locais ou gerar o guia apenas com os metadados disponíveis (título e descrição)."
                }

                Result.success(
                    YouTubeVideoInfo(
                        videoId = videoId,
                        normalizedUrl = canonicalUrl,
                        title = title,
                        channelName = channel,
                        durationSeconds = lengthSeconds,
                        durationLabel = durationLabel,
                        thumbnailUrl = thumbnailUrl,
                        description = description,
                        transcript = transcript,
                        transcriptStatus = status,
                        limitationNote = limitationNote
                    )
                )
            } catch (e: Exception) {
                Log.e(TAG, "Error fetching YouTube video info", e)
                Result.failure(e)
            }
        }

    private fun fetchOEmbed(canonicalUrl: String): Pair<String?, String?> {
        return try {
            val encoded = URLEncoder.encode(canonicalUrl, "UTF-8")
            val request = Request.Builder()
                .url("https://www.youtube.com/oembed?url=$encoded&format=json")
                .header("User-Agent", "Mozilla/5.0")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null to null
                val body = response.body?.string() ?: return null to null
                val json = JSONObject(body)
                json.optString("title").takeIf { it.isNotBlank() } to
                    json.optString("author_name").takeIf { it.isNotBlank() }
            }
        } catch (e: Exception) {
            Log.w(TAG, "oEmbed lookup failed", e)
            null to null
        }
    }

    private fun fetchPlayerResponse(videoId: String): JSONObject? {
        // Attempt 1: Innertube Android client endpoint (often includes full captionTracks cleanly)
        try {
            val payload = JSONObject().apply {
                put("videoId", videoId)
                put("context", JSONObject().apply {
                    put("client", JSONObject().apply {
                        put("clientName", "ANDROID")
                        put("clientVersion", "20.10.38")
                    })
                })
            }.toString()
            val req = Request.Builder()
                .url("https://www.youtube.com/youtubei/v1/player?prettyPrint=false")
                .post(payload.toRequestBody("application/json".toMediaType()))
                .header("User-Agent", "com.google.android.youtube/20.10.38 (Linux; U; Android 14)")
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val body = resp.body?.string()
                    if (!body.isNullOrBlank()) {
                        val json = JSONObject(body)
                        if (json.has("videoDetails") || json.has("captions")) {
                            return json
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Innertube player lookup fallback to watch HTML", e)
        }

        // Attempt 2: Parse ytInitialPlayerResponse from YouTube watch page
        return try {
            val req = Request.Builder()
                .url("https://www.youtube.com/watch?v=$videoId")
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                .header("Accept-Language", "pt-PT,pt;q=0.9,en;q=0.8")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val html = resp.body?.string() ?: return null
                extractJsonObjectAfterMarker(html, "ytInitialPlayerResponse = ")
            }
        } catch (e: Exception) {
            Log.w(TAG, "Watch HTML player lookup failed", e)
            null
        }
    }

    private fun extractJsonObjectAfterMarker(html: String, marker: String): JSONObject? {
        val startIdx = html.indexOf(marker)
        if (startIdx < 0) return null
        val jsonStart = html.indexOf('{', startIdx + marker.length)
        if (jsonStart < 0) return null

        var depth = 0
        var inString = false
        var escaped = false
        for (i in jsonStart until html.length) {
            val ch = html[i]
            if (escaped) {
                escaped = false
                continue
            }
            if (ch == '\\' && inString) {
                escaped = true
                continue
            }
            if (ch == '"') {
                inString = !inString
                continue
            }
            if (!inString) {
                if (ch == '{') depth++
                else if (ch == '}') {
                    depth--
                    if (depth == 0) {
                        val slice = html.substring(jsonStart, i + 1)
                        return JSONObject(slice)
                    }
                }
            }
        }
        return null
    }

    private fun extractCaptionsFromPlayer(playerJson: JSONObject?, preferredLang: String): Pair<String, String> {
        if (playerJson == null) return "" to ""
        val tracks = playerJson
            .optJSONObject("captions")
            ?.optJSONObject("playerCaptionsTracklistRenderer")
            ?.optJSONArray("captionTracks")
            ?: return "" to ""
        if (tracks.length() == 0) return "" to ""

        val candidates = (0 until tracks.length()).map { tracks.getJSONObject(it) }
        val chosen = candidates.firstOrNull {
            it.optString("languageCode").startsWith(preferredLang, ignoreCase = true) &&
                it.optString("kind") != "asr"
        } ?: candidates.firstOrNull {
            it.optString("languageCode").startsWith(preferredLang, ignoreCase = true)
        } ?: candidates.firstOrNull {
            it.optString("kind") != "asr"
        } ?: candidates.first()

        val baseUrl = chosen.optString("baseUrl").takeIf { it.isNotBlank() } ?: return "" to ""
        val langLabel = chosen.optString("languageCode", "auto")

        // Try json3 format first, then fallback to default timedtext XML
        val json3Url = if ("fmt=" in baseUrl) baseUrl else "$baseUrl&fmt=json3"
        try {
            val req = Request.Builder().url(json3Url).header("User-Agent", "Mozilla/5.0").build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val body = resp.body?.string().orEmpty()
                    if (body.trimStart().startsWith("{")) {
                        val parsed = parseJson3Captions(body)
                        if (parsed.isNotBlank()) return parsed to langLabel
                    } else if (body.trimStart().startsWith("<")) {
                        val parsed = parseXmlCaptions(body)
                        if (parsed.isNotBlank()) return parsed to langLabel
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Caption fetch json3 failed, trying XML", e)
        }

        return try {
            val req = Request.Builder().url(baseUrl).header("User-Agent", "Mozilla/5.0").build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return "" to ""
                val xml = resp.body?.string().orEmpty()
                parseXmlCaptions(xml) to langLabel
            }
        } catch (e: Exception) {
            Log.w(TAG, "Caption XML fetch failed", e)
            "" to ""
        }
    }

    private fun parseJson3Captions(jsonStr: String): String {
        val obj = JSONObject(jsonStr)
        val events = obj.optJSONArray("events") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until events.length()) {
            val ev = events.getJSONObject(i)
            val segs = ev.optJSONArray("segs") ?: continue
            val startMs = ev.optLong("tStartMs", 0L)
            val line = buildString {
                for (j in 0 until segs.length()) {
                    append(segs.getJSONObject(j).optString("utf8"))
                }
            }.replace("\n", " ").trim()
            if (line.isNotBlank()) {
                sb.append("[").append(formatDuration((startMs / 1000L).toInt())).append("] ").appendLine(line)
            }
        }
        return sb.toString().trim()
    }

    private fun parseXmlCaptions(xml: String): String {
        return try {
            val factory = XmlPullParserFactory.newInstance()
            val parser = factory.newPullParser()
            parser.setInput(StringReader(xml))
            val sb = StringBuilder()
            var eventType = parser.eventType
            var currentStart = 0
            while (eventType != XmlPullParser.END_DOCUMENT) {
                if (eventType == XmlPullParser.START_TAG && (parser.name == "text" || parser.name == "p")) {
                    val startAttr = parser.getAttributeValue(null, "start")?.toFloatOrNull()
                        ?: (parser.getAttributeValue(null, "t")?.toFloatOrNull()?.div(1000f))
                        ?: 0f
                    currentStart = startAttr.toInt()
                    val text = parser.nextText().replace("\n", " ").replace(Regex("\\s+"), " ").trim()
                    if (text.isNotBlank()) {
                        sb.append("[").append(formatDuration(currentStart)).append("] ").appendLine(decodeHtmlEntities(text))
                    }
                }
                eventType = parser.next()
            }
            sb.toString().trim()
        } catch (e: Exception) {
            Log.w(TAG, "XML caption parse failed", e)
            ""
        }
    }

    private fun decodeHtmlEntities(input: String): String =
        input.replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")

    private fun formatDuration(totalSeconds: Int): String {
        val h = totalSeconds / 3600
        val m = (totalSeconds % 3600) / 60
        val s = totalSeconds % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
    }

    private fun mapLanguageToIso(language: String): String = when {
        language.contains("Portugu", ignoreCase = true) -> "pt"
        language.contains("Ingl", ignoreCase = true) || language.contains("Eng", ignoreCase = true) -> "en"
        language.contains("Franc", ignoreCase = true) -> "fr"
        language.contains("Espan", ignoreCase = true) -> "es"
        language.contains("Alem", ignoreCase = true) -> "de"
        language.contains("Ital", ignoreCase = true) -> "it"
        else -> "pt"
    }
}
