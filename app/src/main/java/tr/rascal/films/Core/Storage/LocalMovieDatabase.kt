package tr.rascal.films.Core.Storage

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import java.io.File
import java.io.FileOutputStream
import java.text.Collator
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject
import tr.rascal.films.Core.Network.MovieItemDto
import tr.rascal.films.Core.Network.MoviePageDto
import tr.rascal.films.Core.Network.VideoSourceOption

data class MovieRefreshTarget(
    val id: Int,
    val slug: String,
    val title: String,
    val originalTitle: String,
    val sourceUrl: String,
    val primaryIframeSrc: String,
)

class LocalMovieDatabase(private val context: Context) {

    private val lock = Any()

    @Volatile
    private var database: SQLiteDatabase? = null

    @Volatile
    private var cachedGenres: List<String>? = null

    @Volatile
    private var cachedAvailable: Boolean? = null

    private val countCache = java.util.concurrent.ConcurrentHashMap<String, Int>()

    private fun GetDb(): SQLiteDatabase {
        database?.let { if (it.isOpen) return it }
        synchronized(lock) {
            database?.let { if (it.isOpen) return it }
            val dbFile = context.getDatabasePath(DB_FILE_NAME)
            val prefs = context.getSharedPreferences(META_PREFS_NAME, Context.MODE_PRIVATE)
            val installedVersion = prefs.getInt(KEY_DB_VERSION, 0)
            val assetSize = runCatching {
                context.assets.openFd(DB_FILE_NAME).length
            }.getOrDefault(-1L)

            val needsCopy = !dbFile.exists() ||
                dbFile.length() == 0L ||
                installedVersion != DB_ASSET_VERSION

            if (needsCopy) {
                dbFile.parentFile?.mkdirs()
                val tmpFile = File(dbFile.parentFile, "$DB_FILE_NAME.tmp")
                context.assets.open(DB_FILE_NAME).use { input ->
                    FileOutputStream(tmpFile).use { output ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            output.write(buf, 0, read)
                        }
                        output.flush()
                    }
                }
                if (dbFile.exists()) dbFile.delete()
                if (!tmpFile.renameTo(dbFile)) {
                    tmpFile.copyTo(dbFile, overwrite = true)
                    tmpFile.delete()
                }
                prefs.edit()
                    .putInt(KEY_DB_VERSION, DB_ASSET_VERSION)
                    .putLong(KEY_DB_ASSET_SIZE, assetSize)
                    .remove(KEY_GENRES_CACHE)
                    .apply()
            }

            val opened = SQLiteDatabase.openDatabase(
                dbFile.absolutePath,
                null,
                SQLiteDatabase.OPEN_READWRITE,
            )
            runCatching {
                opened.enableWriteAheadLogging()
                opened.execSQL("PRAGMA temp_store = MEMORY;")
                opened.execSQL("PRAGMA cache_size = -16000;")
                opened.execSQL("PRAGMA synchronous = NORMAL;")
            }
            database = opened
            return opened
        }
    }

    fun IsAvailable(): Boolean {
        cachedAvailable?.let { return it }
        val available = runCatching {
            context.assets.open(DB_FILE_NAME).close()
            true
        }.getOrDefault(context.getDatabasePath(DB_FILE_NAME).exists())
        cachedAvailable = available
        return available
    }

    fun FetchMovies(
        page: Int = 1,
        limit: Int = 24,
        genre: String = "",
        q: String = "",
        sort: String = "latest",
        minImdb: Double = 0.0,
    ): MoviePageDto {
        val db = GetDb()
        val safePage = page.coerceAtLeast(1)
        val safeLimit = limit.coerceIn(1, 100)
        val offset = (safePage - 1) * safeLimit

        val whereClauses = ArrayList<String>()
        val args = ArrayList<String>()

        if (minImdb > 0.0) {
            whereClauses.add("imdb_score >= ?")
            args.add(minImdb.toString())
        }

        val cleanGenre = genre.trim()
        if (cleanGenre.isNotEmpty() && !cleanGenre.equals("all", ignoreCase = true)) {
            whereClauses.add("genres LIKE ? ESCAPE '\\'")
            args.add("%\"${EscapeLike(cleanGenre)}\"%")
        }

        val cleanQ = q.trim()
        if (cleanQ.isNotEmpty()) {
            when (cleanQ.lowercase(TR_LOCALE)) {
                "dublaj" -> {
                    whereClauses.add("(languages LIKE ? OR languages LIKE ? OR title LIKE ?)")
                    args.add("%dublaj%")
                    args.add("%Dublaj%")
                    args.add("%dublaj%")
                }
                "altyaz", "altyazi", "altyazı" -> {
                    whereClauses.add("(languages LIKE ? OR languages LIKE ? OR languages LIKE ? OR title LIKE ?)")
                    args.add("%altyaz%")
                    args.add("%Altyaz%")
                    args.add("%altyazı%")
                    args.add("%altyaz%")
                }
                "4k", "uhd" -> {
                    whereClauses.add("(qualities LIKE ? OR qualities LIKE ? OR categories LIKE ? OR categories LIKE ? OR title LIKE ?)")
                    args.add("%4k%")
                    args.add("%4K%")
                    args.add("%4k%")
                    args.add("%4K%")
                    args.add("%4k%")
                }
                else -> {
                    val tokens = NormalizeSearch(cleanQ).split(' ').filter { it.isNotEmpty() }
                    if (tokens.isNotEmpty()) {
                        tokens.forEach { token ->
                            whereClauses.add("search_text LIKE ? ESCAPE '\\'")
                            args.add("%${EscapeLike(token)}%")
                        }
                    } else {
                        val wild = "%${EscapeLike(cleanQ)}%"
                        whereClauses.add("(title LIKE ? ESCAPE '\\' OR original_title LIKE ? ESCAPE '\\')")
                        args.add(wild)
                        args.add(wild)
                    }
                }
            }
        }

        val whereSql = if (whereClauses.isNotEmpty()) {
            "WHERE ${whereClauses.joinToString(" AND ")}"
        } else {
            ""
        }

        val orderSql = when (sort) {
            "imdb", "imdb_desc" -> "ORDER BY imdb_score DESC, year DESC, id ASC"
            "imdb_asc" -> "ORDER BY imdb_score ASC, year DESC, id ASC"
            "year", "year_desc", "latest" -> "ORDER BY year DESC, id ASC"
            "year_asc" -> "ORDER BY CASE WHEN year > 0 THEN year ELSE 9999 END ASC, id ASC"
            "title", "title_asc" -> "ORDER BY title COLLATE NOCASE ASC"
            "title_desc" -> "ORDER BY title COLLATE NOCASE DESC"
            "oldest", "id_desc" -> "ORDER BY id DESC"
            else -> "ORDER BY year DESC, id ASC"
        }

        val argsArray = args.toTypedArray()
        val countKey = "$whereSql|${args.joinToString("\u0000")}"
        val total = countCache[countKey] ?: db.rawQuery("SELECT COUNT(*) FROM movies $whereSql", argsArray).use { cursor ->
            if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }.also { countCache[countKey] = it }
        val totalPages = ((total + safeLimit - 1) / safeLimit).coerceAtLeast(1)

        val sql = """
            SELECT $LITE_COLUMNS
            FROM movies
            $whereSql
            $orderSql
            LIMIT ? OFFSET ?
        """.trimIndent()
        val pageArgs = argsArray + arrayOf(safeLimit.toString(), offset.toString())
        val items = db.rawQuery(sql, pageArgs).use { cursor ->
            ReadMovies(cursor, includeSources = false)
        }

        return MoviePageDto(
            items = items,
            page = safePage,
            limit = safeLimit,
            total = total,
            totalPages = totalPages,
        )
    }

    fun FetchHero(count: Int = 6): List<MovieItemDto> {
        val db = GetDb()
        val safeCount = count.coerceIn(1, 20)
        // Use indexed imdb_score pool instead of ORDER BY RANDOM() full-table scan
        val poolSize = 240
        val poolSql = """
            SELECT $FULL_COLUMNS
            FROM movies
            WHERE imdb_score >= 7.0 AND raw_cover_image IS NOT NULL AND raw_cover_image != ''
            ORDER BY imdb_score DESC, year DESC
            LIMIT $poolSize
        """.trimIndent()
        val pool = db.rawQuery(poolSql, null).use { cursor ->
            ReadMovies(cursor, includeSources = true)
        }
        return pool.shuffled().take(safeCount)
    }

    fun FetchGenres(): List<String> {
        cachedGenres?.let { return it }
        val prefs = context.getSharedPreferences(META_PREFS_NAME, Context.MODE_PRIVATE)
        val cachedJson = prefs.getString(KEY_GENRES_CACHE, null)
        if (!cachedJson.isNullOrBlank()) {
            val loaded = ParseStringListJson(cachedJson)
            if (loaded.isNotEmpty()) {
                cachedGenres = loaded
                return loaded
            }
        }
        val db = GetDb()
        val set = HashSet<String>()
        db.rawQuery("SELECT genres FROM movies WHERE genres IS NOT NULL AND genres != ''", null).use { cursor ->
            while (cursor.moveToNext()) {
                val raw = cursor.getString(0) ?: continue
                ParseStringListJson(raw).forEach { g ->
                    if (g.isNotBlank()) set.add(g.trim())
                }
            }
        }
        val collator = Collator.getInstance(TR_LOCALE)
        val sorted = set.sortedWith { a, b -> collator.compare(a, b) }
        cachedGenres = sorted
        if (sorted.isNotEmpty()) {
            val arr = JSONArray()
            sorted.forEach { arr.put(it) }
            prefs.edit().putString(KEY_GENRES_CACHE, arr.toString()).apply()
        }
        return sorted
    }

    fun FetchRandomMovie(): MovieItemDto? {
        val db = GetDb()
        val sql = """
            SELECT $FULL_COLUMNS
            FROM movies
            WHERE primary_iframe_src IS NOT NULL AND primary_iframe_src != ''
            ORDER BY RANDOM()
            LIMIT 1
        """.trimIndent()
        return db.rawQuery(sql, null).use { cursor ->
            if (cursor.moveToFirst()) ReadMovieRow(cursor, includeSources = true) else null
        }
    }

    fun SearchMovies(q: String, limit: Int = 12): List<MovieItemDto> {
        val clean = q.trim()
        if (clean.isEmpty()) return emptyList()
        val normQ = NormalizeSearch(clean)
        if (normQ.isEmpty()) return emptyList()
        val tokens = normQ.split(' ').filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return emptyList()

        val db = GetDb()
        val safeLimit = limit.coerceIn(1, 30)
        val whereClauses = tokens.joinToString(" AND ") { "search_text LIKE ? ESCAPE '\\'" }
        val params = tokens.map { "%${EscapeLike(it)}%" }.toTypedArray()

        val sql = """
            SELECT $LITE_COLUMNS
            FROM movies
            WHERE $whereClauses
            ORDER BY imdb_score DESC, year DESC
            LIMIT 80
        """.trimIndent()
        val candidates = db.rawQuery(sql, params).use { cursor ->
            ReadMovies(cursor, includeSources = false)
        }
        return candidates
            .sortedByDescending { CalculateSearchScore(it, normQ) }
            .take(safeLimit)
    }

    fun FetchMovieDetail(idOrSlug: String): MovieItemDto? {
        val clean = idOrSlug.trim()
        if (clean.isEmpty()) return null
        val db = GetDb()
        val numericId = clean.toIntOrNull()
        if (numericId != null && numericId.toString() == clean) {
            db.rawQuery("SELECT $FULL_COLUMNS FROM movies WHERE id = ? LIMIT 1", arrayOf(numericId.toString())).use { cursor ->
                if (cursor.moveToFirst()) return ReadMovieRow(cursor, includeSources = true)
            }
        }
        db.rawQuery("SELECT $FULL_COLUMNS FROM movies WHERE slug = ? LIMIT 1", arrayOf(clean)).use { cursor ->
            if (cursor.moveToFirst()) return ReadMovieRow(cursor, includeSources = true)
        }
        return null
    }

    fun FindMovieForRefresh(
        movieId: Int,
        slug: String,
        failedUrl: String,
    ): MovieRefreshTarget? {
        val db = GetDb()
        val cols = "id, slug, title, original_title, source_url, primary_iframe_src"
        if (movieId > 0) {
            db.rawQuery("SELECT $cols FROM movies WHERE id = ? LIMIT 1", arrayOf(movieId.toString())).use { cursor ->
                if (cursor.moveToFirst()) return ReadRefreshTarget(cursor)
            }
        }
        if (slug.isNotBlank()) {
            db.rawQuery("SELECT $cols FROM movies WHERE slug = ? LIMIT 1", arrayOf(slug)).use { cursor ->
                if (cursor.moveToFirst()) return ReadRefreshTarget(cursor)
            }
        }
        if (failedUrl.isNotBlank()) {
            val altUrl = failedUrl.replace(Regex("^https?://rapidvid\\.org", RegexOption.IGNORE_CASE), "https://rapidvid.net")
            db.rawQuery(
                "SELECT $cols FROM movies WHERE primary_iframe_src = ? OR primary_iframe_src = ? OR video_sources LIKE ? OR video_sources LIKE ? LIMIT 1",
                arrayOf(failedUrl, altUrl, "%$failedUrl%", "%$altUrl%"),
            ).use { cursor ->
                if (cursor.moveToFirst()) return ReadRefreshTarget(cursor)
            }
        }
        return null
    }

    fun UpdateMovieSources(
        movieId: Int,
        primaryUrl: String,
        videoSourcesJson: String,
        sourcePageUrl: String,
    ) {
        if (movieId <= 0) return
        synchronized(lock) {
            val db = GetDb()
            val values = ContentValues().apply {
                put("primary_iframe_src", primaryUrl)
                put("video_sources", videoSourcesJson)
                put("source_url", sourcePageUrl)
                put("updated_at", System.currentTimeMillis())
            }
            db.update("movies", values, "id = ?", arrayOf(movieId.toString()))
        }
    }

    private fun ReadRefreshTarget(cursor: Cursor): MovieRefreshTarget =
        MovieRefreshTarget(
            id = cursor.getInt(0),
            slug = cursor.optText(1),
            title = cursor.optText(2),
            originalTitle = cursor.optText(3),
            sourceUrl = cursor.optText(4),
            primaryIframeSrc = cursor.optText(5),
        )

    private fun ReadMovies(cursor: Cursor, includeSources: Boolean): List<MovieItemDto> {
        val result = ArrayList<MovieItemDto>(cursor.count.coerceAtLeast(0))
        while (cursor.moveToNext()) {
            result.add(ReadMovieRow(cursor, includeSources))
        }
        return result
    }

    private fun ReadMovieRow(cursor: Cursor, includeSources: Boolean): MovieItemDto {
        val cover = cursor.optText(13)
        val durationMin = cursor.getInt(6).coerceAtLeast(0)
        val durationText = cursor.optText(5).ifEmpty {
            if (durationMin > 0) "$durationMin dk" else ""
        }
        val primaryIframe = if (includeSources) cursor.optText(14) else ""
        val sources = if (includeSources) ParseVideoSourcesJson(cursor.optText(15)) else emptyList()

        return MovieItemDto(
            id = cursor.getInt(0),
            slug = cursor.optText(1),
            title = cursor.optText(2),
            originalTitle = cursor.optText(3),
            year = cursor.getInt(4),
            imdbScore = cursor.getDouble(12).takeIf { !it.isNaN() && !it.isInfinite() } ?: 0.0,
            durationText = durationText,
            durationMinutes = durationMin,
            description = cursor.optText(7),
            director = cursor.optText(8),
            actors = ParseStringListJson(cursor.optText(9)),
            genres = ParseStringListJson(cursor.optText(10)),
            languages = ParseStringListJson(cursor.optText(11)),
            qualities = ParseStringListJson(cursor.optText(16.takeIf { includeSources } ?: 14)),
            coverImage = cover,
            backdropImage = cover,
            primaryIframeSrc = primaryIframe,
            sources = sources,
        )
    }

    private fun Cursor.optText(index: Int): String =
        if (isNull(index)) "" else (getString(index)?.trim().orEmpty())

    private fun EscapeLike(input: String): String =
        input.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")

    private fun NormalizeSearch(str: String): String =
        str
            .lowercase(TR_LOCALE)
            .replace('İ', 'i')
            .replace('I', 'i')
            .replace('ı', 'i')
            .replace("i\u0307", "i")
            .replace('ğ', 'g')
            .replace('ü', 'u')
            .replace('ş', 's')
            .replace('ö', 'o')
            .replace('ç', 'c')
            .replace(NON_ALNUM_REGEX, " ")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()

    private fun CalculateSearchScore(movie: MovieItemDto, normQ: String): Double {
        val normTitle = NormalizeSearch(movie.title)
        val normOrig = NormalizeSearch(movie.originalTitle)
        var score = 0.0
        when {
            normTitle == normQ || normOrig == normQ -> score += 2000.0
            normTitle.startsWith(normQ) || normOrig.startsWith(normQ) -> score += 1000.0
            normTitle.contains(" $normQ") || normOrig.contains(" $normQ") -> score += 500.0
            normTitle.contains(normQ) || normOrig.contains(normQ) -> score += 250.0
        }
        val noSpaceQ = normQ.replace(" ", "")
        if (normTitle.replace(" ", "") == noSpaceQ || normOrig.replace(" ", "") == noSpaceQ) {
            score += 300.0
        }
        score += movie.imdbScore * 10.0
        return score
    }

    private fun ParseStringListJson(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            val list = ArrayList<String>(arr.length())
            for (i in 0 until arr.length()) {
                val item = arr.optString(i, "").trim()
                if (item.isNotEmpty() && !item.equals("null", ignoreCase = true)) {
                    list.add(item)
                }
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun ParseVideoSourcesJson(raw: String): List<VideoSourceOption> {
        if (raw.isBlank()) return emptyList()
        val parsed = try {
            val trimmed = raw.trim()
            if (trimmed.startsWith("[")) JSONArray(trimmed) else JSONObject(trimmed)
        } catch (_: Exception) {
            return emptyList()
        }
        val result = ArrayList<VideoSourceOption>()
        val seen = HashSet<String>()

        fun addOption(id: String, label: String, url: String, isMulti: Boolean) {
            val clean = url.trim()
            if (clean.isEmpty() || clean.equals("null", ignoreCase = true)) return
            if (!seen.add(clean)) return
            val isRaw = if (isMulti) true else IsRawHttpUrl(clean)
            result.add(
                VideoSourceOption(
                    id = id,
                    label = label.ifBlank { "Kaynak ${result.size + 1}" },
                    tokenOrUrl = clean,
                    isRawUrl = isRaw,
                    isMultiPart = isMulti,
                ),
            )
        }

        fun parsePartMap(groupKey: String, mapObj: JSONObject, isMulti: Boolean) {
            val groupLabel = FormatSourceLabel(groupKey)
            val keys = mapObj.keys()
            while (keys.hasNext()) {
                val partKey = keys.next()
                val rawVal = mapObj.optString(partKey, "").trim()
                if (rawVal.isEmpty() || rawVal.equals("null", ignoreCase = true)) continue
                val partLabel = FormatSourceLabel(partKey)
                val label = when {
                    groupLabel.isNotEmpty() && partLabel.isNotEmpty() -> "$groupLabel - $partLabel"
                    groupLabel.isNotEmpty() -> groupLabel
                    partLabel.isNotEmpty() -> partLabel
                    else -> "Kaynak ${result.size + 1}"
                }
                val prefix = if (groupKey.isNotEmpty()) "${groupKey}_" else ""
                val kind = if (isMulti) "multi_" else "single_"
                addOption("$prefix$kind$partKey", label, rawVal, isMulti)
            }
        }

        when (parsed) {
            is JSONObject -> {
                parsed.optJSONObject("single_parts")?.let { parsePartMap("", it, false) }
                parsed.optJSONObject("multi_parts")?.let { parsePartMap("", it, true) }
                val keys = parsed.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    if (key == "single_parts" || key == "multi_parts") continue
                    val entry = parsed.opt(key) ?: continue
                    if (entry === JSONObject.NULL) continue
                    when (entry) {
                        is JSONObject -> {
                            val single = entry.optJSONObject("single_parts")
                            val multi = entry.optJSONObject("multi_parts")
                            if (single != null) parsePartMap(key, single, false)
                            if (multi != null) parsePartMap(key, multi, true)
                            if (single == null && multi == null) {
                                val src = listOf("src", "part_1", "tokenOrUrl", "url", "file")
                                    .firstNotNullOfOrNull { k -> entry.optString(k, "").trim().takeIf { it.isNotEmpty() && it != "null" } }
                                if (src != null) {
                                    val label = entry.optString("label", "")
                                        .ifBlank { entry.optString("name", "") }
                                        .ifBlank { FormatSourceLabel(key) }
                                    addOption(key, label, src, entry.optBoolean("isMultiPart", false))
                                }
                            }
                        }
                        is String -> addOption(key, FormatSourceLabel(key), entry, false)
                    }
                }
            }
            is JSONArray -> {
                for (i in 0 until parsed.length()) {
                    val entry = parsed.opt(i) ?: continue
                    when (entry) {
                        is JSONObject -> {
                            val src = listOf("src", "part_1", "tokenOrUrl", "url", "file")
                                .firstNotNullOfOrNull { k -> entry.optString(k, "").trim().takeIf { it.isNotEmpty() && it != "null" } }
                                ?: continue
                            val id = entry.optString("id", "").ifBlank { "source_$i" }
                            val label = entry.optString("label", "")
                                .ifBlank { entry.optString("name", "") }
                                .ifBlank { "Kaynak ${i + 1}" }
                            val isMulti = entry.optBoolean("isMultiPart", entry.optBoolean("is_multi_part", false))
                            addOption(id, label, src, isMulti)
                        }
                        is String -> addOption("source_$i", "Kaynak ${i + 1}", entry, false)
                    }
                }
            }
        }
        return result
    }

    private fun IsRawHttpUrl(value: String): Boolean =
        value.startsWith("http://", ignoreCase = true) ||
            value.startsWith("https://", ignoreCase = true) ||
            value.startsWith("//")

    private fun FormatSourceLabel(rawKey: String): String {
        val clean = rawKey.trim()
        if (clean.isEmpty()) return ""
        return clean
            .replace('_', ' ')
            .replace('-', ' ')
            .split(MULTI_SPACE_REGEX)
            .filter { it.isNotEmpty() }
            .joinToString(" ") { word ->
                word.lowercase(TR_LOCALE).replaceFirstChar { ch ->
                    if (ch.isLowerCase()) ch.titlecase(TR_LOCALE) else ch.toString()
                }
            }
    }

    companion object {
        private const val DB_FILE_NAME = "movies.db"
        private const val META_PREFS_NAME = "local_movies_db_meta"
        private const val KEY_DB_VERSION = "asset_db_version"
        private const val KEY_DB_ASSET_SIZE = "asset_db_size"
        private const val KEY_GENRES_CACHE = "cached_genres_json"
        private const val DB_ASSET_VERSION = 1

        // Keep column indices 0..13 aligned between LITE_COLUMNS and FULL_COLUMNS
        private const val LITE_COLUMNS =
            "id, slug, title, original_title, year, duration, duration_minutes, " +
                "description, director, actors, genres, languages, imdb_score, raw_cover_image, qualities"
        private const val FULL_COLUMNS =
            "id, slug, title, original_title, year, duration, duration_minutes, " +
                "description, director, actors, genres, languages, imdb_score, raw_cover_image, " +
                "primary_iframe_src, video_sources, qualities"

        private val TR_LOCALE = Locale.forLanguageTag("tr-TR")
        private val NON_ALNUM_REGEX = Regex("[^a-z0-9\\s]")
        private val MULTI_SPACE_REGEX = Regex("\\s+")
    }
}
