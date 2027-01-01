package tr.rascal.films.Core.Network

import androidx.compose.runtime.Immutable

@Immutable
data class MovieItemDto(
    val id: Int,
    val slug: String,
    val title: String,
    val originalTitle: String,
    val year: Int,
    val imdbScore: Double,
    val durationText: String,
    val durationMinutes: Int,
    val description: String,
    val director: String,
    val actors: List<String>,
    val genres: List<String>,
    val languages: List<String>,
    val qualities: List<String>,
    val coverImage: String,
    val backdropImage: String,
    val primaryIframeSrc: String,
    val sources: List<VideoSourceOption>
)

@Immutable
data class VideoSourceOption(
    val id: String,
    val label: String,
    val tokenOrUrl: String,
    val isRawUrl: Boolean,
    val isMultiPart: Boolean
)

@Immutable
data class MoviePageDto(
    val items: List<MovieItemDto>,
    val page: Int,
    val limit: Int,
    val total: Int,
    val totalPages: Int
)

@Immutable
data class SubtitleTrackDto(
    val label: String,
    val file: String,
    val kind: String = "captions",
    val isDefault: Boolean = false
)

@Immutable
data class StreamSessionDto(
    val masterUrl: String,
    val fallbackMasterUrl: String,
    val proxiedMasterUrl: String,
    val tracks: List<SubtitleTrackDto>,
    val hasAudioTrack: Boolean,
    val embedOrigin: String = "",
    val refreshed: Boolean = false
)

@Immutable
data class WatchProgressDto(
    val movieId: Int,
    val timeSec: Double,
    val durationSec: Double,
    val percent: Int,
    val updatedAt: Long,
    val title: String,
    val slug: String,
    val coverImage: String,
    val year: Int,
    val genre: String,
    val durationMinutes: Int
)
