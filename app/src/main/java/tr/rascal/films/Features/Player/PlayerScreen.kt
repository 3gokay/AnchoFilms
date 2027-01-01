@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.media3.common.util.UnstableApi::class)
package tr.rascal.films.Features.Player

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.graphics.Color as AndroidColor
import android.graphics.Typeface
import android.net.Uri
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import java.util.Locale
import kotlinx.coroutines.delay
import tr.rascal.films.bUI.bUIBadge
import tr.rascal.films.bUI.bUIBottomSheetModal
import tr.rascal.films.bUI.bUIChip
import tr.rascal.films.bUI.bUIIconCircle
import tr.rascal.films.bUI.bUIIcons
import tr.rascal.films.bUI.bUIRadius
import tr.rascal.films.bUI.bUISolidButton
import tr.rascal.films.bUI.bUISoftButton
import tr.rascal.films.bUI.bUISwitchRow
import tr.rascal.films.bUI.bUITheme
import tr.rascal.films.Core.Network.MovieItemDto
import tr.rascal.films.Core.Network.VideoSourceOption

private enum class PlayerSettingsTab(val label: String) {
    Quality("Kalite"),
    Speed("Hız"),
    Audio("Ses & Dublaj"),
    Subtitles("Altyazı"),
    Source("Kaynak"),
}

private data class SpeedPreset(val value: Float, val label: String)
private data class SubtitleScalePreset(val value: Float, val label: String)

private val SPEED_PRESETS = listOf(
    SpeedPreset(0.5f, "0.5x"),
    SpeedPreset(0.75f, "0.75x"),
    SpeedPreset(1.0f, "1x"),
    SpeedPreset(1.25f, "1.25x"),
    SpeedPreset(1.5f, "1.5x"),
    SpeedPreset(2.0f, "2x"),
)

private val SUBTITLE_SCALE_PRESETS = listOf(
    SubtitleScalePreset(0.8f, "Küçük"),
    SubtitleScalePreset(1.0f, "Normal"),
    SubtitleScalePreset(1.25f, "Büyük"),
    SubtitleScalePreset(1.5f, "Çok Büyük"),
)

@OptIn(UnstableApi::class, ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(
    movie: MovieItemDto,
    initialSourceIndex: Int,
    startPositionSec: Double,
    vm: PlayerViewModel,
    onBack: () -> Unit,
    onCastClick: (sourceIndex: Int, currentPosSec: Int) -> Unit = { _, _ -> },
) {
    val c = bUITheme.Colors
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by vm.UiState.collectAsState()

    val currentMovie by rememberUpdatedState(movie)
    val currentSpeed by rememberUpdatedState(uiState.playbackSpeed)
    val currentOnBack by rememberUpdatedState(onBack)

    var controlsVisible by remember { mutableStateOf(true) }
    var interactionTick by remember { mutableIntStateOf(0) }
    var activeSheet by remember { mutableStateOf<PlayerSettingsTab?>(null) }

    var isPlaying by remember { mutableStateOf(false) }
    var isBuffering by remember { mutableStateOf(false) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var bufferedMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubValueMs by remember { mutableFloatStateOf(0f) }

    var seekFeedbackSide by remember { mutableIntStateOf(0) } // -1 left, 1 right, 0 none
    var seekFeedbackTick by remember { mutableIntStateOf(0) }

    var pendingSeekPositionMs by remember {
        mutableLongStateOf(if (startPositionSec > 1.0) (startPositionSec * 1000.0).toLong() else 0L)
    }
    var hasEverBeenReady by remember { mutableStateOf(false) }
    var playerViewRef by remember { mutableStateOf<PlayerView?>(null) }

    val effectiveSources = remember(movie) { vm.GetEffectiveSources(movie) }
    val activeSource = effectiveSources.getOrNull(uiState.activeSourceIndex)

    // Shared OkHttp DataSource + clean DefaultMediaSourceFactory (no deprecated SingleSampleMediaSource / double subtitles!)
    val okHttpDataSourceFactory = remember(vm.httpClient) {
        OkHttpDataSource.Factory(vm.httpClient)
    }
    val mediaSourceFactory = remember(okHttpDataSourceFactory) {
        DefaultMediaSourceFactory(okHttpDataSourceFactory)
    }

    val loadControl = remember {
        DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                15_000, // minBufferMs
                45_000, // maxBufferMs
                1_500,  // bufferForPlaybackMs (fast start!)
                3_000,  // bufferForPlaybackAfterRebufferMs
            )
            .setBackBuffer(15_000, true)
            .build()
    }

    val trackSelector = remember(context) {
        DefaultTrackSelector(context).apply {
            setParameters(
                buildUponParameters()
                    .setPreferredTextLanguage("tr")
                    .setPreferredAudioLanguage("tr")
                    .setSelectUndeterminedTextLanguage(false),
            )
        }
    }

    val exoPlayer = remember(context, trackSelector, mediaSourceFactory, loadControl) {
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(loadControl)
            .setTrackSelector(trackSelector)
            .setSeekBackIncrementMs(10_000L)
            .setSeekForwardIncrementMs(10_000L)
            .build()
            .apply {
                playWhenReady = true
            }
    }

    val saveCurrentProgress = remember(exoPlayer, vm) {
        {
            if (hasEverBeenReady) {
                val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                val dur = exoPlayer.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: 0L
                if (dur > 0L) {
                    vm.SaveProgress(currentMovie, pos, dur)
                }
            }
        }
    }

    val handleBack = remember(saveCurrentProgress) {
        {
            saveCurrentProgress()
            currentOnBack()
        }
    }

    BackHandler(onBack = handleBack)

    // Lock screen to sensor landscape, hide system bars, keep screen on; restore cleanly on exit
    DisposableEffect(context, view) {
        val activity = context.FindActivity()
        val window = activity?.window
        val previousOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED

        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val insetsController = window?.let { WindowCompat.getInsetsController(it, view) }
        insetsController?.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        insetsController?.hide(WindowInsetsCompat.Type.systemBars())

        onDispose {
            val restoreOrientation = if (previousOrientation == ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE) {
                ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            } else {
                previousOrientation
            }
            activity?.requestedOrientation = restoreOrientation
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            insetsController?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    // Attach ExoPlayer listener, lifecycle pause/save observer, and dispose cleanly with zero leaks
    DisposableEffect(exoPlayer, lifecycleOwner) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                if (playing) {
                    interactionTick++
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    hasEverBeenReady = true
                    val dur = exoPlayer.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: 0L
                    durationMs = dur
                    exoPlayer.playbackParameters = PlaybackParameters(currentSpeed)

                    val targetSeek = pendingSeekPositionMs
                    if (targetSeek > 0L) {
                        val safeTarget = if (dur > 0L) {
                            targetSeek.coerceIn(0L, (dur - 2_000L).coerceAtLeast(0L))
                        } else {
                            targetSeek
                        }
                        exoPlayer.seekTo(safeTarget)
                        pendingSeekPositionMs = 0L
                    }
                }
                if (playbackState == Player.STATE_ENDED) {
                    controlsVisible = true
                    saveCurrentProgress()
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                val hasVideoOverride = trackSelector.parameters.overrides.values.any {
                    it.type == C.TRACK_TYPE_VIDEO
                }
                val parsed = ParseTrackState(tracks, hasVideoOverride)
                vm.UpdateTracks(
                    videoQualities = parsed.videoQualities,
                    audioTracks = parsed.audioTracks,
                    subtitleTracks = parsed.subtitleTracks,
                    selectedQualityId = parsed.selectedQualityId,
                    selectedAudioId = parsed.selectedAudioId,
                    selectedSubtitleId = parsed.selectedSubtitleId,
                )
            }

            override fun onPlayerError(error: PlaybackException) {
                val curPos = exoPlayer.currentPosition
                if (curPos > 1_000L) {
                    pendingSeekPositionMs = curPos
                }
                isBuffering = false
                val recovered = vm.TryNextFallback()
                if (!recovered) {
                    vm.SetError(FormatPlayerError(error))
                    controlsVisible = true
                }
            }
        }

        val lifecycleObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                saveCurrentProgress()
                exoPlayer.pause()
            }
        }

        exoPlayer.addListener(listener)
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)

        onDispose {
            saveCurrentProgress()
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            exoPlayer.removeListener(listener)
            playerViewRef?.player = null
            playerViewRef = null
            exoPlayer.release()
        }
    }

    // Trigger stream resolution on screen entry or movie change
    LaunchedEffect(movie.id, initialSourceIndex) {
        hasEverBeenReady = false
        pendingSeekPositionMs = if (startPositionSec > 1.0) (startPositionSec * 1000.0).toLong() else 0L
        vm.ResolveAndPlay(movie = movie, sourceIndex = initialSourceIndex)
    }

    // Apply playback speed whenever changed
    LaunchedEffect(uiState.playbackSpeed) {
        exoPlayer.playbackParameters = PlaybackParameters(uiState.playbackSpeed)
    }

    // Build and load MediaItem whenever activePlaybackUrl or subtitle fallback changes
    LaunchedEffect(uiState.activePlaybackUrl, uiState.subtitleConfigs.size) {
        val url = uiState.activePlaybackUrl.trim()
        if (url.isEmpty()) {
            exoPlayer.stop()
            exoPlayer.clearMediaItems()
            return@LaunchedEffect
        }

        trackSelector.setParameters(
            trackSelector.buildUponParameters()
                .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
                .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, false)
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                .setPreferredTextLanguage("tr")
                .setPreferredAudioLanguage("tr"),
        )

        val subtitles = uiState.subtitleConfigs
        val defaultSubIndex = FindDefaultSubtitleIndex(subtitles)
        val subtitleConfigs = subtitles.mapIndexed { index, sub ->
            val flags = if (index == defaultSubIndex) {
                C.SELECTION_FLAG_DEFAULT or C.SELECTION_FLAG_AUTOSELECT
            } else {
                0
            }
            MediaItem.SubtitleConfiguration.Builder(Uri.parse(sub.url))
                .setMimeType(MimeTypes.TEXT_VTT)
                .setLanguage(sub.language)
                .setLabel(sub.label)
                .setSelectionFlags(flags)
                .build()
        }

        val mediaItem = MediaItem.Builder()
            .setUri(url)
            .setMimeType(MimeTypes.APPLICATION_M3U8)
            .setSubtitleConfigurations(subtitleConfigs)
            .build()

        isBuffering = true
        exoPlayer.setMediaItem(mediaItem)
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
    }

    // Periodic UI position update + auto-save watch progress every 5 seconds
    LaunchedEffect(exoPlayer, movie.id) {
        var elapsedMs = 0L
        while (true) {
            val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
            val buf = exoPlayer.bufferedPosition.coerceAtLeast(0L)
            val dur = exoPlayer.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: 0L

            if (!isScrubbing) {
                positionMs = pos
            }
            bufferedMs = buf
            durationMs = dur

            delay(500L)
            elapsedMs += 500L
            if (elapsedMs >= 5_000L) {
                elapsedMs = 0L
                if (hasEverBeenReady && dur > 0L) {
                    vm.SaveProgress(currentMovie, pos, dur)
                }
            }
        }
    }

    // Auto-hide controls after 3500ms while playing
    LaunchedEffect(
        controlsVisible,
        isPlaying,
        isScrubbing,
        activeSheet,
        uiState.loading,
        uiState.error,
        interactionTick,
    ) {
        if (
            controlsVisible &&
            isPlaying &&
            !isScrubbing &&
            activeSheet == null &&
            !uiState.loading &&
            uiState.error == null
        ) {
            delay(3_500L)
            controlsVisible = false
        }
    }

    // Auto-clear double-tap seek pill badge
    LaunchedEffect(seekFeedbackTick) {
        if (seekFeedbackSide != 0) {
            delay(700L)
            seekFeedbackSide = 0
        }
    }

    // Auto-clear transient notice message (e.g., fallback switched)
    LaunchedEffect(uiState.noticeMessage) {
        if (uiState.noticeMessage != null) {
            delay(3_000L)
            vm.ClearNotice()
        }
    }

    val seekRelative: (Long) -> Unit = { deltaMs ->
        val dur = exoPlayer.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: Long.MAX_VALUE
        val target = (exoPlayer.currentPosition + deltaMs).coerceIn(0L, dur)
        exoPlayer.seekTo(target)
        positionMs = target
        interactionTick++
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF050505)),
    ) {
        // Native Media3 PlayerView (controls fully disabled; flat bUI overlay handles everything)
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    setBackgroundColor(AndroidColor.BLACK)
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    keepScreenOn = true
                    player = exoPlayer
                    subtitleView?.apply {
                        setApplyEmbeddedStyles(false)
                        setApplyEmbeddedFontSizes(false)
                        setStyle(
                            CaptionStyleCompat(
                                AndroidColor.WHITE,
                                AndroidColor.argb(175, 5, 5, 5),
                                AndroidColor.TRANSPARENT,
                                CaptionStyleCompat.EDGE_TYPE_NONE,
                                AndroidColor.TRANSPARENT,
                                Typeface.DEFAULT_BOLD,
                            ),
                        )
                        setBottomPaddingFraction(0.08f)
                    }
                    playerViewRef = this
                }
            },
            update = { pv ->
                if (pv.player !== exoPlayer) {
                    pv.player = exoPlayer
                }
                pv.subtitleView?.setFractionalTextSize(
                    SubtitleView.DEFAULT_TEXT_SIZE_FRACTION * uiState.subtitleScale,
                )
            },
        )

        // Gesture layer: single-tap toggles overlay, double-tap left/right seeks -10s / +10s
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = {
                            controlsVisible = !controlsVisible
                            if (controlsVisible) {
                                interactionTick++
                            }
                        },
                        onDoubleTap = { offset ->
                            if (uiState.loading || uiState.error != null) return@detectTapGestures
                            val isLeft = offset.x < size.width / 2f
                            if (isLeft) {
                                seekRelative(-10_000L)
                                seekFeedbackSide = -1
                            } else {
                                seekRelative(10_000L)
                                seekFeedbackSide = 1
                            }
                            seekFeedbackTick++
                        },
                    )
                },
        )

        // Flat double-tap seek feedback pill badges
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                contentAlignment = Alignment.Center,
            ) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = seekFeedbackSide == -1,
                    enter = fadeIn(tween(120)),
                    exit = fadeOut(tween(220)),
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(bUIRadius.Pill))
                            .background(Color(0xCC141414))
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = bUIIcons.Replay10,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = "-10 sn",
                            color = Color.White,
                            style = bUITheme.Type.Label.copy(fontSize = 13.sp),
                        )
                    }
                }
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                contentAlignment = Alignment.Center,
            ) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = seekFeedbackSide == 1,
                    enter = fadeIn(tween(120)),
                    exit = fadeOut(tween(220)),
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(bUIRadius.Pill))
                            .background(Color(0xCC141414))
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "+10 sn",
                            color = Color.White,
                            style = bUITheme.Type.Label.copy(fontSize = 13.sp),
                        )
                        Icon(
                            imageVector = bUIIcons.Forward10,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }

        // Minimal clean loading spinner (no "Ara belleğe alınıyor" / technical text!)
        if ((uiState.loading || isBuffering) && uiState.error == null) {
            Box(
                modifier = Modifier.align(Alignment.Center),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(
                    color = c.Accent,
                    strokeWidth = 3.dp,
                    modifier = Modifier.size(42.dp),
                )
            }
        }

        // Flat controls overlay (zero hard borders, zero gradients)
        AnimatedVisibility(
            visible = controlsVisible || uiState.error != null,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(180)),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x7A000000))
                    .displayCutoutPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
            ) {
                // Top bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    bUIIconCircle(
                        icon = bUIIcons.Back,
                        onClick = handleBack,
                        contentDescription = "Geri",
                        sizeDp = 42,
                        iconSizeDp = 20,
                        background = Color(0xCC141414),
                        tint = Color.White,
                    )

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = movie.title,
                            color = Color.White,
                            style = bUITheme.Type.Title,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (activeSource != null) {
                            Text(
                                text = activeSource.label,
                                color = Color(0xFFCCCCCC),
                                style = bUITheme.Type.Caption,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    bUIIconCircle(
                        icon = bUIIcons.Cast,
                        onClick = {
                            interactionTick++
                            exoPlayer.pause()
                            val curSec = (exoPlayer.currentPosition / 1000L).toInt().coerceAtLeast(0)
                            onCastClick(uiState.activeSourceIndex, curSec)
                        },
                        contentDescription = "TV'de Oynat",
                        sizeDp = 42,
                        iconSizeDp = 19,
                        background = Color(0xCC141414),
                        tint = Color.White,
                    )

                    bUIIconCircle(
                        icon = bUIIcons.Settings,
                        onClick = {
                            interactionTick++
                            activeSheet = PlayerSettingsTab.Quality
                        },
                        contentDescription = "Ayarlar",
                        sizeDp = 42,
                        iconSizeDp = 19,
                        background = Color(0xCC141414),
                        tint = Color.White,
                    )
                }

                // Center playback controls or error card
                if (uiState.error != null) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .width(340.dp)
                            .clip(RoundedCornerShape(bUIRadius.Lg))
                            .background(Color(0xEB141414))
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = bUIIcons.Alert,
                            contentDescription = null,
                            tint = Color(0xFFF87171),
                            modifier = Modifier.size(28.dp),
                        )
                        Text(
                            text = uiState.error.orEmpty(),
                            color = Color.White,
                            style = bUITheme.Type.Body,
                            textAlign = TextAlign.Center,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            bUISoftButton(
                                text = "Geri",
                                onClick = handleBack,
                                containerColor = Color(0xFF26262B),
                                contentColor = Color.White,
                            )
                            bUISolidButton(
                                text = "Tekrar Dene",
                                onClick = {
                                    pendingSeekPositionMs = exoPlayer.currentPosition.coerceAtLeast(pendingSeekPositionMs)
                                    vm.ResolveAndPlay(movie, uiState.activeSourceIndex)
                                },
                                leadingIcon = bUIIcons.Refresh,
                            )
                        }
                    }
                } else if (!uiState.loading && !isBuffering) {
                    Row(
                        modifier = Modifier.align(Alignment.Center),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(28.dp),
                    ) {
                        bUIIconCircle(
                            icon = bUIIcons.Replay10,
                            onClick = { seekRelative(-10_000L) },
                            contentDescription = "10 saniye geri",
                            sizeDp = 52,
                            iconSizeDp = 24,
                            background = Color(0xCC141414),
                            tint = Color.White,
                        )
                        bUIIconCircle(
                            icon = if (isPlaying) bUIIcons.Pause else bUIIcons.Play,
                            onClick = {
                                if (exoPlayer.playbackState == Player.STATE_ENDED) {
                                    exoPlayer.seekTo(0L)
                                    exoPlayer.playWhenReady = true
                                } else if (exoPlayer.isPlaying) {
                                    exoPlayer.pause()
                                    saveCurrentProgress()
                                } else {
                                    exoPlayer.play()
                                }
                                interactionTick++
                            },
                            contentDescription = if (isPlaying) "Duraklat" else "Oynat",
                            sizeDp = 68,
                            iconSizeDp = 30,
                            background = c.Accent,
                            tint = c.AccentInk,
                        )
                        bUIIconCircle(
                            icon = bUIIcons.Forward10,
                            onClick = { seekRelative(10_000L) },
                            contentDescription = "10 saniye ileri",
                            sizeDp = 52,
                            iconSizeDp = 24,
                            background = Color(0xCC141414),
                            tint = Color.White,
                        )
                    }
                }

                // Bottom scrubber + timestamps + quick shortcuts
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val safeDurationFloat = durationMs.coerceAtLeast(1L).toFloat()
                    val sliderDisplayValue = if (isScrubbing) {
                        scrubValueMs.coerceIn(0f, safeDurationFloat)
                    } else {
                        positionMs.toFloat().coerceIn(0f, safeDurationFloat)
                    }

                    val playedFraction = if (durationMs > 0L) {
                        (sliderDisplayValue / safeDurationFloat).coerceIn(0f, 1f)
                    } else 0f
                    val bufferedFraction = if (durationMs > 0L) {
                        (bufferedMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                    } else 0f

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(28.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(bUIRadius.Pill))
                                .background(Color(0x52FFFFFF)),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(bufferedFraction)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(bUIRadius.Pill))
                                    .background(Color(0x99FFFFFF)),
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(playedFraction)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(bUIRadius.Pill))
                                    .background(c.Accent),
                            )
                        }
                        Slider(
                            value = sliderDisplayValue,
                            onValueChange = { newVal ->
                                isScrubbing = true
                                scrubValueMs = newVal
                                interactionTick++
                            },
                            onValueChangeFinished = {
                                val targetMs = scrubValueMs.toLong().coerceIn(0L, durationMs.coerceAtLeast(0L))
                                exoPlayer.seekTo(targetMs)
                                positionMs = targetMs
                                isScrubbing = false
                                interactionTick++
                            },
                            enabled = durationMs > 0L,
                            valueRange = 0f..safeDurationFloat,
                            colors = SliderDefaults.colors(
                                thumbColor = c.Accent,
                                activeTrackColor = Color.Transparent,
                                inactiveTrackColor = Color.Transparent,
                                disabledThumbColor = c.Accent.copy(alpha = 0.4f),
                                disabledActiveTrackColor = Color.Transparent,
                                disabledInactiveTrackColor = Color.Transparent,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            val currentTextMs = if (isScrubbing) scrubValueMs.toLong() else positionMs
                            Text(
                                text = "${FormatTimeMs(currentTextMs)} / ${FormatTimeMs(durationMs)}",
                                color = Color.White,
                                style = bUITheme.Type.Label.copy(
                                    fontSize = 13.sp,
                                    fontFeatureSettings = "tnum",
                                ),
                            )
                            if (uiState.playbackSpeed != 1.0f) {
                                bUIBadge(
                                    text = FormatSpeedLabel(uiState.playbackSpeed),
                                    background = Color(0xCC1E1E22),
                                    textColor = Color.White,
                                    modifier = Modifier.clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                    ) {
                                        interactionTick++
                                        activeSheet = PlayerSettingsTab.Speed
                                    },
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            bUISoftButton(
                                text = "Altyazı",
                                onClick = {
                                    interactionTick++
                                    activeSheet = PlayerSettingsTab.Subtitles
                                },
                                leadingIcon = bUIIcons.Subtitles,
                                containerColor = Color(0xCC141414),
                                contentColor = if (uiState.selectedSubtitleId != null) {
                                    Color(0xFFFF6B6B)
                                } else {
                                    Color.White
                                },
                                modifier = Modifier.height(36.dp),
                            )
                            bUISoftButton(
                                text = "Ayarlar",
                                onClick = {
                                    interactionTick++
                                    activeSheet = PlayerSettingsTab.Quality
                                },
                                leadingIcon = bUIIcons.Settings,
                                containerColor = Color(0xCC141414),
                                contentColor = Color.White,
                                modifier = Modifier.height(36.dp),
                            )
                        }
                    }
                }
            }
        }

        // Transient flat notice pill (e.g. seamless fallback recovery notification)
        AnimatedVisibility(
            visible = uiState.noticeMessage != null,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(220)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .displayCutoutPadding()
                .padding(top = 64.dp),
        ) {
            bUIBadge(
                text = uiState.noticeMessage.orEmpty(),
                background = Color(0xE6141414),
                textColor = Color(0xFF4ADE80),
                leadingIcon = bUIIcons.Info,
            )
        }
    }

    // Flat bUIBottomSheetModal settings sheet
    val currentTab = activeSheet
    if (currentTab != null) {
        bUIBottomSheetModal(
            title = "Oynatıcı Ayarları",
            onDismissRequest = { activeSheet = null },
        ) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 12.dp),
            ) {
                items(PlayerSettingsTab.entries) { tab ->
                    bUIChip(
                        text = tab.label,
                        selected = tab == currentTab,
                        onClick = { activeSheet = tab },
                    )
                }
            }

            when (currentTab) {
                PlayerSettingsTab.Quality -> {
                    QualitySettingsContent(
                        qualities = uiState.videoQualities,
                        selectedQualityId = uiState.selectedQualityId,
                        onSelectQuality = { option ->
                            ApplyVideoQualitySelection(trackSelector, exoPlayer.currentTracks, option)
                            vm.UpdateTracks(
                                videoQualities = uiState.videoQualities.map { it.copy(isSelected = it.id == option.id) },
                                audioTracks = uiState.audioTracks,
                                subtitleTracks = uiState.subtitleTracks,
                                selectedQualityId = option.id,
                                selectedAudioId = uiState.selectedAudioId,
                                selectedSubtitleId = uiState.selectedSubtitleId,
                            )
                            activeSheet = null
                        },
                    )
                }

                PlayerSettingsTab.Speed -> {
                    SpeedSettingsContent(
                        selectedSpeed = uiState.playbackSpeed,
                        onSelectSpeed = { speed ->
                            vm.SetPlaybackSpeed(speed)
                            exoPlayer.playbackParameters = PlaybackParameters(speed)
                            activeSheet = null
                        },
                    )
                }

                PlayerSettingsTab.Audio -> {
                    AudioSettingsContent(
                        audioTracks = uiState.audioTracks,
                        selectedAudioId = uiState.selectedAudioId,
                        onSelectAudio = { option ->
                            ApplyAudioTrackSelection(trackSelector, exoPlayer.currentTracks, option)
                            vm.UpdateTracks(
                                videoQualities = uiState.videoQualities,
                                audioTracks = uiState.audioTracks.map { it.copy(isSelected = it.id == option.id) },
                                subtitleTracks = uiState.subtitleTracks,
                                selectedQualityId = uiState.selectedQualityId,
                                selectedAudioId = option.id,
                                selectedSubtitleId = uiState.selectedSubtitleId,
                            )
                            activeSheet = null
                        },
                    )
                }

                PlayerSettingsTab.Subtitles -> {
                    SubtitleSettingsContent(
                        subtitleTracks = uiState.subtitleTracks,
                        selectedSubtitleId = uiState.selectedSubtitleId,
                        subtitleScale = uiState.subtitleScale,
                        onSelectSubtitle = { option ->
                            ApplySubtitleSelection(trackSelector, exoPlayer.currentTracks, option)
                            vm.UpdateTracks(
                                videoQualities = uiState.videoQualities,
                                audioTracks = uiState.audioTracks,
                                subtitleTracks = uiState.subtitleTracks.map { it.copy(isSelected = it.id == option?.id) },
                                selectedQualityId = uiState.selectedQualityId,
                                selectedAudioId = uiState.selectedAudioId,
                                selectedSubtitleId = option?.id,
                            )
                        },
                        onSelectScale = { scale ->
                            vm.SetSubtitleScale(scale)
                        },
                    )
                }

                PlayerSettingsTab.Source -> {
                    SourceSettingsContent(
                        sources = effectiveSources,
                        activeSourceIndex = uiState.activeSourceIndex,
                        onSelectSource = { index ->
                            if (index != uiState.activeSourceIndex) {
                                pendingSeekPositionMs = exoPlayer.currentPosition.coerceAtLeast(pendingSeekPositionMs)
                                saveCurrentProgress()
                                vm.ResolveAndPlay(movie = movie, sourceIndex = index)
                            }
                            activeSheet = null
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun QualitySettingsContent(
    qualities: List<TrackOption>,
    selectedQualityId: String,
    onSelectQuality: (TrackOption) -> Unit,
) {
    val items = remember(qualities) {
        if (qualities.isEmpty()) listOf(PlayerViewModel.DefaultAutoQualityOption(true)) else qualities
    }
    LazyColumn(
        modifier = Modifier.heightIn(max = 210.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        items(items, key = { it.id }) { option ->
            SheetOptionRow(
                label = option.label,
                subLabel = option.subLabel,
                selected = option.id == selectedQualityId,
                onClick = { onSelectQuality(option) },
            )
        }
    }
}

@Composable
private fun SpeedSettingsContent(
    selectedSpeed: Float,
    onSelectSpeed: (Float) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.heightIn(max = 210.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        items(SPEED_PRESETS, key = { it.value }) { preset ->
            val selected = kotlin.math.abs(selectedSpeed - preset.value) < 0.01f
            SheetOptionRow(
                label = preset.label,
                subLabel = if (preset.value == 1.0f) "Varsayılan hız" else "",
                selected = selected,
                onClick = { onSelectSpeed(preset.value) },
            )
        }
    }
}

@Composable
private fun AudioSettingsContent(
    audioTracks: List<TrackOption>,
    selectedAudioId: String?,
    onSelectAudio: (TrackOption) -> Unit,
) {
    val c = bUITheme.Colors
    if (audioTracks.isEmpty()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(bUIRadius.Md))
                .background(c.Surface2)
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = bUIIcons.Headphones,
                contentDescription = null,
                tint = c.TextMuted,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = "Bu kaynakta ek ses veya dublaj kanalı bulunmuyor.",
                color = c.TextMuted,
                style = bUITheme.Type.Body,
            )
        }
        return
    }

    LazyColumn(
        modifier = Modifier.heightIn(max = 210.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        items(audioTracks, key = { it.id }) { option ->
            SheetOptionRow(
                label = option.label,
                subLabel = option.subLabel,
                selected = option.id == selectedAudioId || (selectedAudioId == null && option.isSelected),
                onClick = { onSelectAudio(option) },
            )
        }
    }
}

@Composable
private fun SubtitleSettingsContent(
    subtitleTracks: List<TrackOption>,
    selectedSubtitleId: String?,
    subtitleScale: Float,
    onSelectSubtitle: (TrackOption?) -> Unit,
    onSelectScale: (Float) -> Unit,
) {
    val c = bUITheme.Colors
    LazyColumn(
        modifier = Modifier.heightIn(max = 220.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        item(key = "__subtitle_off__") {
            SheetOptionRow(
                label = "Kapalı",
                subLabel = "Altyazıları gizle",
                selected = selectedSubtitleId == null,
                onClick = { onSelectSubtitle(null) },
            )
        }

        items(subtitleTracks, key = { it.id }) { option ->
            SheetOptionRow(
                label = option.label,
                subLabel = option.subLabel,
                selected = option.id == selectedSubtitleId,
                onClick = { onSelectSubtitle(option) },
            )
        }

        item(key = "__subtitle_scale_header__") {
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Altyazı Boyutu",
                color = c.TextMuted,
                style = bUITheme.Type.Label,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }

        item(key = "__subtitle_scale_chips__") {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 4.dp),
            ) {
                items(SUBTITLE_SCALE_PRESETS, key = { it.value }) { preset ->
                    val selected = kotlin.math.abs(subtitleScale - preset.value) < 0.05f
                    bUIChip(
                        text = "${preset.label} ${FormatScalePercent(preset.value)}",
                        selected = selected,
                        onClick = { onSelectScale(preset.value) },
                    )
                }
            }
        }
    }
}

@Composable
private fun SourceSettingsContent(
    sources: List<VideoSourceOption>,
    activeSourceIndex: Int,
    onSelectSource: (Int) -> Unit,
) {
    val c = bUITheme.Colors
    LazyColumn(
        modifier = Modifier.heightIn(max = 220.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        itemsIndexed(sources, key = { index, item -> "${index}_${item.id}" }) { index, source ->
            val selected = index == activeSourceIndex
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(bUIRadius.Md))
                    .background(if (selected) c.AccentSoft else c.Surface2)
                    .clickable { onSelectSource(index) }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = bUIIcons.Film,
                        contentDescription = null,
                        tint = if (selected) c.AccentText else c.TextMuted,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = source.label,
                        color = if (selected) c.AccentText else c.TextPrimary,
                        style = bUITheme.Type.Body.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (selected) {
                    Icon(
                        imageVector = bUIIcons.Check,
                        contentDescription = null,
                        tint = c.AccentText,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SheetOptionRow(
    label: String,
    subLabel: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val c = bUITheme.Colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bUIRadius.Md))
            .background(if (selected) c.AccentSoft else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                color = if (selected) c.AccentText else c.TextPrimary,
                style = bUITheme.Type.Body.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subLabel.isNotBlank()) {
                Text(
                    text = subLabel,
                    color = c.TextMuted,
                    style = bUITheme.Type.Caption,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (selected) {
            Icon(
                imageVector = bUIIcons.Check,
                contentDescription = null,
                tint = c.AccentText,
                modifier = Modifier.size(17.dp),
            )
        }
    }
}

private data class ParsedTrackState(
    val videoQualities: List<TrackOption>,
    val audioTracks: List<TrackOption>,
    val subtitleTracks: List<TrackOption>,
    val selectedQualityId: String,
    val selectedAudioId: String?,
    val selectedSubtitleId: String?,
)

@OptIn(UnstableApi::class)
private fun ParseTrackState(
    tracks: Tracks,
    hasVideoOverride: Boolean,
): ParsedTrackState {
    data class VideoEntry(val height: Int, val bitrate: Int, val option: TrackOption)

    val videoEntries = ArrayList<VideoEntry>()
    val audioTracks = ArrayList<TrackOption>()
    val subtitleTracks = ArrayList<TrackOption>()

    var selectedAudioId: String? = null
    var selectedSubtitleId: String? = null

    val groups = tracks.groups
    for (groupIndex in groups.indices) {
        val group = groups[groupIndex]
        if (!group.isSupported) continue

        when (group.type) {
            C.TRACK_TYPE_VIDEO -> {
                for (trackIndex in 0 until group.length) {
                    if (!group.isTrackSupported(trackIndex)) continue
                    val format = group.getTrackFormat(trackIndex)
                    val id = "$groupIndex:$trackIndex"
                    val label = if (format.height > 0) "${format.height}p" else "Video ${trackIndex + 1}"
                    val subLabel = FormatBitrate(format.bitrate)
                    videoEntries.add(
                        VideoEntry(
                            height = format.height,
                            bitrate = format.bitrate,
                            option = TrackOption(
                                id = id,
                                label = label,
                                subLabel = subLabel,
                                groupIndex = groupIndex,
                                trackIndex = trackIndex,
                                isSelected = group.isTrackSelected(trackIndex),
                            ),
                        ),
                    )
                }
            }

            C.TRACK_TYPE_AUDIO -> {
                for (trackIndex in 0 until group.length) {
                    if (!group.isTrackSupported(trackIndex)) continue
                    val format = group.getTrackFormat(trackIndex)
                    val id = "$groupIndex:$trackIndex"
                    val isSelected = group.isTrackSelected(trackIndex)
                    if (isSelected) selectedAudioId = id
                    audioTracks.add(
                        TrackOption(
                            id = id,
                            label = FormatAudioLabel(format, audioTracks.size + 1),
                            subLabel = FormatAudioChannels(format.channelCount),
                            groupIndex = groupIndex,
                            trackIndex = trackIndex,
                            isSelected = isSelected,
                        ),
                    )
                }
            }

            C.TRACK_TYPE_TEXT -> {
                for (trackIndex in 0 until group.length) {
                    if (!group.isTrackSupported(trackIndex)) continue
                    val format = group.getTrackFormat(trackIndex)
                    val id = "$groupIndex:$trackIndex"
                    val isSelected = group.isTrackSelected(trackIndex)
                    if (isSelected) selectedSubtitleId = id
                    subtitleTracks.add(
                        TrackOption(
                            id = id,
                            label = FormatSubtitleLabel(format, subtitleTracks.size + 1),
                            subLabel = format.language?.uppercase(Locale.ROOT).orEmpty(),
                            groupIndex = groupIndex,
                            trackIndex = trackIndex,
                            isSelected = isSelected,
                        ),
                    )
                }
            }
        }
    }

    val sortedVideos = videoEntries
        .sortedWith(compareByDescending<VideoEntry> { it.height }.thenByDescending { it.bitrate })
        .distinctBy { if (it.height > 0) "h_${it.height}" else it.option.id }
        .map { it.option }

    val selectedVideo = sortedVideos.firstOrNull { it.isSelected }
    val selectedQualityId = if (hasVideoOverride && selectedVideo != null) {
        selectedVideo.id
    } else {
        PlayerViewModel.AUTO_QUALITY_ID
    }
    val hasExplicitQuality = selectedQualityId != PlayerViewModel.AUTO_QUALITY_ID
    val qualityList = buildList {
        add(PlayerViewModel.DefaultAutoQualityOption(selected = !hasExplicitQuality))
        addAll(sortedVideos.map { it.copy(isSelected = hasExplicitQuality && it.id == selectedQualityId) })
    }

    return ParsedTrackState(
        videoQualities = qualityList,
        audioTracks = audioTracks,
        subtitleTracks = subtitleTracks,
        selectedQualityId = selectedQualityId,
        selectedAudioId = selectedAudioId,
        selectedSubtitleId = selectedSubtitleId,
    )
}

@OptIn(UnstableApi::class)
private fun ApplyVideoQualitySelection(
    trackSelector: DefaultTrackSelector,
    tracks: Tracks,
    option: TrackOption,
) {
    val builder = trackSelector.buildUponParameters()
    if (option.id == PlayerViewModel.AUTO_QUALITY_ID || option.groupIndex < 0) {
        builder.clearOverridesOfType(C.TRACK_TYPE_VIDEO)
        builder.setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, false)
    } else {
        val group = tracks.groups.getOrNull(option.groupIndex) ?: return
        builder.setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, false)
        builder.clearOverridesOfType(C.TRACK_TYPE_VIDEO)
        builder.setOverrideForType(
            TrackSelectionOverride(group.mediaTrackGroup, listOf(option.trackIndex)),
        )
    }
    trackSelector.setParameters(builder)
}

@OptIn(UnstableApi::class)
private fun ApplyAudioTrackSelection(
    trackSelector: DefaultTrackSelector,
    tracks: Tracks,
    option: TrackOption,
) {
    val group = tracks.groups.getOrNull(option.groupIndex) ?: return
    val builder = trackSelector.buildUponParameters()
        .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
        .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
        .setOverrideForType(
            TrackSelectionOverride(group.mediaTrackGroup, listOf(option.trackIndex)),
        )
    trackSelector.setParameters(builder)
}

@OptIn(UnstableApi::class)
private fun ApplySubtitleSelection(
    trackSelector: DefaultTrackSelector,
    tracks: Tracks,
    option: TrackOption?,
) {
    val builder = trackSelector.buildUponParameters()
    if (option == null || option.groupIndex < 0) {
        builder.clearOverridesOfType(C.TRACK_TYPE_TEXT)
        builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
    } else {
        val group = tracks.groups.getOrNull(option.groupIndex) ?: return
        builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
        builder.clearOverridesOfType(C.TRACK_TYPE_TEXT)
        builder.setOverrideForType(
            TrackSelectionOverride(group.mediaTrackGroup, listOf(option.trackIndex)),
        )
    }
    trackSelector.setParameters(builder)
}

private fun FindDefaultSubtitleIndex(subtitles: List<ResolvedSubtitle>): Int {
    if (subtitles.isEmpty()) return -1
    val trIndex = subtitles.indexOfFirst { it.language == "tr" }
    if (trIndex >= 0) return trIndex
    return subtitles.indexOfFirst { it.isDefault }
}

private fun FormatAudioLabel(format: Format, fallbackNumber: Int): String {
    val rawLabel = format.label?.trim().orEmpty()
    if (rawLabel.isNotEmpty()) return rawLabel
    val lang = format.language?.lowercase(Locale.ROOT).orEmpty()
    return when {
        lang == "tr" || lang == "tur" -> "Türkçe"
        lang == "en" || lang == "eng" -> "İngilizce"
        lang == "de" || lang == "deu" || lang == "ger" -> "Almanca"
        lang == "fr" || lang == "fra" || lang == "fre" -> "Fransızca"
        lang == "es" || lang == "spa" -> "İspanyolca"
        lang == "it" || lang == "ita" -> "İtalyanca"
        lang == "ru" || lang == "rus" -> "Rusça"
        lang == "ja" || lang == "jpn" -> "Japonca"
        lang == "ko" || lang == "kor" -> "Korece"
        lang.isNotEmpty() && lang != "und" -> lang.uppercase(Locale.ROOT)
        else -> "Ses Kanalı $fallbackNumber"
    }
}

private fun FormatAudioChannels(channelCount: Int): String = when {
    channelCount <= 0 -> ""
    channelCount == 1 -> "Mono"
    channelCount == 2 -> "Stereo"
    channelCount == 6 -> "5.1 Surround"
    channelCount == 8 -> "7.1 Surround"
    else -> "$channelCount Kanal"
}

private fun FormatSubtitleLabel(format: Format, fallbackNumber: Int): String {
    val rawLabel = format.label?.trim().orEmpty()
    if (rawLabel.isNotEmpty()) return rawLabel
    val lang = format.language?.lowercase(Locale.ROOT).orEmpty()
    return when {
        lang == "tr" || lang == "tur" -> "Türkçe"
        lang == "en" || lang == "eng" -> "İngilizce"
        lang == "de" || lang == "deu" || lang == "ger" -> "Almanca"
        lang == "fr" || lang == "fra" || lang == "fre" -> "Fransızca"
        lang == "es" || lang == "spa" -> "İspanyolca"
        lang.isNotEmpty() && lang != "und" -> lang.uppercase(Locale.ROOT)
        else -> "Altyazı $fallbackNumber"
    }
}

private fun FormatBitrate(bitrate: Int): String {
    if (bitrate <= 0) return ""
    val mbps = bitrate / 1_000_000.0
    return if (mbps >= 1.0) {
        String.format(Locale.US, "%.1f Mbps", mbps)
    } else {
        "${bitrate / 1000} kbps"
    }
}

private fun FormatTimeMs(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}

private fun FormatSpeedLabel(speed: Float): String {
    val match = SPEED_PRESETS.firstOrNull { kotlin.math.abs(it.value - speed) < 0.01f }
    return match?.label ?: String.format(Locale.US, "%.2fx", speed)
}

private fun FormatScalePercent(scale: Float): String = "${(scale * 100f).toInt()}%"

private fun FormatPlayerError(error: PlaybackException): String = when (error.errorCode) {
    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
    -> "Bağlantı zaman aşımına uğradı. İnternet bağlantınızı kontrol edin."
    PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> "Yayın sunucusu geçerli yanıt vermedi."
    PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
    PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
    -> "Yayın akışı okunamadı."
    PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
    PlaybackException.ERROR_CODE_DECODING_FAILED,
    -> "Video çözücü başlatılamadı."
    else -> error.message?.takeIf { it.isNotBlank() } ?: "Video oynatılamadı."
}

private tailrec fun Context.FindActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.FindActivity()
    else -> null
}
