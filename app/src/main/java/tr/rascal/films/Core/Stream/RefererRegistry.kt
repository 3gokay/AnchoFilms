package tr.rascal.films.Core.Stream

import android.util.LruCache
import java.net.URL

class RefererRegistry {

    private val cache = LruCache<String, String>(MaxEntries)

    fun Put(url: String, referer: String) {
        val cleanReferer = referer.trim()
        if (url.isBlank() || cleanReferer.isEmpty()) return
        val normalized = NormalizeUrl(url) ?: return
        cache.put(normalized, cleanReferer)
    }

    fun Get(url: String): String? {
        if (url.isBlank()) return null
        val normalized = NormalizeUrl(url) ?: return null
        return cache.get(normalized)
    }

    fun GetOrOrigin(url: String): String {
        if (url.isBlank()) return ""
        val hinted = Get(url)
        if (!hinted.isNullOrEmpty()) return hinted
        return ExtractOrigin(url).orEmpty()
    }

    fun GetAlternateReferer(url: String, usedReferer: String): String {
        if (url.isBlank()) return ""
        val parsed = ParseUrl(url) ?: return ""
        val ownOrigin = BuildOrigin(parsed)
        if (usedReferer.isNotEmpty() && usedReferer != ownOrigin) {
            return ownOrigin
        }
        val host = parsed.host.lowercase()
        if (host.contains("rapid") || host.contains("vidmoxy") || host.contains("cdn")) {
            if (usedReferer != RapidFallbackReferer) {
                return RapidFallbackReferer
            }
        }
        return ""
    }

    fun Clear() {
        cache.evictAll()
    }

    private fun NormalizeUrl(rawUrl: String): String? {
        val parsed = ParseUrl(rawUrl) ?: return null
        val origin = BuildOrigin(parsed)
        val path = parsed.path
        val normalizedPath = if (path.isEmpty()) "" else path.removePrefix("/")
        val query = if (!parsed.query.isNullOrEmpty()) "?${parsed.query}" else ""
        val ref = if (!parsed.ref.isNullOrEmpty()) "#${parsed.ref}" else ""
        return "$origin$normalizedPath$query$ref"
    }

    private fun ExtractOrigin(rawUrl: String): String? {
        val parsed = ParseUrl(rawUrl) ?: return null
        return BuildOrigin(parsed)
    }

    private fun BuildOrigin(parsed: URL): String {
        val protocol = parsed.protocol.lowercase()
        val host = parsed.host.lowercase()
        val portPart = if (parsed.port != -1 && parsed.port != parsed.defaultPort) {
            ":${parsed.port}"
        } else {
            ""
        }
        return "$protocol://$host$portPart/"
    }

    private fun ParseUrl(rawUrl: String): URL? {
        return try {
            val trimmed = rawUrl.trim()
            if (trimmed.isEmpty()) null else URL(trimmed)
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        private const val MaxEntries = 20_000
        private const val RapidFallbackReferer = "https://rapidvid.org/"
    }
}
