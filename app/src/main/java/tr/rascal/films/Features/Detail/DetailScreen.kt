package tr.rascal.films.Features.Detail

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import tr.rascal.films.bUI.bUIBadge
import tr.rascal.films.bUI.bUICard
import tr.rascal.films.bUI.bUIChip
import tr.rascal.films.bUI.bUIIconCircle
import tr.rascal.films.bUI.bUIIcons
import tr.rascal.films.bUI.bUIOption
import tr.rascal.films.bUI.bUIRadius
import tr.rascal.films.bUI.bUISelect
import tr.rascal.films.bUI.bUISoftButton
import tr.rascal.films.bUI.bUISolidButton
import tr.rascal.films.bUI.bUITheme
import tr.rascal.films.Core.Network.MovieItemDto
import tr.rascal.films.Core.Network.WatchProgressDto
import tr.rascal.films.Core.Storage.LocalMovieDatabase
import tr.rascal.films.Features.Catalog.CatalogViewModel
import tr.rascal.films.Features.Catalog.FormatImdb
import tr.rascal.films.Features.Catalog.FormatLanguageBadge
import tr.rascal.films.Features.Catalog.MoviePosterCard

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DetailScreen(
    movie: MovieItemDto,
    movieDb: LocalMovieDatabase,
    vm: CatalogViewModel,
    onBack: () -> Unit,
    onPlay: (movie: MovieItemDto, sourceIndex: Int, startPosSec: Double) -> Unit,
    onActorClick: (String) -> Unit,
    onSimilarMovieClick: (MovieItemDto) -> Unit,
    onGenreClick: (String) -> Unit = {},
    onCastClick: (movie: MovieItemDto, sourceIndex: Int, startPosSec: Int) -> Unit = { _, _, _ -> },
    modifier: Modifier = Modifier,
) {
    val c = bUITheme.Colors
    val catalogState by vm.UiState.collectAsState()

    BackHandler(onBack = onBack)

    var detail by remember(movie.id, movie.slug) { mutableStateOf(movie) }
    var loadingDetail by remember(movie.id, movie.slug) { mutableStateOf(false) }
    var selectedSourceIndex by remember(movie.id, movie.slug) { mutableIntStateOf(0) }
    var similarMovies by remember(movie.id, movie.slug) { mutableStateOf<List<MovieItemDto>>(emptyList()) }
    var loadingSimilar by remember(movie.id, movie.slug) { mutableStateOf(false) }

    val isBookmarked = catalogState.bookmarkIds.contains(detail.id)

    val savedProgress: WatchProgressDto? = remember(detail.id, catalogState.continueWatching) {
        vm.GetProgressForMovie(detail.id)
    }
    val canResume = savedProgress != null && savedProgress.timeSec > 10.0 && savedProgress.percent < 95

    LaunchedEffect(movie.id, movie.slug) {
        val idOrSlug = movie.slug.ifBlank { movie.id.toString() }
        if (idOrSlug.isNotBlank() && idOrSlug != "0") {
            loadingDetail = true
            withContext(Dispatchers.IO) {
                runCatching { movieDb.FetchMovieDetail(idOrSlug) }
            }.getOrNull()?.let { fetched ->
                detail = fetched
                vm.CacheMovie(fetched)
                if (selectedSourceIndex >= fetched.sources.size) {
                    selectedSourceIndex = 0
                }
            }
            loadingDetail = false
        }

        val firstGenre = detail.genres.firstOrNull().orEmpty()
        if (firstGenre.isNotBlank()) {
            loadingSimilar = true
            withContext(Dispatchers.IO) {
                runCatching { movieDb.FetchMovies(genre = firstGenre, limit = 10) }
            }.getOrNull()?.let { pageDto ->
                pageDto.items.forEach(vm::CacheMovie)
                similarMovies = pageDto.items.filter { it.id != detail.id }
            }
            loadingSimilar = false
        } else {
            similarMovies = emptyList()
        }
    }

    val sourceOptions = remember(detail.sources) {
        detail.sources.mapIndexed { index, src ->
            val sub = when {
                src.isMultiPart -> "Çoklu Parça"
                src.isRawUrl -> "Doğrudan Yayın"
                else -> "Varsayılan Oynatıcı"
            }
            bUIOption(value = index.toString(), label = src.label, sub = sub)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(c.Background),
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            item(key = "detail_hero") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp)
                        .background(c.Surface1),
                ) {
                    AsyncImage(
                        model = vm.ResolveMediaUrl(detail.backdropImage.ifBlank { detail.coverImage }),
                        contentDescription = detail.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )

                    // Flat scrim over backdrop (zero gradients)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.58f)),
                    )

                    Row(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        bUIIconCircle(
                            icon = bUIIcons.Back,
                            onClick = onBack,
                            contentDescription = "Geri",
                            background = Color.Black.copy(alpha = 0.6f),
                            tint = Color.White,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            bUIIconCircle(
                                icon = bUIIcons.Cast,
                                onClick = {
                                    val startSec = if (canResume) (savedProgress!!.timeSec).toInt() else 0
                                    onCastClick(detail, selectedSourceIndex, startSec)
                                },
                                contentDescription = "TV'de Oynat",
                                background = Color.Black.copy(alpha = 0.6f),
                                tint = Color.White,
                            )
                            bUIIconCircle(
                                icon = if (isBookmarked) bUIIcons.BookmarkFilled else bUIIcons.Bookmark,
                                onClick = { vm.ToggleBookmark(detail) },
                                contentDescription = if (isBookmarked) "Listeden Çıkar" else "Listeye Ekle",
                                background = if (isBookmarked) c.Accent else Color.Black.copy(alpha = 0.6f),
                                tint = Color.White,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        AsyncImage(
                            model = vm.ResolveMediaUrl(detail.coverImage),
                            contentDescription = detail.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .width(102.dp)
                                .aspectRatio(2f / 3f)
                                .clip(RoundedCornerShape(bUIRadius.Md))
                                .background(c.Surface2),
                        )

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = detail.title,
                                color = Color.White,
                                style = bUITheme.Type.DisplayMd,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )

                            if (detail.originalTitle.isNotBlank() && !detail.originalTitle.equals(detail.title, ignoreCase = true)) {
                                Text(
                                    text = detail.originalTitle,
                                    color = Color.White.copy(alpha = 0.78f),
                                    style = bUITheme.Type.Body,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (detail.imdbScore > 0.0) {
                                    bUIBadge(
                                        text = "IMDb ${FormatImdb(detail.imdbScore)}",
                                        background = Color(0xFF292008),
                                        textColor = Color(0xFFFBBF24),
                                        leadingIcon = bUIIcons.Star,
                                    )
                                }
                                if (detail.year > 0) {
                                    bUIBadge(
                                        text = detail.year.toString(),
                                        background = Color.Black.copy(alpha = 0.65f),
                                        textColor = Color.White,
                                    )
                                }
                                if (detail.durationText.isNotBlank()) {
                                    bUIBadge(
                                        text = detail.durationText,
                                        background = Color.Black.copy(alpha = 0.65f),
                                        textColor = Color.White,
                                    )
                                }
                                val langBadge = FormatLanguageBadge(detail.languages)
                                if (langBadge.isNotBlank()) {
                                    bUIBadge(
                                        text = langBadge,
                                        background = c.Accent,
                                        textColor = c.AccentInk,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "detail_actions") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (savedProgress != null && savedProgress.timeSec > 10.0 && savedProgress.percent < 95) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            bUISolidButton(
                                text = "Devam Et (${FormatDurationStamp(savedProgress.timeSec)})",
                                leadingIcon = bUIIcons.Play,
                                onClick = {
                                    onPlay(detail, selectedSourceIndex, savedProgress.timeSec)
                                },
                                modifier = Modifier.weight(1f),
                            )
                            bUISoftButton(
                                text = "Baştan",
                                leadingIcon = bUIIcons.Refresh,
                                onClick = { onPlay(detail, selectedSourceIndex, 0.0) },
                                modifier = Modifier.height(48.dp),
                            )
                        }
                    } else {
                        bUISolidButton(
                            text = "Hemen İzle",
                            leadingIcon = bUIIcons.Play,
                            onClick = { onPlay(detail, selectedSourceIndex, 0.0) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    if (detail.sources.size > 1) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Kaynak",
                                color = c.TextMuted,
                                style = bUITheme.Type.Label,
                            )
                            bUISelect(
                                title = "Yayın Kaynağı Seçin",
                                options = sourceOptions,
                                selectedValue = selectedSourceIndex.toString(),
                                onSelect = { value ->
                                    selectedSourceIndex = value.toIntOrNull() ?: 0
                                },
                            )
                        }
                    }
                }
            }

            if (loadingDetail && detail.description.isBlank()) {
                item(key = "detail_loading") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            color = c.Accent,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                }
            }

            if (detail.description.isNotBlank()) {
                item(key = "detail_description") {
                    bUICard(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        background = c.Surface1,
                    ) {
                        Text(
                            text = "Özet",
                            color = c.TextPrimary,
                            style = bUITheme.Type.Title,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = detail.description,
                            color = c.TextSecondary,
                            style = bUITheme.Type.Body,
                        )
                    }
                }
            }

            if (detail.director.isNotBlank() || detail.actors.isNotEmpty() || detail.genres.isNotEmpty()) {
                item(key = "detail_meta") {
                    bUICard(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        background = c.Surface1,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            if (detail.director.isNotBlank()) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = "Yönetmen",
                                        color = c.TextMuted,
                                        style = bUITheme.Type.Label,
                                    )
                                    Text(
                                        text = detail.director,
                                        color = c.TextPrimary,
                                        style = bUITheme.Type.Body.copy(fontWeight = FontWeight.SemiBold),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(bUIRadius.Sm))
                                            .clickable { onActorClick(detail.director) }
                                            .padding(vertical = 2.dp),
                                    )
                                }
                            }

                            if (detail.genres.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = "Türler",
                                        color = c.TextMuted,
                                        style = bUITheme.Type.Label,
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        detail.genres.forEach { genre ->
                                            bUIChip(
                                                text = genre,
                                                selected = false,
                                                unselectedBackground = c.Surface2,
                                                unselectedContentColor = c.TextPrimary,
                                                onClick = { onGenreClick(genre) },
                                            )
                                        }
                                    }
                                }
                            }

                            if (detail.actors.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = "Oyuncular",
                                        color = c.TextMuted,
                                        style = bUITheme.Type.Label,
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        detail.actors.forEach { actor ->
                                            bUIChip(
                                                text = actor,
                                                selected = false,
                                                leadingIcon = bUIIcons.User,
                                                unselectedBackground = c.Surface2,
                                                unselectedContentColor = c.TextPrimary,
                                                onClick = { onActorClick(actor) },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (loadingSimilar && similarMovies.isEmpty()) {
                item(key = "similar_loading") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            color = c.Accent,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            } else if (similarMovies.isNotEmpty()) {
                item(key = "similar_movies") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Benzer Filmler",
                            color = c.TextPrimary,
                            style = bUITheme.Type.Title,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(similarMovies, key = { "sim_${it.id}" }) { simMovie ->
                                MoviePosterCard(
                                    movie = simMovie,
                                    resolveUrl = vm::ResolveMediaUrl,
                                    onClick = { onSimilarMovieClick(simMovie) },
                                    modifier = Modifier.width(116.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun FormatDurationStamp(seconds: Double): String {
    val total = seconds.toLong().coerceAtLeast(0L)
    val hrs = total / 3600L
    val mins = (total % 3600L) / 60L
    val secs = total % 60L
    return if (hrs > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hrs, mins, secs)
    } else {
        String.format(Locale.US, "%02d:%02d", mins, secs)
    }
}
