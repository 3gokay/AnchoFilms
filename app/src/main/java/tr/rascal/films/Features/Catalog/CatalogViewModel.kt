package tr.rascal.films.Features.Catalog

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tr.rascal.films.Core.Network.MovieItemDto
import tr.rascal.films.Core.Network.WatchProgressDto
import tr.rascal.films.Core.Storage.LocalMovieDatabase
import tr.rascal.films.Core.Storage.LocalPreferences

@Immutable
data class CatalogUiState(
    val heroList: List<MovieItemDto> = emptyList(),
    val movies: List<MovieItemDto> = emptyList(),
    val page: Int = 1,
    val totalPages: Int = 1,
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val genres: List<String> = emptyList(),
    val selectedGenre: String = "all",
    val quickFilter: String = "all",
    val selectedSort: String = "latest",
    val continueWatching: List<WatchProgressDto> = emptyList(),
    val bookmarkIds: Set<Int> = emptySet(),
    val bookmarkedMovies: List<MovieItemDto> = emptyList(),
    val bookmarksLoading: Boolean = false,
    val searchQuery: String = "",
    val searchResults: List<MovieItemDto> = emptyList(),
    val recentSearches: List<String> = emptyList(),
    val searchLoading: Boolean = false,
    val randomLoading: Boolean = false,
    val error: String = "",
)

class CatalogViewModel(
    val movieDb: LocalMovieDatabase,
    val prefs: LocalPreferences,
) : ViewModel() {

    fun ResolveMediaUrl(path: String): String {
        val clean = path.trim()
        return when {
            clean.isEmpty() -> ""
            clean.startsWith("//") -> "https:$clean"
            else -> clean
        }
    }

    private val _uiState = MutableStateFlow(
        CatalogUiState(
            bookmarkIds = prefs.GetBookmarkIds(),
            recentSearches = prefs.GetRecentSearches(),
            continueWatching = FilterContinueWatching(prefs.GetWatchHistory()),
        )
    )
    val UiState: StateFlow<CatalogUiState> = _uiState.asStateFlow()

    private val movieCache = LinkedHashMap<Int, MovieItemDto>()
    private var rawCatalogMovies: List<MovieItemDto> = emptyList()
    private var searchJob: Job? = null
    private var loadMoviesJob: Job? = null
    private var bookmarkResolveJob: Job? = null
    private var initialized: Boolean = false

    fun LoadInitial() {
        if (initialized && _uiState.value.movies.isNotEmpty()) {
            RefreshWatchHistory()
            return
        }
        initialized = true
        _uiState.update {
            it.copy(
                loading = true,
                error = "",
                bookmarkIds = prefs.GetBookmarkIds(),
                recentSearches = prefs.GetRecentSearches(),
                continueWatching = FilterContinueWatching(prefs.GetWatchHistory()),
            )
        }

        viewModelScope.launch {
            coroutineScope {
                val heroDeferred = async(Dispatchers.IO) { runCatching { movieDb.FetchHero(count = 6) } }
                val genresDeferred = async(Dispatchers.IO) { runCatching { movieDb.FetchGenres() } }
                val moviesDeferred = async(Dispatchers.IO) {
                    runCatching {
                        movieDb.FetchMovies(
                            page = 1,
                            limit = PAGE_LIMIT,
                            genre = NormalizeGenreParam(_uiState.value.selectedGenre),
                            sort = _uiState.value.selectedSort,
                            minImdb = MinImdbForFilter(_uiState.value.quickFilter),
                        )
                    }
                }

                val heroResult = heroDeferred.await()
                val genresResult = genresDeferred.await()
                val moviesResult = moviesDeferred.await()

                val heroItems = heroResult.getOrDefault(emptyList())
                heroItems.forEach(::CacheMovieInternal)

                val genresList = genresResult.getOrDefault(emptyList())
                val firstError = moviesResult.exceptionOrNull()?.message
                    ?: heroResult.exceptionOrNull()?.message
                    ?: ""

                moviesResult.onSuccess { pageDto ->
                    pageDto.items.forEach(::CacheMovieInternal)
                    rawCatalogMovies = pageDto.items
                    val filtered = ApplyQuickFilter(rawCatalogMovies, _uiState.value.quickFilter)
                    _uiState.update { state ->
                        state.copy(
                            heroList = heroItems.ifEmpty { pageDto.items.take(6) },
                            genres = genresList,
                            movies = filtered,
                            page = pageDto.page,
                            totalPages = pageDto.totalPages,
                            loading = false,
                            error = "",
                        )
                    }
                }.onFailure {
                    _uiState.update { state ->
                        state.copy(
                            heroList = heroItems,
                            genres = genresList,
                            loading = false,
                            error = firstError.ifBlank { "İçerikler yüklenemedi" },
                        )
                    }
                }
            }

            RebuildBookmarkedMoviesFromCache()
        }
    }

    fun LoadMovies(reset: Boolean = true) {
        val current = _uiState.value
        val targetPage = if (reset) 1 else (current.page + 1)
        if (!reset && (current.loadingMore || current.loading || current.page >= current.totalPages)) {
            return
        }

        if (reset) {
            loadMoviesJob?.cancel()
        }

        loadMoviesJob = viewModelScope.launch {
            _uiState.update {
                if (reset) {
                    it.copy(loading = true, loadingMore = false, error = "")
                } else {
                    it.copy(loadingMore = true, error = "")
                }
            }

            val result = withContext(Dispatchers.IO) {
                runCatching {
                    movieDb.FetchMovies(
                        page = targetPage,
                        limit = PAGE_LIMIT,
                        genre = NormalizeGenreParam(_uiState.value.selectedGenre),
                        sort = _uiState.value.selectedSort,
                        minImdb = MinImdbForFilter(_uiState.value.quickFilter),
                    )
                }
            }

            result.onSuccess { pageDto ->
                pageDto.items.forEach(::CacheMovieInternal)
                rawCatalogMovies = if (reset) {
                    pageDto.items
                } else {
                    val existingIds = rawCatalogMovies.mapTo(HashSet()) { it.id }
                    rawCatalogMovies + pageDto.items.filter { it.id !in existingIds }
                }
                val filtered = ApplyQuickFilter(rawCatalogMovies, _uiState.value.quickFilter)
                _uiState.update { state ->
                    state.copy(
                        movies = filtered,
                        page = pageDto.page,
                        totalPages = pageDto.totalPages,
                        loading = false,
                        loadingMore = false,
                        error = "",
                    )
                }
            }.onFailure { throwable ->
                _uiState.update { state ->
                    state.copy(
                        loading = false,
                        loadingMore = false,
                        error = throwable.message ?: "Filmler yüklenemedi",
                    )
                }
            }
        }
    }

    fun LoadMore() {
        LoadMovies(reset = false)
    }

    fun SetQuickFilter(key: String) {
        val normalized = key.trim().lowercase().ifEmpty { "all" }
        val previous = _uiState.value.quickFilter
        if (normalized == previous) return

        val needsReload = MinImdbForFilter(normalized) != MinImdbForFilter(previous)
        _uiState.update { state ->
            state.copy(
                quickFilter = normalized,
                movies = if (needsReload) state.movies else ApplyQuickFilter(rawCatalogMovies, normalized),
            )
        }
        if (needsReload) {
            LoadMovies(reset = true)
        }
    }

    fun SetGenre(genre: String) {
        val normalized = genre.trim().ifEmpty { "all" }
        if (normalized == _uiState.value.selectedGenre) return
        _uiState.update { it.copy(selectedGenre = normalized) }
        LoadMovies(reset = true)
    }

    fun SetSort(sort: String) {
        val normalized = sort.trim().ifEmpty { "latest" }
        if (normalized == _uiState.value.selectedSort) return
        _uiState.update { it.copy(selectedSort = normalized) }
        LoadMovies(reset = true)
    }

    fun ClearError() {
        _uiState.update { it.copy(error = "") }
    }

    fun OnSearchChange(q: String) {
        searchJob?.cancel()
        _uiState.update { it.copy(searchQuery = q) }

        val clean = q.trim()
        if (clean.isEmpty()) {
            _uiState.update { it.copy(searchResults = emptyList(), searchLoading = false) }
            return
        }

        searchJob = viewModelScope.launch {
            delay(SEARCH_DEBOUNCE_MS)
            ExecuteSearch(query = clean, saveRecent = false)
        }
    }

    fun RunSearch(q: String) {
        searchJob?.cancel()
        val clean = q.trim()
        _uiState.update { it.copy(searchQuery = q) }
        if (clean.isEmpty()) {
            _uiState.update { it.copy(searchResults = emptyList(), searchLoading = false) }
            return
        }
        prefs.AddRecentSearch(clean)
        _uiState.update { it.copy(recentSearches = prefs.GetRecentSearches()) }
        searchJob = viewModelScope.launch {
            ExecuteSearch(query = clean, saveRecent = false)
        }
    }

    fun ClearRecentSearches() {
        prefs.ClearRecentSearches()
        _uiState.update { it.copy(recentSearches = emptyList()) }
    }

    fun RecordRecentSearch(q: String) {
        val clean = q.trim()
        if (clean.isEmpty()) return
        prefs.AddRecentSearch(clean)
        _uiState.update { it.copy(recentSearches = prefs.GetRecentSearches()) }
    }

    fun ToggleBookmark(movie: MovieItemDto) {
        if (movie.id <= 0) return
        CacheMovieInternal(movie)
        prefs.ToggleLocalBookmark(movie.id)
        val updatedIds = prefs.GetBookmarkIds()
        _uiState.update { state ->
            state.copy(
                bookmarkIds = updatedIds,
                bookmarkedMovies = BuildBookmarkedList(updatedIds),
            )
        }
    }

    fun ResolveBookmarkedMovies() {
        bookmarkResolveJob?.cancel()
        bookmarkResolveJob = viewModelScope.launch {
            val currentIds = prefs.GetBookmarkIds()
            _uiState.update { state ->
                state.copy(
                    bookmarkIds = currentIds,
                    bookmarkedMovies = BuildBookmarkedList(currentIds),
                    bookmarksLoading = currentIds.isNotEmpty(),
                )
            }

            val missingIds = currentIds.filter { !movieCache.containsKey(it) }
            if (missingIds.isNotEmpty()) {
                withContext(Dispatchers.IO) {
                    for (id in missingIds) {
                        runCatching { movieDb.FetchMovieDetail(id.toString()) }
                            .getOrNull()
                            ?.let(::CacheMovieInternal)
                    }
                }
            }

            val latestIds = prefs.GetBookmarkIds()
            _uiState.update { state ->
                state.copy(
                    bookmarkIds = latestIds,
                    bookmarkedMovies = BuildBookmarkedList(latestIds),
                    bookmarksLoading = false,
                )
            }
        }
    }

    fun RefreshWatchHistory() {
        val localHistory = prefs.GetWatchHistory()
        _uiState.update {
            it.copy(
                continueWatching = FilterContinueWatching(localHistory),
                bookmarkIds = prefs.GetBookmarkIds(),
                recentSearches = prefs.GetRecentSearches(),
            )
        }
    }

    fun RemoveWatchHistory(movieId: Int) {
        if (movieId <= 0) return
        prefs.RemoveWatchProgress(movieId)
        _uiState.update {
            it.copy(continueWatching = FilterContinueWatching(prefs.GetWatchHistory()))
        }
    }

    fun PickRandomMovie(onPicked: (MovieItemDto) -> Unit) {
        if (_uiState.value.randomLoading) return
        viewModelScope.launch {
            _uiState.update { it.copy(randomLoading = true, error = "") }
            withContext(Dispatchers.IO) {
                runCatching { movieDb.FetchRandomMovie() ?: error("Rastgele film bulunamadı") }
            }
                .onSuccess { movie ->
                    CacheMovieInternal(movie)
                    _uiState.update { it.copy(randomLoading = false) }
                    onPicked(movie)
                }
                .onFailure { throwable ->
                    val fallback = _uiState.value.movies.randomOrNull()
                        ?: _uiState.value.heroList.randomOrNull()
                    _uiState.update {
                        it.copy(
                            randomLoading = false,
                            error = if (fallback == null) {
                                throwable.message ?: "Rastgele film alınamadı"
                            } else {
                                ""
                            },
                        )
                    }
                    if (fallback != null) {
                        onPicked(fallback)
                    }
                }
        }
    }

    fun GetMovieFromCache(id: Int): MovieItemDto? = movieCache[id]

    fun CacheMovie(movie: MovieItemDto) {
        CacheMovieInternal(movie)
    }

    fun GetProgressForMovie(movieId: Int): WatchProgressDto? =
        prefs.GetProgressForMovie(movieId)

    fun BuildMovieStubFromProgress(progress: WatchProgressDto): MovieItemDto {
        movieCache[progress.movieId]?.let { return it }
        return MovieItemDto(
            id = progress.movieId,
            slug = progress.slug,
            title = progress.title.ifBlank { "Film" },
            originalTitle = "",
            year = progress.year,
            imdbScore = 0.0,
            durationText = if (progress.durationMinutes > 0) "${progress.durationMinutes} dk" else "",
            durationMinutes = progress.durationMinutes,
            description = "",
            director = "",
            actors = emptyList(),
            genres = if (progress.genre.isNotBlank()) listOf(progress.genre) else emptyList(),
            languages = emptyList(),
            qualities = emptyList(),
            coverImage = progress.coverImage,
            backdropImage = progress.coverImage,
            primaryIframeSrc = "",
            sources = emptyList(),
        )
    }

    private suspend fun ExecuteSearch(query: String, saveRecent: Boolean) {
        _uiState.update { it.copy(searchLoading = true, error = "") }
        withContext(Dispatchers.IO) {
            runCatching { movieDb.SearchMovies(q = query, limit = 24) }
        }
            .onSuccess { results ->
                results.forEach(::CacheMovieInternal)
                if (saveRecent) {
                    prefs.AddRecentSearch(query)
                }
                _uiState.update { state ->
                    state.copy(
                        searchResults = results,
                        recentSearches = prefs.GetRecentSearches(),
                        searchLoading = false,
                    )
                }
            }
            .onFailure { throwable ->
                _uiState.update { state ->
                    state.copy(
                        searchLoading = false,
                        error = throwable.message ?: "Arama başarısız",
                    )
                }
            }
    }

    private fun CacheMovieInternal(movie: MovieItemDto) {
        if (movie.id <= 0) return
        val existing = movieCache[movie.id]
        if (existing == null || movie.sources.isNotEmpty() || existing.description.isBlank()) {
            movieCache[movie.id] = movie
        }
    }

    private fun RebuildBookmarkedMoviesFromCache() {
        val ids = prefs.GetBookmarkIds()
        _uiState.update { state ->
            state.copy(
                bookmarkIds = ids,
                bookmarkedMovies = BuildBookmarkedList(ids),
            )
        }
    }

    private fun BuildBookmarkedList(ids: Set<Int>): List<MovieItemDto> =
        ids.mapNotNull { movieCache[it] }

    private fun NormalizeGenreParam(genre: String): String =
        if (genre.equals("all", ignoreCase = true)) "" else genre

    private fun MinImdbForFilter(filterKey: String): Double =
        if (filterKey == "imdb7") 7.0 else 0.0

    private fun FilterContinueWatching(list: List<WatchProgressDto>): List<WatchProgressDto> =
        list.filter { it.percent in 2..95 }.sortedByDescending { it.updatedAt }

    private fun ApplyQuickFilter(source: List<MovieItemDto>, filterKey: String): List<MovieItemDto> {
        return when (filterKey) {
            "dublaj" -> source.filter { movie ->
                movie.languages.any { lang ->
                    lang.contains("dublaj", ignoreCase = true) ||
                        lang.contains("türkçe", ignoreCase = true) ||
                        lang.contains("turkce", ignoreCase = true) ||
                        lang.equals("tr", ignoreCase = true)
                }
            }
            "altyazi" -> source.filter { movie ->
                movie.languages.any { lang ->
                    lang.contains("altyazı", ignoreCase = true) ||
                        lang.contains("altyazi", ignoreCase = true) ||
                        lang.contains("sub", ignoreCase = true)
                }
            }
            "4k" -> source.filter { movie ->
                movie.qualities.any { q ->
                    q.contains("4k", ignoreCase = true) ||
                        q.contains("2160", ignoreCase = true) ||
                        q.contains("uhd", ignoreCase = true)
                }
            }
            "imdb7" -> source.filter { it.imdbScore >= 7.0 }
            else -> source
        }
    }

    override fun onCleared() {
        searchJob?.cancel()
        loadMoviesJob?.cancel()
        bookmarkResolveJob?.cancel()
        super.onCleared()
    }

    companion object {
        private const val PAGE_LIMIT = 24
        private const val SEARCH_DEBOUNCE_MS = 250L
    }
}
