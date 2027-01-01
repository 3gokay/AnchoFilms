package tr.rascal.films.Features.Profile

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import tr.rascal.films.bUI.bUICard
import tr.rascal.films.bUI.bUIChip
import tr.rascal.films.bUI.bUIIcons
import tr.rascal.films.bUI.bUITheme

private val SpeedOptions = listOf(
    0.75f to "0.75x",
    1.0f to "1x",
    1.25f to "1.25x",
    1.5f to "1.5x",
    2.0f to "2x",
)

private val SubtitleScaleOptions = listOf(
    0.85f to "Küçük",
    1.0f to "Normal",
    1.25f to "Büyük",
    1.5f to "Çok Büyük",
)

@Composable
fun ProfileScreen(
    viewModel: ProfileViewModel,
    modifier: Modifier = Modifier,
) {
    val c = bUITheme.Colors
    val st by viewModel.State.collectAsState()

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(c.Background),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 14.dp,
            bottom = 112.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "header") {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Ayarlar",
                    color = c.TextPrimary,
                    style = bUITheme.Type.DisplayMd,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Oynatma tercihleri",
                    color = c.TextMuted,
                    style = bUITheme.Type.Body,
                )
            }
        }

        item(key = "playback_section") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel("Oynatma")
                bUICard(padding = PaddingValues(14.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = bUIIcons.Sliders,
                            contentDescription = null,
                            tint = c.TextMuted,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Varsayılan Oynatma Hızı",
                            color = c.TextSecondary,
                            style = bUITheme.Type.Label,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SpeedOptions.forEach { (speed, label) ->
                            bUIChip(
                                text = label,
                                selected = abs(st.playbackSpeed - speed) < 0.01f,
                                onClick = { viewModel.SetPlaybackSpeed(speed) },
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = bUIIcons.Subtitles,
                            contentDescription = null,
                            tint = c.TextMuted,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Altyazı Boyutu",
                            color = c.TextSecondary,
                            style = bUITheme.Type.Label,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SubtitleScaleOptions.forEach { (scale, label) ->
                            bUIChip(
                                text = label,
                                selected = abs(st.subtitleScale - scale) < 0.01f,
                                onClick = { viewModel.SetSubtitleScale(scale) },
                            )
                        }
                    }
                }
            }
        }

        item(key = "footer") {
            Text(
                text = "AnchoFilms",
                color = c.TextDim,
                style = bUITheme.Type.Caption,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 4.dp),
            )
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        color = bUITheme.Colors.TextMuted,
        style = bUITheme.Type.Label.copy(letterSpacing = 0.3.sp),
        modifier = Modifier.padding(horizontal = 4.dp),
    )
}
