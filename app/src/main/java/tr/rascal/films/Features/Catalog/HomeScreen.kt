package tr.rascal.films.Features.Catalog

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import java.util.Locale
import kotlin.math.ceil
import kotlinx.coroutines.delay
import tr.rascal.films.bUI.bUIBadge
import tr.rascal.films.bUI.bUIBrandFont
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

private data class QuickFilterDef(val key: String, val label: String)

private val QuickFilters = listOf(
    QuickFilterDef("all", "Tümü"),
    QuickFilterDef("dublaj", "Dublaj"),
    QuickFilterDef("altyazi", "Altyazı"),
    QuickFilterDef("4k", "4K UHD"),
    QuickFilterDef("imdb7", "IMDb 7+"),
)

private val SortOptions = listOf(
    bUIOption("latest", "En Yeni"),
    bUIOption("imdb", "IMDb Puanı"),
    bUIOption("year_desc", "Yıl (Yeni - Eski)"),
    bUIOption("year_asc", "Yıl (Eski - Yeni)"),
    bUIOption("title_asc", "Başlık (A - Z)"),
    bUIOption("title_desc", "Başlık (Z - A)"),
    bUIOption("oldest", "En Eski"),
)

@Composable
fun HomeScreen(
    vm: CatalogViewModel,
    onMovieClick: (MovieItemDto) -> Unit,
    onPlayClick: (movie: MovieItemDto, sourceIndex: Int, startPosSec: Double) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = bUITheme.Colors
    val state by vm.UiState.collectAsState()
    val listState = rememberLazyListState()

    LaunchedEffect(Unit) {
        vm.LoadInitial()
    }

    val movieRows = remember(state.movies) { state.movies.chunked(3) }

    val genreOptions = remember(state.genres) {
        buildList {
            add(bUIOption("all", "Tüm Türler"))
            state.genres.forEach { genre ->
                add(bUIOption(genre, genre))
            }
        }
    }

    val shouldLoadMore by remember {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val totalItems = layoutInfo.totalItemsCount
            val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            totalItems > 0 && lastVisible >= totalItems - 3
        }
    }

    LaunchedEffect(shouldLoadMore, state.loading, state.loadingMore, state.page, state.totalPages) {
        if (shouldLoadMore && !state.loading && !state.loadingMore && state.page < state.totalPages) {
            vm.LoadMore()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(c.Background),
    ) {
        HomeTopBar(
            randomLoading = state.randomLoading,
            onRandomClick = { vm.PickRandomMovie(onMovieClick) },
        )

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (state.heroList.isNotEmpty()) {
                item(key = "hero_carousel") {
                    HeroCarousel(
                        heroList = state.heroList,
                        resolveUrl = vm::ResolveMediaUrl,
                        onWatchClick = { movie ->
                            val saved = vm.GetProgressForMovie(movie.id)
                            val resumeSec = if (saved != null && saved.timeSec > 10.0 && saved.percent < 95) {
                                saved.timeSec
                            } else {
                                0.0
                            }
                            onPlayClick(movie, 0, resumeSec)
                        },
                        onDetailClick = onMovieClick,
                    )
                }
            }

            if (state.continueWatching.isNotEmpty()) {
                item(key = "continue_watching_section") {
                    ContinueWatchingSection(
                        items = state.continueWatching,
                        resolveUrl = vm::ResolveMediaUrl,
                        onItemClick = { progress ->
                            onMovieClick(vm.BuildMovieStubFromProgress(progress))
                        },
                        onRemoveClick = { movieId -> vm.RemoveWatchHistory(movieId) },
                    )
                }
            }

            item(key = "filters_header") {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(QuickFilters, key = { it.key }) { filter ->
                            bUIChip(
                                text = filter.label,
                                selected = state.quickFilter == filter.key,
                                onClick = { vm.SetQuickFilter(filter.key) },
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Tür",
                                color = c.TextMuted,
                                style = bUITheme.Type.Caption,
                                modifier = Modifier.padding(start = 4.dp, bottom = 4.dp),
                            )
                            bUISelect(
                                title = "Tür Seçin",
                                options = genreOptions,
                                selectedValue = state.selectedGenre,
                                onSelect = vm::SetGenre,
                                placeholder = "Tüm Türler",
                                searchable = true,
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Sıralama",
                                color = c.TextMuted,
                                style = bUITheme.Type.Caption,
                                modifier = Modifier.padding(start = 4.dp, bottom = 4.dp),
                            )
                            bUISelect(
                                title = "Sıralama Seçin",
                                options = SortOptions,
                                selectedValue = state.selectedSort,
                                onSelect = vm::SetSort,
                                placeholder = "En Yeni",
                            )
                        }
                    }
                }
            }

            if (state.error.isNotBlank() && state.movies.isEmpty() && !state.loading) {
                item(key = "error_state") {
                    bUICard(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        background = c.Surface1,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = bUIIcons.Alert,
                                contentDescription = null,
                                tint = c.DangerText,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = state.error,
                                color = c.TextPrimary,
                                style = bUITheme.Type.Body,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        bUISoftButton(
                            text = "Tekrar Dene",
                            leadingIcon = bUIIcons.Refresh,
                            onClick = { vm.LoadMovies(reset = true) },
                        )
                    }
                }
            }

            if (state.loading && state.movies.isEmpty()) {
                item(key = "loading_state") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            color = c.Accent,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(32.dp),
                        )
                    }
                }
            } else if (state.movies.isEmpty() && !state.loading) {
                item(key = "empty_state") {
                    bUICard(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        background = c.Surface1,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = bUIIcons.Film,
                                contentDescription = null,
                                tint = c.TextDim,
                                modifier = Modifier.size(32.dp),
                            )
                            Text(
                                text = "Bu filtreye uygun film bulunamadı.",
                                color = c.TextMuted,
                                style = bUITheme.Type.Body,
                            )
                            if (state.quickFilter != "all" || state.selectedGenre != "all") {
                                bUISoftButton(
                                    text = "Filtreleri Temizle",
                                    onClick = {
                                        vm.SetQuickFilter("all")
                                        vm.SetGenre("all")
                                    },
                                )
                            } else if (state.page < state.totalPages) {
                                bUISoftButton(
                                    text = "Daha Fazla Yükle",
                                    onClick = vm::LoadMore,
                                )
                            }
                        }
                    }
                }
            } else {
                itemsIndexed(
                    items = movieRows,
                    key = { index, row -> "row_${index}_${row.firstOrNull()?.id ?: 0}" },
                ) { _, row ->
                    MovieGridRow(
                        movies = row,
                        resolveUrl = vm::ResolveMediaUrl,
                        onMovieClick = onMovieClick,
                    )
                }
            }

            if (state.loadingMore) {
                item(key = "loading_more_footer") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            color = c.Accent,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeTopBar(
    randomLoading: Boolean,
    onRandomClick: () -> Unit,
) {
    val c = bUITheme.Colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(color = c.TextPrimary, fontFamily = bUIBrandFont)) {
                    append("Ancho")
                }
                withStyle(SpanStyle(color = c.Accent, fontFamily = bUIBrandFont)) {
                    append("Films")
                }
            },
            fontSize = 23.sp,
            letterSpacing = 0.2.sp,
        )

        if (randomLoading) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(c.Surface2),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(
                    color = c.Accent,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(16.dp),
                )
            }
        } else {
            bUIIconCircle(
                icon = bUIIcons.Shuffle,
                onClick = onRandomClick,
                contentDescription = "Rastgele Film",
                background = c.Surface2,
                tint = c.TextPrimary,
            )
        }
    }
}

@Composable
private fun HeroCarousel(
    heroList: List<MovieItemDto>,
    resolveUrl: (String) -> String,
    onWatchClick: (MovieItemDto) -> Unit,
    onDetailClick: (MovieItemDto) -> Unit,
) {
    val c = bUITheme.Colors
    val pagerState = rememberPagerState(initialPage = 0) { heroList.size }

    LaunchedEffect(heroList.size) {
        if (heroList.size <= 1) return@LaunchedEffect
        while (true) {
            delay(8000L)
            if (!pagerState.isScrollInProgress) {
                val next = (pagerState.currentPage + 1) % heroList.size
                pagerState.animateScrollToPage(next)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 1,
            modifier = Modifier
                .fillMaxWidth()
                .height(340.dp)
                .clip(RoundedCornerShape(bUIRadius.Xl)),
        ) { pageIndex ->
            val movie = heroList[pageIndex]
            HeroSlide(
                movie = movie,
                resolveUrl = resolveUrl,
                onWatchClick = { onWatchClick(movie) },
                onDetailClick = { onDetailClick(movie) },
            )
        }

        if (heroList.size > 1) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(heroList.size) { index ->
                    val active = pagerState.currentPage == index
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 3.dp)
                            .height(5.dp)
                            .width(if (active) 20.dp else 6.dp)
                            .clip(RoundedCornerShape(bUIRadius.Pill))
                            .background(if (active) c.Accent else c.Surface3),
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroSlide(
    movie: MovieItemDto,
    resolveUrl: (String) -> String,
    onWatchClick: () -> Unit,
    onDetailClick: () -> Unit,
) {
    val c = bUITheme.Colors
    val context = LocalContext.current
    val backdropUrl = remember(movie.id, movie.backdropImage, movie.coverImage) {
        resolveUrl(movie.backdropImage.ifBlank { movie.coverImage })
    }
    val heroRequest = remember(backdropUrl) {
        ImageRequest.Builder(context)
            .data(backdropUrl)
            .size(960, 540)
            .precision(Precision.INEXACT)
            .build()
    }
    val langLabel = remember(movie.id, movie.languages) { FormatLanguageBadge(movie.languages) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(c.Surface1)
            .clickable(onClick = onDetailClick),
    ) {
        AsyncImage(
            model = heroRequest,
            contentDescription = movie.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )

        // Flat scrim over image (zero gradients)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.55f)),
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (movie.imdbScore > 0.0) {
                    bUIBadge(
                        text = "IMDb ${FormatImdb(movie.imdbScore)}",
                        background = Color(0xFF292008),
                        textColor = Color(0xFFFBBF24),
                        leadingIcon = bUIIcons.Star,
                    )
                }
                if (movie.year > 0) {
                    bUIBadge(
                        text = movie.year.toString(),
                        background = Color.Black.copy(alpha = 0.65f),
                        textColor = Color.White,
                    )
                }
                if (movie.durationText.isNotBlank()) {
                    bUIBadge(
                        text = movie.durationText,
                        background = Color.Black.copy(alpha = 0.65f),
                        textColor = Color.White,
                    )
                }
                if (langLabel.isNotBlank()) {
                    bUIBadge(
                        text = langLabel,
                        background = c.Accent,
                        textColor = c.AccentInk,
                    )
                }
            }

            Text(
                text = movie.title,
                color = Color.White,
                style = bUITheme.Type.DisplayMd,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            if (movie.description.isNotBlank()) {
                Text(
                    text = movie.description,
                    color = Color.White.copy(alpha = 0.85f),
                    style = bUITheme.Type.Body,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(Modifier.height(2.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                bUISolidButton(
                    text = "Hemen İzle",
                    leadingIcon = bUIIcons.Play,
                    onClick = onWatchClick,
                )
                bUISoftButton(
                    text = "Detaylar",
                    leadingIcon = bUIIcons.Info,
                    containerColor = Color.Black.copy(alpha = 0.65f),
                    contentColor = Color.White,
                    onClick = onDetailClick,
                    modifier = Modifier.height(48.dp),
                )
            }
        }
    }
}

@Composable
private fun ContinueWatchingSection(
    items: List<WatchProgressDto>,
    resolveUrl: (String) -> String,
    onItemClick: (WatchProgressDto) -> Unit,
    onRemoveClick: (Int) -> Unit,
) {
    val c = bUITheme.Colors
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = "İzlemeye Devam Et",
            color = c.TextPrimary,
            style = bUITheme.Type.Title,
            modifier = Modifier.padding(horizontal = 16.dp),
        )

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(items, key = { "cw_${it.movieId}" }) { progress ->
                ContinueWatchingCard(
                    progress = progress,
                    resolveUrl = resolveUrl,
                    onClick = { onItemClick(progress) },
                    onRemoveClick = { onRemoveClick(progress.movieId) },
                )
            }
        }
    }
}

@Composable
private fun ContinueWatchingCard(
    progress: WatchProgressDto,
    resolveUrl: (String) -> String,
    onClick: () -> Unit,
    onRemoveClick: () -> Unit,
) {
    val c = bUITheme.Colors
    val remainingMin = remember(progress.timeSec, progress.durationSec, progress.durationMinutes, progress.percent) {
        val remSec = (progress.durationSec - progress.timeSec).coerceAtLeast(0.0)
        when {
            progress.durationSec > 0.0 -> ceil(remSec / 60.0).toInt().coerceAtLeast(1)
            progress.durationMinutes > 0 -> ceil(progress.durationMinutes * (100 - progress.percent) / 100.0).toInt().coerceAtLeast(1)
            else -> 0
        }
    }
    val metaText = if (remainingMin > 0) {
        "${progress.percent}% • $remainingMin dk kaldı"
    } else {
        "${progress.percent}%"
    }

    Column(
        modifier = Modifier
            .width(126.dp)
            .clip(RoundedCornerShape(bUIRadius.Md))
            .background(c.Surface1)
            .clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .background(c.Surface2),
        ) {
            AsyncImage(
                model = resolveUrl(progress.coverImage),
                contentDescription = progress.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )

            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.68f))
                    .clickable(onClick = onRemoveClick),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = bUIIcons.Close,
                    contentDescription = "Kaldır",
                    tint = Color.White,
                    modifier = Modifier.size(13.dp),
                )
            }

            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(4.dp)
                    .background(Color.Black.copy(alpha = 0.65f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth((progress.percent.coerceIn(0, 100)) / 100f)
                        .height(4.dp)
                        .background(c.Accent),
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = progress.title.ifBlank { "Film" },
                color = c.TextPrimary,
                style = bUITheme.Type.Label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = metaText,
                color = c.TextMuted,
                style = bUITheme.Type.Caption,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun MovieGridRow(
    movies: List<MovieItemDto>,
    resolveUrl: (String) -> String,
    onMovieClick: (MovieItemDto) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        for (i in 0 until 3) {
            val movie = movies.getOrNull(i)
            if (movie != null) {
                MoviePosterCard(
                    movie = movie,
                    resolveUrl = resolveUrl,
                    onClick = { onMovieClick(movie) },
                    modifier = Modifier.weight(1f),
                )
            } else {
                Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
internal fun MoviePosterCard(
    movie: MovieItemDto,
    resolveUrl: (String) -> String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = bUITheme.Colors
    val context = LocalContext.current
    val langLabel = remember(movie.id, movie.languages) { FormatShortLanguageBadge(movie.languages) }
    val imdbText = remember(movie.imdbScore) { FormatImdb(movie.imdbScore) }
    val posterUrl = remember(movie.id, movie.coverImage) { resolveUrl(movie.coverImage) }
    val posterRequest = remember(posterUrl) {
        ImageRequest.Builder(context)
            .data(posterUrl)
            .size(320, 480)
            .precision(Precision.INEXACT)
            .build()
    }

    Column(
        modifier = modifier
            .clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(bUIRadius.Md))
                .background(c.Surface2),
        ) {
            AsyncImage(
                model = posterRequest,
                contentDescription = movie.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )

            if (movie.imdbScore > 0.0) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(bUIRadius.Sm))
                        .background(Color(0xFF292008))
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Icon(
                        imageVector = bUIIcons.Star,
                        contentDescription = null,
                        tint = Color(0xFFFBBF24),
                        modifier = Modifier.size(10.dp),
                    )
                    Text(
                        text = imdbText,
                        color = Color(0xFFFBBF24),
                        style = bUITheme.Type.Caption.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        maxLines = 1,
                    )
                }
            }

            if (langLabel.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(bUIRadius.Sm))
                        .background(Color.Black.copy(alpha = 0.72f))
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = langLabel,
                        color = Color.White,
                        style = bUITheme.Type.Caption.copy(
                            fontSize = 9.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        maxLines = 1,
                    )
                }
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Text(
                text = movie.title,
                color = c.TextPrimary,
                style = bUITheme.Type.Label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (movie.year > 0) {
                Text(
                    text = movie.year.toString(),
                    color = c.TextDim,
                    style = bUITheme.Type.Caption,
                    maxLines = 1,
                )
            }
        }
    }
}

internal fun FormatImdb(score: Double): String =
    String.format(Locale.US, "%.1f", score)

internal fun FormatLanguageBadge(languages: List<String>): String {
    if (languages.isEmpty()) return ""
    val hasDub = languages.any {
        it.contains("dublaj", ignoreCase = true) ||
            it.contains("türkçe", ignoreCase = true) ||
            it.contains("turkce", ignoreCase = true) ||
            it.equals("tr", ignoreCase = true)
    }
    val hasSub = languages.any {
        it.contains("altyazı", ignoreCase = true) ||
            it.contains("altyazi", ignoreCase = true) ||
            it.contains("sub", ignoreCase = true)
    }
    return when {
        hasDub && hasSub -> "Dublaj & Altyazı"
        hasDub -> "Dublaj"
        hasSub -> "Altyazı"
        else -> languages.firstOrNull().orEmpty()
    }
}

internal fun FormatShortLanguageBadge(languages: List<String>): String {
    if (languages.isEmpty()) return ""
    val hasDub = languages.any {
        it.contains("dublaj", ignoreCase = true) ||
            it.contains("türkçe", ignoreCase = true) ||
            it.contains("turkce", ignoreCase = true) ||
            it.equals("tr", ignoreCase = true)
    }
    val hasSub = languages.any {
        it.contains("altyazı", ignoreCase = true) ||
            it.contains("altyazi", ignoreCase = true) ||
            it.contains("sub", ignoreCase = true)
    }
    return when {
        hasDub && hasSub -> "TR / ALT"
        hasDub -> "Dublaj"
        hasSub -> "Altyazı"
        else -> languages.firstOrNull()?.take(10).orEmpty()
    }
}
