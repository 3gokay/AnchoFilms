package tr.rascal.films.Features.Player

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import tr.rascal.films.Core.Network.MovieItemDto
import tr.rascal.films.Core.Network.VideoSourceOption
import tr.rascal.films.Core.Network.WatchProgressDto
import tr.rascal.films.Core.Storage.LocalMovieDatabase
import tr.rascal.films.Core.Storage.LocalPreferences
import tr.rascal.films.Core.Stream.LocalLinkRefresher
import tr.rascal.films.Core.Stream.LocalStreamExtractor
import tr.rascal.films.Core.Stream.LocalStreamProxyServer

@Immutable
data class ResolvedSubtitle(
    val label: String,
    val url: String,
    val language: String = "und",
    val isDefault: Boolean = false,
)

@Immutable
data class TrackOption(
    val id: String,
    val label: String,
    val subLabel: String = "",
    val groupIndex: Int = -1,
    val trackIndex: Int = -1,
    val isSelected: Boolean = false,
)

@Immutable
data class PlayerUiState(
    val loading: Boolean = true,
    val statusMessage: String = "Yayın hazırlanıyor...",
    val error: String? = null,
    val movie: MovieItemDto? = null,
    val activeSourceIndex: Int = 0,
    val activePlaybackUrl: String = "",
    val subtitleConfigs: List<ResolvedSubtitle> = emptyList(),
    val fallbackCandidates: List<String> = emptyList(),
    val usingOnDeviceProxy: Boolean = true,
    val proxyModeLabel: String = "Telefon Proxy",
    val playbackSpeed: Float = 1.0f,
    val subtitleScale: Float = 1.0f,
    val audioTracks: List<TrackOption> = emptyList(),
    val subtitleTracks: List<TrackOption> = emptyList(),
    val videoQualities: List<TrackOption> = emptyList(),
    val selectedAudioId: String? = null,
    val selectedSubtitleId: String? = null,
    val selectedQualityId: String = PlayerViewModel.AUTO_QUALITY_ID,
    val noticeMessage: String? = null,
)

class PlayerViewModel(
    private val movieDb: LocalMovieDatabase,
    private val prefs: LocalPreferences,
    val httpClient: OkHttpClient,
    private val extractor: LocalStreamExtractor,
    private val refresher: LocalLinkRefresher,
    private val proxy: LocalStreamProxyServer,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        PlayerUiState(
            usingOnDeviceProxy = true,
            proxyModeLabel = LABEL_PHONE_PROXY,
            playbackSpeed = prefs.GetPlaybackSpeed(),
            subtitleScale = prefs.GetSubtitleScale(),
        ),
    )
    val UiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private var resolveJob: Job? = null

    fun GetEffectiveSources(movie: MovieItemDto): List<VideoSourceOption> {
        if (movie.sources.isNotEmpty()) {
            return movie.sources
        }
        val rawPrimary = movie.primaryIframeSrc.trim()
        if (rawPrimary.isEmpty()) {
            return emptyList()
        }
        return listOf(
            VideoSourceOption(
                id = "primary",
                label = "Varsayılan",
                tokenOrUrl = rawPrimary,
                isRawUrl = IsRawHttpUrl(rawPrimary),
                isMultiPart = false,
            ),
        )
    }

    fun IsOnDeviceProxyPreferred(): Boolean = true

    fun ResolveAndPlay(
        movie: MovieItemDto,
        sourceIndex: Int = 0,
        @Suppress("UNUSED_PARAMETER") forceApiProxy: Boolean = false,
    ) {
        resolveJob?.cancel()
        val effectiveSources = GetEffectiveSources(movie)
        val safeIndex = if (effectiveSources.isNotEmpty()) {
            sourceIndex.coerceIn(0, effectiveSources.lastIndex)
        } else {
            0
        }

        _uiState.update {
            it.copy(
                loading = true,
                statusMessage = "",
                error = null,
                movie = movie,
                activeSourceIndex = safeIndex,
                activePlaybackUrl = "",
                subtitleConfigs = emptyList(),
                fallbackCandidates = emptyList(),
                audioTracks = emptyList(),
                subtitleTracks = emptyList(),
                videoQualities = listOf(DefaultAutoQualityOption(selected = true)),
                selectedAudioId = null,
                selectedSubtitleId = null,
                selectedQualityId = AUTO_QUALITY_ID,
                noticeMessage = null,
            )
        }

        if (effectiveSources.isEmpty()) {
            _uiState.update {
                it.copy(
                    loading = false,
                    error = "Bu film için oynatılabilir kaynak bulunamadı.",
                )
            }
            return
        }

        val source = effectiveSources[safeIndex]

        resolveJob = viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    runCatching { proxy.Start() }
                }

                if (!source.isRawUrl) {
                    if (!TryAutoRefreshAndPlay(source)) {
                        _uiState.update {
                            it.copy(
                                loading = false,
                                error = "Bu kayıt doğrudan oynatılabilir bir kaynak URL'si içermiyor.",
                            )
                        }
                    }
                    return@launch
                }

                ResolveRawSource(source)
            } catch (ce: CancellationException) {
                throw ce
            } catch (ex: Exception) {
                _uiState.update {
                    it.copy(
                        loading = false,
                        error = ex.message?.takeIf { msg -> msg.isNotBlank() }
                            ?: "Yayın başlatılırken beklenmeyen bir hata oluştu.",
                    )
                }
            }
        }
    }

    private suspend fun ResolveRawSource(source: VideoSourceOption) {
        _uiState.update {
            it.copy(
                statusMessage = "",
                usingOnDeviceProxy = true,
                proxyModeLabel = LABEL_PHONE_PROXY,
            )
        }

        val result = extractor.Extract(source.tokenOrUrl)
        result.fold(
            onSuccess = { extracted ->
                val masterUrl = extracted.masterUrl.trim()
                if (masterUrl.isEmpty()) {
                    if (!TryAutoRefreshAndPlay(source)) {
                        _uiState.update {
                            it.copy(
                                loading = false,
                                error = "Yayın bağlantısı elde edilemedi.",
                            )
                        }
                    }
                    return
                }

                val playbackUrl = proxy.BuildManifestUrl(masterUrl, extracted.embedOrigin)
                val fallbacks = ArrayList<String>()
                val rawFallback = extracted.fallbackMasterUrl.trim()
                if (rawFallback.isNotEmpty() && rawFallback != masterUrl) {
                    fallbacks.add(proxy.BuildManifestUrl(rawFallback, extracted.embedOrigin))
                }

                val subtitles = extracted.tracks.mapNotNull { track ->
                    val cleanFile = track.file.trim()
                    if (cleanFile.isEmpty()) return@mapNotNull null
                    val label = track.label.ifBlank { "Altyazı" }
                    ResolvedSubtitle(
                        label = label,
                        url = proxy.BuildSubtitleUrl(cleanFile, extracted.embedOrigin),
                        language = InferSubtitleLanguage(label),
                        isDefault = track.isDefault,
                    )
                }

                _uiState.update {
                    it.copy(
                        loading = false,
                        error = null,
                        activePlaybackUrl = playbackUrl,
                        subtitleConfigs = subtitles,
                        fallbackCandidates = fallbacks,
                        usingOnDeviceProxy = true,
                        proxyModeLabel = LABEL_PHONE_PROXY,
                        statusMessage = "",
                    )
                }
            },
            onFailure = { ex ->
                if (!TryAutoRefreshAndPlay(source)) {
                    val movie = _uiState.value.movie
                    if (movie != null) {
                        val allSources = GetEffectiveSources(movie)
                        val nextIdx = _uiState.value.activeSourceIndex + 1
                        if (nextIdx < allSources.size) {
                            ResolveAndPlay(movie = movie, sourceIndex = nextIdx)
                            return@fold
                        }
                    }
                    val rawMsg = ex.message?.takeIf { msg -> msg.isNotBlank() } ?: ""
                    val friendly = when {
                        rawMsg.contains("404") || rawMsg.contains("silin", ignoreCase = true) ->
                            "Bu film kaynak sunucuda silinmiş (404)."
                        rawMsg.contains("youtube", ignoreCase = true) ->
                            "Bu kayıt yalnızca YouTube fragman bağlantısı içeriyor."
                        rawMsg.isNotBlank() -> rawMsg
                        else -> "Kaynak çözümlenemedi."
                    }
                    _uiState.update {
                        it.copy(
                            loading = false,
                            error = friendly,
                        )
                    }
                }
            },
        )
    }

    private suspend fun TryAutoRefreshAndPlay(source: VideoSourceOption): Boolean {
        val movie = _uiState.value.movie ?: return false
        val refreshed = refresher.TryAutoRefresh(
            movieId = movie.id,
            slug = movie.slug,
            failedUrl = source.tokenOrUrl,
        ).getOrNull() ?: return false

        val masterUrl = refreshed.masterUrl.trim()
        if (masterUrl.isEmpty()) return false

        val updatedMovie = withContext(Dispatchers.IO) {
            runCatching { movieDb.FetchMovieDetail(movie.id.toString()) }.getOrNull()
        } ?: movie
        val playbackUrl = proxy.BuildManifestUrl(masterUrl, refreshed.embedOrigin)
        val fallbacks = ArrayList<String>()
        val rawFallback = refreshed.fallbackMasterUrl.trim()
        if (rawFallback.isNotEmpty() && rawFallback != masterUrl) {
            fallbacks.add(proxy.BuildManifestUrl(rawFallback, refreshed.embedOrigin))
        }
        val subtitles = refreshed.tracks.mapNotNull { track ->
            val cleanFile = track.file.trim()
            if (cleanFile.isEmpty()) return@mapNotNull null
            val label = track.label.ifBlank { "Altyazı" }
            ResolvedSubtitle(
                label = label,
                url = proxy.BuildSubtitleUrl(cleanFile, refreshed.embedOrigin),
                language = InferSubtitleLanguage(label),
                isDefault = track.isDefault,
            )
        }

        _uiState.update {
            it.copy(
                loading = false,
                error = null,
                movie = updatedMovie,
                activePlaybackUrl = playbackUrl,
                subtitleConfigs = subtitles,
                fallbackCandidates = fallbacks,
                usingOnDeviceProxy = true,
                proxyModeLabel = LABEL_PHONE_PROXY,
                statusMessage = "",
                noticeMessage = "Link otomatik yenilendi",
            )
        }
        return true
    }

    fun TryNextFallback(): Boolean {
        val current = _uiState.value
        val candidates = current.fallbackCandidates
        if (candidates.isNotEmpty()) {
            val nextUrl = candidates.first()
            val remaining = candidates.drop(1)

            _uiState.update {
                it.copy(
                    loading = false,
                    error = null,
                    activePlaybackUrl = nextUrl,
                    fallbackCandidates = remaining,
                    usingOnDeviceProxy = true,
                    proxyModeLabel = LABEL_PHONE_PROXY,
                    statusMessage = "",
                    noticeMessage = null,
                )
            }
            return true
        }

        // If subtitles caused an unexpected error, retry playback cleanly without side-loaded subtitles
        if (current.subtitleConfigs.isNotEmpty() && current.activePlaybackUrl.isNotBlank()) {
            _uiState.update {
                it.copy(
                    loading = false,
                    error = null,
                    subtitleConfigs = emptyList(),
                    noticeMessage = null,
                )
            }
            return true
        }

        // Try the next video source if the movie provides multiple sources
        val movie = current.movie
        if (movie != null) {
            val allSources = GetEffectiveSources(movie)
            val nextIdx = current.activeSourceIndex + 1
            if (nextIdx < allSources.size) {
                _uiState.update { it.copy(noticeMessage = null) }
                ResolveAndPlay(movie = movie, sourceIndex = nextIdx)
                return true
            }
        }
        return false
    }

    fun SwitchProxyMode(@Suppress("UNUSED_PARAMETER") useOnDeviceProxy: Boolean) {
        val movie = _uiState.value.movie ?: return
        ResolveAndPlay(movie = movie, sourceIndex = _uiState.value.activeSourceIndex)
    }

    fun SetPlaybackSpeed(speed: Float) {
        val safeSpeed = speed.coerceIn(0.5f, 2.0f)
        prefs.SetPlaybackSpeed(safeSpeed)
        _uiState.update { it.copy(playbackSpeed = safeSpeed) }
    }

    fun SetSubtitleScale(scale: Float) {
        val safeScale = scale.coerceIn(0.8f, 1.5f)
        prefs.SetSubtitleScale(safeScale)
        _uiState.update { it.copy(subtitleScale = safeScale) }
    }

    fun UpdateTracks(
        videoQualities: List<TrackOption>,
        audioTracks: List<TrackOption>,
        subtitleTracks: List<TrackOption>,
        selectedQualityId: String,
        selectedAudioId: String?,
        selectedSubtitleId: String?,
    ) {
        _uiState.update {
            it.copy(
                videoQualities = videoQualities,
                audioTracks = audioTracks,
                subtitleTracks = subtitleTracks,
                selectedQualityId = selectedQualityId,
                selectedAudioId = selectedAudioId,
                selectedSubtitleId = selectedSubtitleId,
            )
        }
    }

    fun SetError(message: String) {
        _uiState.update {
            it.copy(
                loading = false,
                error = message.ifBlank { "Video oynatılamadı." },
            )
        }
    }

    fun ClearNotice() {
        _uiState.update { it.copy(noticeMessage = null) }
    }

    fun SaveProgress(
        movie: MovieItemDto,
        positionMs: Long,
        durationMs: Long,
    ) {
        if (movie.id <= 0 || durationMs <= 0L || positionMs < 0L) return
        val timeSec = (positionMs / 1000.0).coerceAtLeast(0.0)
        val durationSec = (durationMs / 1000.0).coerceAtLeast(0.0)
        val percent = ((timeSec / durationSec) * 100.0).toInt().coerceIn(0, 100)

        val progress = WatchProgressDto(
            movieId = movie.id,
            timeSec = timeSec,
            durationSec = durationSec,
            percent = percent,
            updatedAt = System.currentTimeMillis(),
            title = movie.title,
            slug = movie.slug,
            coverImage = movie.coverImage,
            year = movie.year,
            genre = movie.genres.firstOrNull().orEmpty(),
            durationMinutes = movie.durationMinutes,
        )
        prefs.SaveWatchProgress(progress)
    }

    override fun onCleared() {
        resolveJob?.cancel()
        super.onCleared()
    }

    private fun IsRawHttpUrl(value: String): Boolean =
        value.startsWith("http://", ignoreCase = true) ||
            value.startsWith("https://", ignoreCase = true) ||
            value.startsWith("//")

    private fun InferSubtitleLanguage(label: String): String {
        val lower = label.lowercase(Locale.forLanguageTag("tr-TR"))
        return when {
            lower.contains("türk") || lower.contains("turk") || lower == "tr" ||
                lower.startsWith("tr ") || lower.startsWith("tr-") || lower.contains("(tr)") -> "tr"
            lower.contains("ingiliz") || lower.contains("english") || lower == "en" ||
                lower.startsWith("en ") || lower.startsWith("en-") || lower.contains("(en)") -> "en"
            lower.contains("alman") || lower.contains("deutsch") || lower.contains("german") -> "de"
            lower.contains("frans") || lower.contains("french") -> "fr"
            lower.contains("ispan") || lower.contains("spanish") -> "es"
            else -> "und"
        }
    }

    companion object {
        const val AUTO_QUALITY_ID = "auto"
        const val LABEL_PHONE_PROXY = "Telefon Proxy"

        fun DefaultAutoQualityOption(selected: Boolean = true): TrackOption = TrackOption(
            id = AUTO_QUALITY_ID,
            label = "Otomatik",
            subLabel = "En iyi kalite",
            isSelected = selected,
        )
    }
}
