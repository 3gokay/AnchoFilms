package tr.rascal.films.Core.Stream

import android.util.Base64
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import tr.rascal.films.Core.Network.StreamSessionDto
import tr.rascal.films.Core.Network.SubtitleTrackDto
import tr.rascal.films.Core.Storage.LocalMovieDatabase

/**
 * On-device port of dead-link refresher: fetches movie page / search results from the source host,
 * decodes `var scx = {...};` (ROT13 + Base64), verifies candidates with LocalStreamExtractor,
 * and persists the working link back into the writable local SQLite movies database.
 */
class LocalLinkRefresher(
    http: OkHttpClient,
    private val localDb: LocalMovieDatabase,
    private val extractor: LocalStreamExtractor,
) {
    private val client: OkHttpClient = http.newBuilder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val mutexes = ConcurrentHashMap<Int, Mutex>()
    private val lastFailAt = ConcurrentHashMap<Int, Long>()

    suspend fun TryAutoRefresh(
        movieId: Int,
        slug: String = "",
        failedUrl: String = "",
        force: Boolean = false,
    ): Result<StreamSessionDto> = withContext(Dispatchers.IO) {
        val target = localDb.FindMovieForRefresh(movieId, slug, failedUrl)
            ?: return@withContext Result.failure(IllegalStateException("Film yerel veritabanında bulunamadı."))

        val lock = mutexes.getOrPut(target.id) { Mutex() }
        lock.withLock {
            if (!force) {
                val lastFail = lastFailAt[target.id] ?: 0L
                if (System.currentTimeMillis() - lastFail < FAILED_COOLDOWN_MS) {
                    return@withLock Result.failure(
                        IllegalStateException("Yakın zamanda yenileme denendi, çalışan yeni link bulunamadı."),
                    )
                }
            }

            val failedNorm = NormalizeCandidateUrl(failedUrl).lowercase()
            val candidatePages = LinkedHashSet<String>()
            if (target.sourceUrl.contains("fullhdfilmizlesene", ignoreCase = true) &&
                target.sourceUrl.startsWith("http", ignoreCase = true)
            ) {
                candidatePages.add(target.sourceUrl)
            }
            if (target.slug.isNotBlank()) {
                candidatePages.add("$BASE_HOST/film/${target.slug}/")
            }

            val triedPages = HashSet<String>()

            suspend fun tryPage(pageUrl: String): RefreshHit? {
                if (!triedPages.add(pageUrl)) return null
                val html = FetchHtml(pageUrl)
                if (html.isBlank()) return null
                val parsed = ParseScxFromHtml(html) ?: return null

                val ordered = ArrayList<String>(parsed.allUrls.size)
                parsed.allUrls.filterTo(ordered) { it.lowercase() != failedNorm }
                for (candidate in ordered) {
                    if (!IsUsableVideoUrl(candidate)) continue
                    val extracted = extractor.Extract(candidate).getOrNull() ?: continue
                    if (extracted.masterUrl.isNotBlank()) {
                        return RefreshHit(
                            pageUrl = pageUrl,
                            primaryUrl = candidate,
                            videoSourcesJson = parsed.videoSources.toString(),
                            extracted = extracted,
                        )
                    }
                }
                return null
            }

            try {
                // Pass 1: direct movie page URLs
                for (pageUrl in candidatePages) {
                    val hit = tryPage(pageUrl)
                    if (hit != null) {
                        return@withLock PersistAndReturn(target.id, hit)
                    }
                }

                // Pass 2: search by title / original title (catches -2 reuploads)
                val queries = listOf(target.title, target.originalTitle)
                    .map { it.trim() }
                    .filter { it.length >= 2 }
                    .distinct()

                for (q in queries) {
                    val encoded = URLEncoder.encode(q, Charsets.UTF_8.name())
                    val searchHtml = FetchHtml("$BASE_HOST/arama/$encoded/")
                    val links = ExtractSearchLinks(searchHtml, target.slug)
                    for (link in links) {
                        val hit = tryPage(link)
                        if (hit != null) {
                            return@withLock PersistAndReturn(target.id, hit)
                        }
                    }
                }

                lastFailAt[target.id] = System.currentTimeMillis()
                Result.failure(IllegalStateException("Çalışan yeni yayın linki bulunamadı."))
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                lastFailAt[target.id] = System.currentTimeMillis()
                Result.failure(e)
            }
        }
    }

    private fun PersistAndReturn(movieId: Int, hit: RefreshHit): Result<StreamSessionDto> {
        lastFailAt.remove(movieId)
        runCatching {
            localDb.UpdateMovieSources(
                movieId = movieId,
                primaryUrl = hit.primaryUrl,
                videoSourcesJson = hit.videoSourcesJson,
                sourcePageUrl = hit.pageUrl,
            )
        }
        val tracks = hit.extracted.tracks.map { t ->
            SubtitleTrackDto(
                label = t.label,
                file = t.file,
                kind = "captions",
                isDefault = t.isDefault,
            )
        }
        return Result.success(
            StreamSessionDto(
                masterUrl = hit.extracted.masterUrl,
                fallbackMasterUrl = hit.extracted.fallbackMasterUrl,
                proxiedMasterUrl = hit.extracted.masterUrl,
                tracks = tracks,
                hasAudioTrack = hit.extracted.hasAudioTrack,
                embedOrigin = hit.extracted.embedOrigin,
                refreshed = true,
            ),
        )
    }

    private fun FetchHtml(url: String): String {
        if (!url.startsWith("http://", ignoreCase = true) &&
            !url.startsWith("https://", ignoreCase = true)
        ) {
            return ""
        }
        return try {
            val req = Request.Builder()
                .url(url)
                .get()
                .header("User-Agent", CHROME_UA)
                .header("Referer", "$BASE_HOST/")
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "tr-TR,tr;q=0.9,en-US;q=0.8")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return ""
                val body = resp.body?.string().orEmpty()
                if (body.length > MAX_HTML_BYTES) body.substring(0, MAX_HTML_BYTES) else body
            }
        } catch (_: Exception) {
            ""
        }
    }

    private fun ExtractSearchLinks(html: String, movieSlug: String): List<String> {
        if (html.isBlank()) return emptyList()
        val links = LinkedHashSet<String>()
        SEARCH_LINK_REGEX.findAll(html).forEach { match ->
            links.add(match.groupValues[1])
        }
        val slugBase = movieSlug.replace(TRAILING_NUM_REGEX, "").lowercase()
        val sorted = if (slugBase.isNotEmpty()) {
            links.sortedBy { if (it.lowercase().contains(slugBase)) 0 else 1 }
        } else {
            links.toList()
        }
        return sorted.take(5)
    }

    private fun ParseScxFromHtml(html: String): ParsedScx? {
        val match = SCX_REGEX.find(html) ?: return null
        val scxJson = try {
            JSONObject(match.groupValues[1])
        } catch (_: Exception) {
            return null
        }

        val videoSources = JSONObject()
        val allUrls = ArrayList<String>()
        val seen = HashSet<String>()

        val keys = scxJson.keys()
        while (keys.hasNext()) {
            val sourceKey = keys.next()
            val sourceData = scxJson.optJSONObject(sourceKey) ?: continue
            val encodedTitle = sourceData.optString("tt", "")
            val sourceTitle = if (encodedTitle.isNotBlank()) {
                runCatching {
                    String(Base64.decode(encodedTitle, Base64.DEFAULT), Charsets.UTF_8).trim()
                }.getOrDefault(sourceKey).ifEmpty { sourceKey }
            } else {
                sourceKey
            }

            val singleParts = JSONObject()
            val multiParts = JSONObject()
            val sx = sourceData.optJSONObject("sx") ?: continue

            DecodeSxSection(sx.opt("t"), singleParts, allUrls, seen)
            DecodeSxSection(sx.opt("p"), multiParts, allUrls, seen)

            if (singleParts.length() > 0 || multiParts.length() > 0) {
                val entry = JSONObject()
                    .put("name", sourceTitle)
                    .put("source_name", sourceTitle)
                    .put("order", sourceData.optInt("order", 1))
                    .put("single_parts", singleParts)
                    .put("multi_parts", multiParts)
                videoSources.put(sourceKey, entry)
            }
        }

        if (allUrls.isEmpty()) return null
        return ParsedScx(videoSources = videoSources, allUrls = allUrls)
    }

    private fun DecodeSxSection(
        rawSection: Any?,
        dest: JSONObject,
        allUrls: MutableList<String>,
        seen: MutableSet<String>,
    ) {
        when (rawSection) {
            is JSONArray -> {
                for (i in 0 until rawSection.length()) {
                    val enc = rawSection.optString(i, "")
                    val dec = NormalizeCandidateUrl(DecodeScxItem(enc))
                    if (dec.isNotEmpty()) {
                        dest.put("part_${i + 1}", dec)
                        if (IsUsableVideoUrl(dec) && seen.add(dec)) {
                            allUrls.add(dec)
                        }
                    }
                }
            }
            is JSONObject -> {
                val keys = rawSection.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val enc = rawSection.optString(k, "")
                    val dec = NormalizeCandidateUrl(DecodeScxItem(enc))
                    if (dec.isNotEmpty()) {
                        dest.put(k, dec)
                        if (IsUsableVideoUrl(dec) && seen.add(dec)) {
                            allUrls.add(dec)
                        }
                    }
                }
            }
        }
    }

    private fun Rot13(text: String): String {
        if (text.isEmpty()) return ""
        val sb = StringBuilder(text.length)
        for (ch in text) {
            val mapped = when (ch) {
                in 'a'..'z' -> ('a' + (ch - 'a' + 13) % 26)
                in 'A'..'Z' -> ('A' + (ch - 'A' + 13) % 26)
                else -> ch
            }
            sb.append(mapped)
        }
        return sb.toString()
    }

    private fun DecodeScxItem(encodedStr: String): String {
        val trimmed = encodedStr.trim()
        if (trimmed.isEmpty()) return ""
        return try {
            var rot = Rot13(trimmed)
            val pad = (4 - (rot.length % 4)) % 4
            if (pad > 0) rot += "=".repeat(pad)
            val decoded = String(Base64.decode(rot, Base64.DEFAULT), Charsets.UTF_8).trim()
            when {
                decoded.startsWith("//") -> "https:$decoded"
                decoded.startsWith("http://", ignoreCase = true) ||
                    decoded.startsWith("https://", ignoreCase = true) -> decoded
                else -> ""
            }
        } catch (_: Exception) {
            ""
        }
    }

    private fun NormalizeCandidateUrl(rawUrl: String): String {
        var u = rawUrl.trim()
        if (u.isEmpty()) return ""
        if (u.startsWith("//")) u = "https:$u"
        u = RAPID_NET_REGEX.replace(u, "https://rapidvid.org")
        return u
    }

    private fun IsUsableVideoUrl(url: String): Boolean {
        if (!url.startsWith("http://", ignoreCase = true) &&
            !url.startsWith("https://", ignoreCase = true)
        ) {
            return false
        }
        return !BLOCKED_HOST_REGEX.containsMatchIn(url)
    }

    private data class ParsedScx(
        val videoSources: JSONObject,
        val allUrls: List<String>,
    )

    private data class RefreshHit(
        val pageUrl: String,
        val primaryUrl: String,
        val videoSourcesJson: String,
        val extracted: ExtractedStream,
    )

    companion object {
        private const val BASE_HOST = "https://www.fullhdfilmizlesene.now"
        private const val FAILED_COOLDOWN_MS = 120_000L
        private const val MAX_HTML_BYTES = 4 * 1024 * 1024
        private const val CHROME_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"

        private val SCX_REGEX = Regex("""var\s+scx\s*=\s*(\{[\s\S]*?\});""")
        private val SEARCH_LINK_REGEX =
            Regex("""href="(https://www\.fullhdfilmizlesene\.now/film/[^"]+)"""", RegexOption.IGNORE_CASE)
        private val TRAILING_NUM_REGEX = Regex("""-\d+$""")
        private val RAPID_NET_REGEX = Regex("""^https?://rapidvid\.net""", RegexOption.IGNORE_CASE)
        private val BLOCKED_HOST_REGEX =
            Regex("""youtube\.com|youtu\.be|dailymotion\.com|vk\.com""", RegexOption.IGNORE_CASE)
    }
}
