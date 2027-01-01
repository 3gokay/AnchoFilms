package tr.rascal.films.bUI

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Smooth cinematic OLED boot splash using NgeticModern brand font. */
@Composable
fun bUIBootSplash(onFinished: () -> Unit) {
    val c = bUITheme.Colors
    val currentOnFinished by rememberUpdatedState(onFinished)
    var completed by remember { mutableStateOf(false) }

    val anchoAlpha = remember { Animatable(0f) }
    val anchoOffsetX = remember { Animatable(-28f) }
    val filmsAlpha = remember { Animatable(0f) }
    val filmsOffsetX = remember { Animatable(28f) }
    val brandScale = remember { Animatable(0.90f) }
    val barProgress = remember { Animatable(0f) }
    val smoothEase = remember { CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }

    fun finishOnce() {
        if (!completed) {
            completed = true
            currentOnFinished()
        }
    }

    LaunchedEffect(Unit) {
        coroutineScope {
            launch {
                anchoAlpha.animateTo(1f, tween(420, easing = smoothEase))
            }
            launch {
                anchoOffsetX.animateTo(0f, tween(520, easing = smoothEase))
            }
            launch {
                delay(110)
                filmsAlpha.animateTo(1f, tween(440, easing = smoothEase))
            }
            launch {
                delay(110)
                filmsOffsetX.animateTo(0f, tween(520, easing = smoothEase))
            }
            launch {
                brandScale.animateTo(
                    1f,
                    spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
                )
            }
            launch {
                delay(180)
                barProgress.animateTo(1f, tween(980, easing = smoothEase))
            }
        }
        delay(220)
        finishOnce()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(c.Background)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = ::finishOnce,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.graphicsLayer {
                scaleX = brandScale.value
                scaleY = brandScale.value
            },
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Ancho",
                    color = c.TextPrimary,
                    fontFamily = bUIBrandFont,
                    fontSize = 42.sp,
                    letterSpacing = 0.4.sp,
                    modifier = Modifier.graphicsLayer {
                        alpha = anchoAlpha.value
                        translationX = anchoOffsetX.value
                    },
                )
                Text(
                    text = "Films",
                    color = c.Accent,
                    fontFamily = bUIBrandFont,
                    fontSize = 42.sp,
                    letterSpacing = 0.4.sp,
                    modifier = Modifier.graphicsLayer {
                        alpha = filmsAlpha.value
                        translationX = filmsOffsetX.value
                    },
                )
            }
            Spacer(Modifier.height(18.dp))
            Box(
                modifier = Modifier
                    .width(96.dp)
                    .height(2.5.dp)
                    .clip(RoundedCornerShape(bUIRadius.Pill))
                    .background(c.Surface2),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(barProgress.value)
                        .clip(RoundedCornerShape(bUIRadius.Pill))
                        .background(c.Accent),
                )
            }
        }
    }
}
