package tr.rascal.films.Features.Catalog

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import tr.rascal.films.bUI.bUIIcons
import tr.rascal.films.bUI.bUISolidButton
import tr.rascal.films.bUI.bUITheme
import tr.rascal.films.Core.Network.MovieItemDto

@Composable
fun BookmarksScreen(
    vm: CatalogViewModel,
    onMovieClick: (MovieItemDto) -> Unit,
    onExploreClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = bUITheme.Colors
    val state by vm.UiState.collectAsState()

    LaunchedEffect(state.bookmarkIds) {
        vm.ResolveBookmarkedMovies()
    }

    val rows = remember(state.bookmarkedMovies) {
        state.bookmarkedMovies.chunked(3)
    }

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
                text = "İzleme Listem (${state.bookmarkIds.size})",
                color = c.TextPrimary,
                style = bUITheme.Type.DisplayMd,
            )
            if (state.bookmarksLoading) {
                CircularProgressIndicator(
                    color = c.Accent,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        if (state.bookmarksLoading && state.bookmarkedMovies.isEmpty() && state.bookmarkIds.isNotEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(
                    color = c.Accent,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(32.dp),
                )
            }
        } else if (state.bookmarkedMovies.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 32.dp, vertical = 48.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(c.Surface2),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = bUIIcons.Bookmark,
                        contentDescription = null,
                        tint = c.TextMuted,
                        modifier = Modifier.size(32.dp),
                    )
                }
                Spacer(Modifier.height(18.dp))
                Text(
                    text = "İzleme listenizde henüz film bulunmuyor.",
                    color = c.TextPrimary,
                    style = bUITheme.Type.Title,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Beğendiğiniz filmleri kaydederek daha sonra kolayca ulaşabilirsiniz.",
                    color = c.TextMuted,
                    style = bUITheme.Type.Body,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(22.dp))
                bUISolidButton(
                    text = "Filmleri Keşfet",
                    leadingIcon = bUIIcons.Film,
                    onClick = onExploreClick,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 6.dp, bottom = 104.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                itemsIndexed(
                    items = rows,
                    key = { index, row -> "bm_row_${index}_${row.firstOrNull()?.id ?: 0}" },
                ) { _, row ->
                    MovieGridRow(
                        movies = row,
                        resolveUrl = vm::ResolveMediaUrl,
                        onMovieClick = onMovieClick,
                    )
                }
            }
        }
    }
}
