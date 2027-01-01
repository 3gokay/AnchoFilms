package tr.rascal.films.Features.Catalog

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import tr.rascal.films.bUI.bUIBadge
import tr.rascal.films.bUI.bUIChip
import tr.rascal.films.bUI.bUIIcons
import tr.rascal.films.bUI.bUIInput
import tr.rascal.films.bUI.bUIRadius
import tr.rascal.films.bUI.bUISoftButton
import tr.rascal.films.bUI.bUITheme
import tr.rascal.films.Core.Network.MovieItemDto

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    vm: CatalogViewModel,
    onMovieClick: (MovieItemDto) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = bUITheme.Colors
    val state by vm.UiState.collectAsState()
    val keyboard = LocalSoftwareKeyboardController.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(c.Background)
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Ara",
                color = c.TextPrimary,
                style = bUITheme.Type.DisplayMd,
            )
            bUISoftButton(
                text = "Rastgele Film",
                leadingIcon = bUIIcons.Shuffle,
                enabled = !state.randomLoading,
                onClick = {
                    keyboard?.hide()
                    vm.PickRandomMovie(onMovieClick)
                },
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
        ) {
            bUIInput(
                value = state.searchQuery,
                onValueChange = vm::OnSearchChange,
                placeholder = "Film, oyuncu veya yönetmen ara...",
                leadingIcon = bUIIcons.Search,
                pill = true,
                clearable = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        keyboard?.hide()
                        vm.RunSearch(state.searchQuery)
                    },
                ),
            )
        }

        Spacer(Modifier.height(14.dp))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (state.searchQuery.isBlank() && state.recentSearches.isNotEmpty()) {
                item(key = "recent_searches") {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Son Aramalar",
                                color = c.TextPrimary,
                                style = bUITheme.Type.Title,
                            )
                            Text(
                                text = "Temizle",
                                color = c.AccentText,
                                style = bUITheme.Type.Label,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(bUIRadius.Sm))
                                    .clickable { vm.ClearRecentSearches() }
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            state.recentSearches.forEach { term ->
                                bUIChip(
                                    text = term,
                                    selected = false,
                                    leadingIcon = bUIIcons.Clock,
                                    onClick = {
                                        keyboard?.hide()
                                        vm.RunSearch(term)
                                    },
                                )
                            }
                        }
                    }
                }
            }

            if (state.searchLoading) {
                item(key = "search_loading") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            color = c.Accent,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }
            } else if (state.searchQuery.isNotBlank() && state.searchResults.isEmpty()) {
                item(key = "search_empty") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = bUIIcons.Search,
                            contentDescription = null,
                            tint = c.TextDim,
                            modifier = Modifier.size(34.dp),
                        )
                        Text(
                            text = "\"${state.searchQuery.trim()}\" için sonuç bulunamadı.",
                            color = c.TextMuted,
                            style = bUITheme.Type.Body,
                        )
                    }
                }
            } else if (state.searchQuery.isBlank() && state.recentSearches.isEmpty()) {
                item(key = "search_hint") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 64.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = bUIIcons.Film,
                            contentDescription = null,
                            tint = c.TextDim,
                            modifier = Modifier.size(36.dp),
                        )
                        Text(
                            text = "Keşfetmek için film, oyuncu veya yönetmen adı yazın.",
                            color = c.TextMuted,
                            style = bUITheme.Type.Body,
                        )
                    }
                }
            } else {
                items(
                    items = state.searchResults,
                    key = { "search_${it.id}" },
                ) { movie ->
                    SearchResultRow(
                        movie = movie,
                        resolveUrl = vm::ResolveMediaUrl,
                        onClick = {
                            keyboard?.hide()
                            val clean = state.searchQuery.trim()
                            if (clean.isNotEmpty()) {
                                vm.RecordRecentSearch(clean)
                            }
                            onMovieClick(movie)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchResultRow(
    movie: MovieItemDto,
    resolveUrl: (String) -> String,
    onClick: () -> Unit,
) {
    val c = bUITheme.Colors
    val metaParts = buildList {
        if (movie.year > 0) add(movie.year.toString())
        if (movie.genres.isNotEmpty()) add(movie.genres.first())
        if (movie.durationText.isNotBlank()) add(movie.durationText)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bUIRadius.Lg))
            .background(c.Surface1)
            .clickable(onClick = onClick)
            .padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = resolveUrl(movie.coverImage),
            contentDescription = movie.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .width(62.dp)
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(bUIRadius.Sm))
                .background(c.Surface2),
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(
                text = movie.title,
                color = c.TextPrimary,
                style = bUITheme.Type.Title.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            if (metaParts.isNotEmpty()) {
                Text(
                    text = metaParts.joinToString(" • "),
                    color = c.TextMuted,
                    style = bUITheme.Type.Caption,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (movie.imdbScore > 0.0) {
                    bUIBadge(
                        text = FormatImdb(movie.imdbScore),
                        background = c.GoldSoft,
                        textColor = c.Gold,
                        leadingIcon = bUIIcons.Star,
                    )
                }
                val langLabel = FormatShortLanguageBadge(movie.languages)
                if (langLabel.isNotBlank()) {
                    bUIBadge(
                        text = langLabel,
                        background = c.Surface2,
                        textColor = c.TextSecondary,
                    )
                }
            }
        }

        Icon(
            imageVector = bUIIcons.ChevronRight,
            contentDescription = null,
            tint = c.TextDim,
            modifier = Modifier.size(18.dp),
        )
    }
}
