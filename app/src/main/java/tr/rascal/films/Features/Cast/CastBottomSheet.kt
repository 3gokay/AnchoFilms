package tr.rascal.films.Features.Cast

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import tr.rascal.films.bUI.*
import tr.rascal.films.Core.Cast.DlnaCastManager
import tr.rascal.films.Core.Cast.DlnaDevice
import tr.rascal.films.Core.Network.MovieItemDto
import tr.rascal.films.Core.Stream.LocalLinkRefresher
import tr.rascal.films.Core.Stream.LocalStreamExtractor
import tr.rascal.films.Core.Stream.LocalStreamProxyServer

/** Sleek flat bUI sheet for discovering Wi-Fi Smart TVs (DLNA/UPnP) & casting live MPEG-TS. */
@Composable
fun CastBottomSheet(
    movie: MovieItemDto,
    startPositionSec: Int,
    sourceIndex: Int,
    extractor: LocalStreamExtractor,
    refresher: LocalLinkRefresher,
    proxy: LocalStreamProxyServer,
    castManager: DlnaCastManager,
    onDismiss: () -> Unit,
) {
    val c = bUITheme.Colors
    val st by castManager.State.collectAsState()
    val scope = rememberCoroutineScope()
    var localError by remember { mutableStateOf("") }
    var resolving by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (st.devices.isEmpty() && st.activeDevice == null) {
            castManager.DiscoverDevices()
        }
    }

    fun CastToDevice(device: DlnaDevice) {
        scope.launch {
            localError = ""
            resolving = true
            try {
                val src = movie.sources.getOrNull(sourceIndex)
                val tokenOrUrl = src?.tokenOrUrl ?: movie.primaryIframeSrc
                if (tokenOrUrl.isBlank()) {
                    localError = "Bu film için yayın kaynağı bulunamadı."
                    return@launch
                }
                val isRaw = src?.isRawUrl ?: (tokenOrUrl.startsWith("http") || tokenOrUrl.startsWith("//"))
                val (manifestUrl, referer) = if (isRaw) {
                    val ex = extractor.Extract(tokenOrUrl).getOrNull()
                    if (ex != null && ex.masterUrl.isNotBlank()) {
                        ex.masterUrl to ex.embedOrigin
                    } else {
                        val refreshed = refresher.TryAutoRefresh(
                            movieId = movie.id,
                            slug = movie.slug,
                            failedUrl = tokenOrUrl,
                        ).getOrElse {
                            localError = it.message ?: "Yayın hazırlanamadı."
                            return@launch
                        }
                        refreshed.masterUrl.ifBlank { refreshed.proxiedMasterUrl } to refreshed.embedOrigin
                    }
                } else {
                    val refreshed = refresher.TryAutoRefresh(
                        movieId = movie.id,
                        slug = movie.slug,
                        failedUrl = tokenOrUrl,
                    ).getOrElse {
                        localError = it.message ?: "Yayın hazırlanamadı."
                        return@launch
                    }
                    refreshed.masterUrl.ifBlank { refreshed.proxiedMasterUrl } to refreshed.embedOrigin
                }
                val dlnaUrl = proxy.BuildDlnaStreamUrl(manifestUrl, referer, startPositionSec)
                castManager.CastStream(
                    device = device,
                    streamUrl = dlnaUrl,
                    title = movie.title,
                    manifestUrl = manifestUrl,
                    referer = referer,
                    startSec = startPositionSec,
                )
            } finally {
                resolving = false
            }
        }
    }

    bUIBottomSheetModal(
        title = "TV'de Oynat",
        onDismissRequest = onDismiss,
    ) {
        val active = st.activeDevice
        if (active != null) {
            bUICard(background = c.Surface2, padding = PaddingValues(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(bUIIcons.Cast, contentDescription = null, tint = c.AccentText, modifier = Modifier.size(20.dp))
                        Column(Modifier.weight(1f)) {
                            Text(active.name, color = c.TextPrimary, style = bUITheme.Type.Title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(st.castingTitle.ifBlank { movie.title }, color = c.TextMuted, style = bUITheme.Type.Caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    bUIBadge(
                        text = if (st.isPlaying) "Oynuyor" else "Duraklatıldı",
                        background = c.OkSoft,
                        textColor = c.OkText,
                    )
                }

                Spacer(Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    bUISoftButton(
                        text = "Ses -",
                        onClick = { scope.launch { castManager.AdjustVolume(-10) } },
                        modifier = Modifier.weight(1f),
                    )
                    bUISolidButton(
                        text = if (st.isPlaying) "Duraklat" else "Oynat",
                        onClick = { scope.launch { castManager.TogglePlayPause() } },
                        modifier = Modifier.weight(1.3f),
                    )
                    bUISoftButton(
                        text = "Ses +",
                        onClick = { scope.launch { castManager.AdjustVolume(10) } },
                        modifier = Modifier.weight(1f),
                    )
                }

                Spacer(Modifier.height(10.dp))

                bUISoftButton(
                    text = "TV Yayınını Durdur",
                    onClick = { scope.launch { castManager.StopCasting() } },
                    containerColor = c.DangerSoft,
                    contentColor = c.DangerText,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(Modifier.height(10.dp))
        }

        if (localError.isNotBlank() || st.error.isNotBlank()) {
            bUICard(background = c.DangerSoft, padding = PaddingValues(12.dp)) {
                Text(localError.ifBlank { st.error }, color = c.DangerText, style = bUITheme.Type.Caption)
            }
            Spacer(Modifier.height(10.dp))
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Aynı Wi-Fi'daki Cihazlar", color = c.TextMuted, style = bUITheme.Type.Label)
            if (st.scanning || resolving || st.busy) {
                CircularProgressIndicator(color = c.Accent, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
            } else {
                bUISoftButton(
                    text = "Yenile",
                    leadingIcon = bUIIcons.Refresh,
                    onClick = { scope.launch { castManager.DiscoverDevices() } },
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        if (st.devices.isEmpty() && !st.scanning) {
            bUICard(background = c.Surface2, padding = PaddingValues(14.dp)) {
                Text("Aynı ağda TV bulunamadı.", color = c.TextPrimary, style = bUITheme.Type.Body)
                Spacer(Modifier.height(4.dp))
                Text("TV'nin açık ve telefonla aynı Wi-Fi ağında olduğundan emin olup Yenile'ye basın.", color = c.TextMuted, style = bUITheme.Type.Caption)
            }
        } else {
            LazyColumn(
                modifier = Modifier.heightIn(max = 220.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(st.devices, key = { it.id }) { dev ->
                    val isCurrent = st.activeDevice?.id == dev.id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(bUIRadius.Md))
                            .background(if (isCurrent) c.AccentSoft else c.Surface2)
                            .clickable(enabled = !resolving && !st.busy) { CastToDevice(dev) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                bUIIcons.Cast,
                                contentDescription = null,
                                tint = if (isCurrent) c.AccentText else c.TextMuted,
                                modifier = Modifier.size(18.dp),
                            )
                            Column(Modifier.weight(1f)) {
                                Text(dev.name, color = if (isCurrent) c.AccentText else c.TextPrimary, style = bUITheme.Type.Body.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(dev.host, color = c.TextMuted, style = bUITheme.Type.Caption)
                            }
                        }
                        if (isCurrent) {
                            Icon(bUIIcons.Check, contentDescription = null, tint = c.AccentText, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}
