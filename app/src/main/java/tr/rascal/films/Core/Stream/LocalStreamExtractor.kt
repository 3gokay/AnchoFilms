package tr.rascal.films.Core.Stream

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URL
import java.util.concurrent.TimeUnit

data class ExtractedStream(
    val masterUrl: String,
    val fallbackMasterUrl: String,
    val tracks: List<ExtractedSubtitle>,
    val hasAudioTrack: Boolean,
    val embedOrigin: String
)

data class ExtractedSubtitle(
    val label: String,
    val file: String,
    val isDefault: Boolean
)

internal object StreamHeaders {
    const val UserAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64)"
    const val DefaultEmbedReferer = "https://fullhdfilmizlesene.now/"
    const val AcceptAny = "*/*"
    const val AcceptEncodingIdentity = "identity"
}

class LocalStreamExtractor(
    http: OkHttpClient,
    private val refererRegistry: RefererRegistry
) {

    private val extractClient: OkHttpClient = http.newBuilder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    suspend fun Extract(rawEmbedUrl: String): Result<ExtractedStream> = withContext(Dispatchers.IO) {
        try {
            if (rawEmbedUrl.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("Target is required"))
            }

            var normalizedUrl = rawEmbedUrl.trim()
            if (normalizedUrl.startsWith("//")) {
                normalizedUrl = "https:$normalizedUrl"
            }
            if (normalizedUrl.contains("rapidvid.net", ignoreCase = true)) {
                normalizedUrl = RapidNetRegex.replace(normalizedUrl, "https://rapidvid.org")
            }

            val parsedTarget = try {
                URL(normalizedUrl)
            } catch (_: Exception) {
                val prefixed = "https://vidmoxy.net" + if (normalizedUrl.startsWith("/")) {
                    normalizedUrl
                } else {
                    "/$normalizedUrl"
                }
                normalizedUrl = prefixed
                URL(prefixed)
            }

            val portPart = if (parsedTarget.port != -1 && parsedTarget.port != parsedTarget.defaultPort) {
                ":${parsedTarget.port}"
            } else {
                ""
            }
            val embedOrigin = "${parsedTarget.protocol.lowercase()}://${parsedTarget.host.lowercase()}$portPart/"

            val html = FetchEmbedHtml(normalizedUrl, embedOrigin)
                ?: return@withContext Result.failure(IllegalStateException("Source unavailable"))

            var masterUrl: String? = null
            var fallbackMasterUrl = ""
            val tracks = mutableListOf<ExtractedSubtitle>()
            var hasAudioTrack = false

            // 1. Direct sourceData / sources array or file: "...(oget|opl|.m3u8)..."
            val sourceDataMatch = SourceDataRegex.find(html) ?: DirectFileM3u8Regex.find(html)
            if (sourceDataMatch != null && sourceDataMatch.groupValues[1].isNotBlank()) {
                masterUrl = sourceDataMatch.groupValues[1].trim()
            }

            // 2. window._p8 encrypted JSON payload {cm, tm, ct, tr}
            if (masterUrl.isNullOrBlank()) {
                val p8Match = P8Regex.find(html)
                if (p8Match != null && p8Match.groupValues[1].isNotBlank()) {
                    val jsonStr = DecodeUtil.DecodeP8(p8Match.groupValues[1])
                    if (!jsonStr.isNullOrBlank()) {
                        try {
                            val json = JSONObject(jsonStr)
                            val cm = json.optString("cm", "").trim()
                            if (cm.isNotEmpty() && cm != "null") masterUrl = cm

                            val tm = json.optString("tm", "").trim()
                            if (tm.isNotEmpty() && tm != "null") fallbackMasterUrl = tm

                            val ctArray = json.optJSONArray("ct")
                            if (ctArray != null) {
                                for (i in 0 until ctArray.length()) {
                                    val obj = ctArray.optJSONObject(i) ?: continue
                                    var trackFile = obj.optString("file", "").trim()
                                    if (trackFile == "null") trackFile = ""
                                    if (trackFile.startsWith("//")) trackFile = "https:$trackFile"
                                    val label = obj.optString("label", "").trim().ifEmpty { "Altyazı" }
                                    val isDefault = IsJsTruthy(obj.opt("default"))
                                    if (trackFile.isNotEmpty()) {
                                        tracks.add(ExtractedSubtitle(label = label, file = trackFile, isDefault = isDefault))
                                    }
                                }
                            }

                            hasAudioTrack = IsJsTruthy(json.opt("tr"))
                        } catch (_: Exception) {
                            // Fall through to next extraction step
                        }
                    }
                }
            }

            // 3. Dean Edwards packed script
            if (masterUrl.isNullOrBlank()) {
                val packedMatch = DeanEdwardsRegex.find(html)
                if (packedMatch != null) {
                    val unpacked = DecodeUtil.UnpackDeanEdwards(packedMatch.value)
                    if (!unpacked.isNullOrBlank()) {
                        val unpackedFile = UnpackedFileRegex.find(unpacked)?.groupValues?.getOrNull(1)
                            ?: UnpackedUrlRegex.find(unpacked)?.value
                        if (!unpackedFile.isNullOrBlank()) {
                            masterUrl = unpackedFile.trim()
                        }
                    }
                }
            }

            // 4. Legacy obfuscated av(...) / _(...) call
            if (masterUrl.isNullOrBlank()) {
                val legacyMatch = LegacyCallRegex.find(html)
                if (legacyMatch != null && legacyMatch.groupValues[1].isNotBlank()) {
                    val decoded = DecodeUtil.DecodeLegacy(legacyMatch.groupValues[1])?.trim()
                    if (!decoded.isNullOrEmpty() && (decoded.startsWith("http://") || decoded.startsWith("https://"))) {
                        masterUrl = decoded
                    }
                }
            }

            // 5. Generic file: "...m3u8..."
            if (masterUrl.isNullOrBlank()) {
                val fileMatch = GenericFileM3u8Regex.find(html)
                if (fileMatch != null && fileMatch.groupValues[1].isNotBlank()) {
                    masterUrl = fileMatch.groupValues[1].trim()
                }
            }

            // 6. var sr = "..." host override
            if (masterUrl.isNullOrBlank()) {
                val srMatch = VarSrRegex.find(html)
                if (srMatch != null && srMatch.groupValues[1].isNotBlank()) {
                    var srHost = srMatch.groupValues[1].trim()
                    if (srHost.contains("\\x")) {
                        srHost = HexEscapeRegex.replace(srHost) { hexMatch ->
                            hexMatch.groupValues[1].toInt(16).toChar().toString()
                        }
                    }
                    masterUrl = "${parsedTarget.protocol}://$srHost${parsedTarget.path}"
                }
            }

            // 7. Raw .m3u8 URL scan
            if (masterUrl.isNullOrBlank()) {
                val rawM3u8Match = RawM3u8Regex.find(html)
                if (rawM3u8Match != null && rawM3u8Match.value.isNotBlank()) {
                    masterUrl = rawM3u8Match.value.trim()
                }
            }

            if (masterUrl.isNullOrBlank()) {
                return@withContext Result.failure(IllegalStateException("Stream could not be extracted"))
            }

            var resolvedMaster = masterUrl.trim()
            if (resolvedMaster.startsWith("//")) {
                resolvedMaster = "https:$resolvedMaster"
            }
            refererRegistry.Put(resolvedMaster, embedOrigin)

            var resolvedFallback = fallbackMasterUrl.trim()
            if (resolvedFallback.isNotEmpty()) {
                if (resolvedFallback.startsWith("//")) {
                    resolvedFallback = "https:$resolvedFallback"
                }
                refererRegistry.Put(resolvedFallback, embedOrigin)
            }

            for (track in tracks) {
                if (track.file.isNotEmpty()) {
                    refererRegistry.Put(track.file, embedOrigin)
                }
            }

            Result.success(
                ExtractedStream(
                    masterUrl = resolvedMaster,
                    fallbackMasterUrl = resolvedFallback,
                    tracks = tracks,
                    hasAudioTrack = hasAudioTrack,
                    embedOrigin = embedOrigin
                )
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun FetchEmbedHtml(url: String, embedOrigin: String): String? {
        val initialResult = ExecuteHtmlRequest(url, StreamHeaders.DefaultEmbedReferer)
        if (initialResult != null) return initialResult
        return ExecuteHtmlRequest(url, embedOrigin)
    }

    private fun ExecuteHtmlRequest(url: String, referer: String): String? {
        return try {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", StreamHeaders.UserAgent)
                .header("Referer", referer)
                .header("Accept", StreamHeaders.AcceptAny)
                .header("Accept-Encoding", StreamHeaders.AcceptEncodingIdentity)
                .get()
                .build()

            extractClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val body = response.body?.string()
                if (body.isNullOrBlank()) null else body
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun IsJsTruthy(value: Any?): Boolean {
        return when (value) {
            null, JSONObject.NULL -> false
            is Boolean -> value
            is Number -> value.toDouble() != 0.0 && !value.toDouble().isNaN()
            is String -> value.isNotEmpty()
            else -> true
        }
    }

    companion object {
        private val RapidNetRegex = Regex("""https?://rapidvid\.net""", RegexOption.IGNORE_CASE)
        private val SourceDataRegex = Regex(
            """(?:sourceData|sources)\s*=\s*\[\s*\{\s*file:\s*["']([^"']+)["']""",
            RegexOption.IGNORE_CASE
        )
        private val DirectFileM3u8Regex = Regex(
            """file:\s*["'](https?://[^"']*(?:oget|opl|\.m3u8)[^"']*)["']""",
            RegexOption.IGNORE_CASE
        )
        private val P8Regex = Regex("""window\._p8\s*=\s*['"]([^'"]+)['"]""")
        private val DeanEdwardsRegex = Regex("""eval\(function\(p,a,c,k,e,d\)[\s\S]+?\.split\('\|'\)\)\)""")
        private val UnpackedFileRegex = Regex("""file:\s*["'](https?://[^"']+)["']""", RegexOption.IGNORE_CASE)
        private val UnpackedUrlRegex = Regex(
            """https?://[^"'\s\\]*(?:oget|opl|\.m3u8)[^"'\s\\]*""",
            RegexOption.IGNORE_CASE
        )
        private val LegacyCallRegex = Regex("""(?:av|_)\s*\(\s*['"]([A-Za-z0-9+/=]+)['"]\s*\)""")
        private val GenericFileM3u8Regex = Regex(
            """["']?file["']?\s*:\s*["']([^"']+\.m3u8[^"']*)["']""",
            RegexOption.IGNORE_CASE
        )
        private val VarSrRegex = Regex("""var\s+sr\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
        private val HexEscapeRegex = Regex("""\\x([0-9A-Fa-f]{2})""")
        private val RawM3u8Regex = Regex("""https?://[^"'\s\\]+\.m3u8[^"'\s\\]*""", RegexOption.IGNORE_CASE)
    }
}
