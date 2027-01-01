package tr.rascal.films.Core.Storage

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import tr.rascal.films.Core.Network.WatchProgressDto

class LocalPreferences(context: Context) {

    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )
    private val lock = Any()

    fun GetUseOnDeviceProxy(): Boolean = true

    fun SetUseOnDeviceProxy(enabled: Boolean) {
        synchronized(lock) {
            prefs.edit().putBoolean(KEY_USE_ON_DEVICE_PROXY, true).apply()
        }
    }

    fun GetDarkTheme(): Boolean = true

    fun SetDarkTheme(dark: Boolean) {
        synchronized(lock) {
            prefs.edit().putBoolean(KEY_DARK_THEME, true).apply()
        }
    }

    fun GetBookmarkIds(): Set<Int> {
        synchronized(lock) {
            return ReadBookmarkIdsLocked()
        }
    }

    fun SetBookmarkIds(ids: Set<Int>) {
        synchronized(lock) {
            WriteBookmarkIdsLocked(ids)
        }
    }

    fun ToggleLocalBookmark(movieId: Int): Boolean {
        synchronized(lock) {
            val mutable = ReadBookmarkIdsLocked().toMutableSet()
            val added = if (mutable.contains(movieId)) {
                mutable.remove(movieId)
                false
            } else {
                mutable.add(movieId)
                true
            }
            WriteBookmarkIdsLocked(mutable)
            return added
        }
    }

    fun GetRecentSearches(): List<String> {
        synchronized(lock) {
            return ReadRecentSearchesLocked()
        }
    }

    fun AddRecentSearch(q: String) {
        val clean = q.trim()
        if (clean.isEmpty()) return
        synchronized(lock) {
            val updated = ReadRecentSearchesLocked()
                .filterNot { it.equals(clean, ignoreCase = true) }
                .toMutableList()
            updated.add(0, clean)
            val trimmed = updated.take(MAX_RECENT_SEARCHES)
            val arr = JSONArray()
            trimmed.forEach { arr.put(it) }
            prefs.edit().putString(KEY_RECENT_SEARCHES, arr.toString()).apply()
        }
    }

    fun ClearRecentSearches() {
        synchronized(lock) {
            prefs.edit().remove(KEY_RECENT_SEARCHES).apply()
        }
    }

    fun GetWatchHistory(): List<WatchProgressDto> {
        synchronized(lock) {
            return ReadWatchHistoryLocked()
        }
    }

    fun SaveWatchProgress(progress: WatchProgressDto) {
        if (progress.movieId <= 0) return
        synchronized(lock) {
            val safePercent = progress.percent.coerceIn(0, 100)
            val normalized = progress.copy(
                percent = safePercent,
                updatedAt = if (progress.updatedAt > 0L) progress.updatedAt else System.currentTimeMillis()
            )
            val filtered = ReadWatchHistoryLocked()
                .filterNot { it.movieId == normalized.movieId }
                .toMutableList()
            filtered.add(normalized)
            val sorted = filtered
                .sortedByDescending { it.updatedAt }
                .take(MAX_WATCH_HISTORY)
            WriteWatchHistoryLocked(sorted)
        }
    }

    fun GetProgressForMovie(movieId: Int): WatchProgressDto? {
        if (movieId <= 0) return null
        synchronized(lock) {
            return ReadWatchHistoryLocked().firstOrNull { it.movieId == movieId }
        }
    }

    fun RemoveWatchProgress(movieId: Int) {
        if (movieId <= 0) return
        synchronized(lock) {
            val updated = ReadWatchHistoryLocked().filterNot { it.movieId == movieId }
            WriteWatchHistoryLocked(updated)
        }
    }

    fun GetSubtitleScale(): Float =
        prefs.getFloat(KEY_SUBTITLE_SCALE, 1.0f).coerceIn(0.5f, 2.5f)

    fun SetSubtitleScale(scale: Float) {
        synchronized(lock) {
            prefs.edit().putFloat(KEY_SUBTITLE_SCALE, scale.coerceIn(0.5f, 2.5f)).apply()
        }
    }

    fun GetPlaybackSpeed(): Float =
        prefs.getFloat(KEY_PLAYBACK_SPEED, 1.0f).coerceIn(0.25f, 3.0f)

    fun SetPlaybackSpeed(speed: Float) {
        synchronized(lock) {
            prefs.edit().putFloat(KEY_PLAYBACK_SPEED, speed.coerceIn(0.25f, 3.0f)).apply()
        }
    }

    private fun ReadBookmarkIdsLocked(): Set<Int> {
        val raw = prefs.getString(KEY_BOOKMARK_IDS, null) ?: return emptySet()
        if (raw.isBlank()) return emptySet()
        return try {
            val arr = JSONArray(raw)
            val result = LinkedHashSet<Int>(arr.length())
            for (i in 0 until arr.length()) {
                val id = arr.optInt(i, -1)
                if (id > 0) result.add(id)
            }
            result
        } catch (_: Exception) {
            emptySet()
        }
    }

    private fun WriteBookmarkIdsLocked(ids: Set<Int>) {
        val arr = JSONArray()
        ids.filter { it > 0 }.forEach { arr.put(it) }
        prefs.edit().putString(KEY_BOOKMARK_IDS, arr.toString()).apply()
    }

    private fun ReadRecentSearchesLocked(): List<String> {
        val raw = prefs.getString(KEY_RECENT_SEARCHES, null) ?: return emptyList()
        if (raw.isBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            val result = ArrayList<String>(arr.length())
            for (i in 0 until arr.length()) {
                val item = arr.optString(i, "").trim()
                if (item.isNotEmpty() && !item.equals("null", ignoreCase = true)) {
                    result.add(item)
                }
            }
            result.take(MAX_RECENT_SEARCHES)
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun ReadWatchHistoryLocked(): List<WatchProgressDto> {
        val raw = prefs.getString(KEY_WATCH_HISTORY, null) ?: return emptyList()
        if (raw.isBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            val result = ArrayList<WatchProgressDto>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val movieId = obj.optInt("movieId", 0)
                if (movieId <= 0) continue
                result.add(
                    WatchProgressDto(
                        movieId = movieId,
                        timeSec = obj.optDouble("timeSec", 0.0).takeIf { !it.isNaN() } ?: 0.0,
                        durationSec = obj.optDouble("durationSec", 0.0).takeIf { !it.isNaN() } ?: 0.0,
                        percent = obj.optInt("percent", 0).coerceIn(0, 100),
                        updatedAt = obj.optLong("updatedAt", 0L),
                        title = OptCleanString(obj, "title"),
                        slug = OptCleanString(obj, "slug"),
                        coverImage = OptCleanString(obj, "coverImage"),
                        year = obj.optInt("year", 0),
                        genre = OptCleanString(obj, "genre"),
                        durationMinutes = obj.optInt("durationMinutes", 0)
                    )
                )
            }
            result.sortedByDescending { it.updatedAt }.take(MAX_WATCH_HISTORY)
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun WriteWatchHistoryLocked(items: List<WatchProgressDto>) {
        val arr = JSONArray()
        items.take(MAX_WATCH_HISTORY).forEach { p ->
            val obj = JSONObject()
                .put("movieId", p.movieId)
                .put("timeSec", p.timeSec)
                .put("durationSec", p.durationSec)
                .put("percent", p.percent.coerceIn(0, 100))
                .put("updatedAt", p.updatedAt)
                .put("title", p.title)
                .put("slug", p.slug)
                .put("coverImage", p.coverImage)
                .put("year", p.year)
                .put("genre", p.genre)
                .put("durationMinutes", p.durationMinutes)
            arr.put(obj)
        }
        prefs.edit().putString(KEY_WATCH_HISTORY, arr.toString()).apply()
    }

    private fun OptCleanString(obj: JSONObject, key: String): String {
        if (!obj.has(key) || obj.isNull(key)) return ""
        val value = obj.optString(key, "").trim()
        return if (value.equals("null", ignoreCase = true)) "" else value
    }

    companion object {
        private const val PREFS_NAME = "rascal_films_prefs"
        private const val KEY_USE_ON_DEVICE_PROXY = "use_on_device_proxy"
        private const val KEY_DARK_THEME = "dark_theme"
        private const val KEY_BOOKMARK_IDS = "bookmark_ids"
        private const val KEY_RECENT_SEARCHES = "recent_searches"
        private const val KEY_WATCH_HISTORY = "watch_history"
        private const val KEY_SUBTITLE_SCALE = "subtitle_scale"
        private const val KEY_PLAYBACK_SPEED = "playback_speed"
        private const val MAX_RECENT_SEARCHES = 6
        private const val MAX_WATCH_HISTORY = 40
    }
}
