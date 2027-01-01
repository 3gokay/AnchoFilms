package tr.rascal.films

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import tr.rascal.films.bUI.*
import tr.rascal.films.Core.Network.MovieItemDto
import tr.rascal.films.Features.Cast.CastBottomSheet
import tr.rascal.films.Features.Catalog.BookmarksScreen
import tr.rascal.films.Features.Catalog.CatalogViewModel
import tr.rascal.films.Features.Catalog.HomeScreen
import tr.rascal.films.Features.Catalog.SearchScreen
import tr.rascal.films.Features.Detail.DetailScreen
import tr.rascal.films.Features.Player.PlayerScreen
import tr.rascal.films.Features.Player.PlayerViewModel
import tr.rascal.films.Features.Profile.ProfileScreen
import tr.rascal.films.Features.Profile.ProfileViewModel

private data class NavTabDef(
    val label: String,
    val icon: ImageVector,
)

private val MainTabs = listOf(
    NavTabDef("Ana Sayfa", bUIIcons.Home),
    NavTabDef("Ara", bUIIcons.Search),
    NavTabDef("Listem", bUIIcons.Bookmark),
    NavTabDef("Ayarlar", bUIIcons.Sliders),
)

private data class PlayerLaunchArgs(
    val movie: MovieItemDto,
    val sourceIndex: Int = 0,
    val startPositionSec: Double = 0.0,
)

private data class CastLaunchArgs(
    val movie: MovieItemDto,
    val sourceIndex: Int = 0,
    val startPositionSec: Int = 0,
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
        )

        val app = application as RascalFilmsApplication
        val vmFactory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = when {
                modelClass.isAssignableFrom(CatalogViewModel::class.java) ->
                    CatalogViewModel(app.MovieDb, app.Prefs) as T
                modelClass.isAssignableFrom(ProfileViewModel::class.java) ->
                    ProfileViewModel(app.Prefs, app.StreamProxy) as T
                modelClass.isAssignableFrom(PlayerViewModel::class.java) ->
                    PlayerViewModel(app.MovieDb, app.Prefs, app.HttpClient, app.StreamExtractor, app.LinkRefresher, app.StreamProxy) as T
                else -> error("Unknown ViewModel: ${modelClass.name}")
            }
        }

        setContent {
            val catalogVm: CatalogViewModel = viewModel(factory = vmFactory)
            val profileVm: ProfileViewModel = viewModel(factory = vmFactory)
            val playerVm: PlayerViewModel = viewModel(factory = vmFactory)

            val scope = rememberCoroutineScope()
            val pagerState = rememberPagerState(initialPage = 0) { MainTabs.size }
            var showSplash by remember { mutableStateOf(true) }
            var detailMovie by remember { mutableStateOf<MovieItemDto?>(null) }
            var playerArgs by remember { mutableStateOf<PlayerLaunchArgs?>(null) }
            var castArgs by remember { mutableStateOf<CastLaunchArgs?>(null) }

            BackHandler(enabled = playerArgs != null || detailMovie != null || pagerState.currentPage != 0) {
                when {
                    playerArgs != null -> {
                        playerArgs = null
                        catalogVm.RefreshWatchHistory()
                    }
                    detailMovie != null -> detailMovie = null
                    pagerState.currentPage != 0 -> scope.launch { pagerState.animateScrollToPage(0) }
                }
            }

            bUITheme(dark = true) {
                val c = bUITheme.Colors
                Box(Modifier.fillMaxSize().background(c.Background)) {
                    // Swipeable Main Pages
                    if (playerArgs == null) {
                        Box(Modifier.fillMaxSize().statusBarsPadding()) {
                            HorizontalPager(
                                state = pagerState,
                                beyondViewportPageCount = 1,
                                modifier = Modifier.fillMaxSize(),
                            ) { page ->
                                when (page) {
                                    0 -> HomeScreen(
                                        vm = catalogVm,
                                        onMovieClick = { movie -> detailMovie = movie },
                                        onPlayClick = { movie, srcIdx, startSec ->
                                            playerArgs = PlayerLaunchArgs(movie, srcIdx, startSec)
                                        },
                                    )
                                    1 -> SearchScreen(
                                        vm = catalogVm,
                                        onMovieClick = { movie -> detailMovie = movie },
                                    )
                                    2 -> BookmarksScreen(
                                        vm = catalogVm,
                                        onMovieClick = { movie -> detailMovie = movie },
                                        onExploreClick = { scope.launch { pagerState.animateScrollToPage(0) } },
                                    )
                                    3 -> ProfileScreen(
                                        viewModel = profileVm,
                                    )
                                }
                            }

                            // Sleek Floating Pill Bottom Bar with Real-Time Sliding Indicator (no dash!)
                            if (detailMovie == null) {
                                SlidingBottomNavBar(
                                    tabs = MainTabs,
                                    currentPage = pagerState.currentPage,
                                    pageOffset = pagerState.currentPageOffsetFraction,
                                    onSelect = { targetPage ->
                                        scope.launch {
                                            pagerState.animateScrollToPage(
                                                page = targetPage,
                                                animationSpec = tween(durationMillis = 280),
                                            )
                                        }
                                    },
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .navigationBarsPadding()
                                        .padding(horizontal = 18.dp, vertical = 14.dp),
                                )
                            }
                        }
                    }

                    // Movie Detail Overlay
                    detailMovie?.let { movie ->
                        if (playerArgs == null) {
                            DetailScreen(
                                movie = movie,
                                movieDb = app.MovieDb,
                                vm = catalogVm,
                                onBack = { detailMovie = null },
                                onPlay = { resolved, srcIdx, startPos ->
                                    detailMovie = resolved
                                    playerArgs = PlayerLaunchArgs(resolved, srcIdx, startPos)
                                },
                                onActorClick = { actor ->
                                    detailMovie = null
                                    scope.launch { pagerState.animateScrollToPage(1) }
                                    catalogVm.RunSearch(actor)
                                },
                                onSimilarMovieClick = { similar -> detailMovie = similar },
                                onGenreClick = { genre ->
                                    detailMovie = null
                                    scope.launch { pagerState.animateScrollToPage(0) }
                                    catalogVm.SetGenre(genre)
                                },
                                onCastClick = { targetMovie, srcIdx, startSec ->
                                    castArgs = CastLaunchArgs(targetMovie, srcIdx, startSec)
                                },
                            )
                        }
                    }

                    // Full-screen Native ExoPlayer Overlay
                    playerArgs?.let { args ->
                        PlayerScreen(
                            movie = args.movie,
                            initialSourceIndex = args.sourceIndex,
                            startPositionSec = args.startPositionSec,
                            vm = playerVm,
                            onBack = {
                                playerArgs = null
                                catalogVm.RefreshWatchHistory()
                            },
                            onCastClick = { srcIdx, curSec ->
                                castArgs = CastLaunchArgs(args.movie, srcIdx, curSec)
                            },
                        )
                    }

                    // Smart TV DLNA Cast Sheet (works on Toshiba/Vestel/Samsung/LG Linux TVs!)
                    castArgs?.let { args ->
                        CastBottomSheet(
                            movie = args.movie,
                            startPositionSec = args.startPositionSec,
                            sourceIndex = args.sourceIndex,
                            extractor = app.StreamExtractor,
                            refresher = app.LinkRefresher,
                            proxy = app.StreamProxy,
                            castManager = app.CastManager,
                            onDismiss = { castArgs = null },
                        )
                    }

                    // Launch Splash Animation
                    AnimatedVisibility(visible = showSplash, enter = fadeIn(), exit = fadeOut()) {
                        bUIBootSplash(onFinished = { showSplash = false })
                    }
                }
            }
        }
    }
}

@Composable
private fun SlidingBottomNavBar(
    tabs: List<NavTabDef>,
    currentPage: Int,
    pageOffset: Float,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = bUITheme.Colors
    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(60.dp)
            .clip(RoundedCornerShape(30.dp))
            .background(Color(0xF0111114))
            .padding(6.dp),
    ) {
        val tabWidthDp = maxWidth / tabs.size
        val tabWidthPx = with(density) { tabWidthDp.toPx() }
        val progress = (currentPage + pageOffset).coerceIn(0f, (tabs.size - 1).toFloat())

        // Single sliding pill that glides across intermediate tabs smoothly!
        Box(
            modifier = Modifier
                .width(tabWidthDp)
                .fillMaxHeight()
                .graphicsLayer { translationX = progress * tabWidthPx }
                .clip(RoundedCornerShape(24.dp))
                .background(c.AccentSoft),
        )

        Row(modifier = Modifier.fillMaxSize()) {
            tabs.forEachIndexed { index, tab ->
                val active = currentPage == index
                val contentColor by animateColorAsState(
                    targetValue = if (active) c.AccentText else c.TextDim,
                    animationSpec = tween(160),
                    label = "NavFg_$index",
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(24.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { onSelect(index) },
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = tab.label,
                        tint = contentColor,
                        modifier = Modifier.size(19.dp),
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = tab.label,
                        color = contentColor,
                        style = bUITheme.Type.Caption.copy(
                            fontSize = 10.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            letterSpacing = 0.1.sp,
                        ),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
