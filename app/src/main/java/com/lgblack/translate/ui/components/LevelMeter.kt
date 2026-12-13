package com.lgblack.translate.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.lgblack.translate.audio.AudioLevel
import com.lgblack.translate.ui.theme.LGColors
import kotlinx.coroutines.delay

/**
 * Segmented horizontal level meter driven by real AudioRecord RMS (dBFS) with a
 * peak-hold marker that decays over ~1 s.
 */
@Composable
fun LevelMeter(level: AudioLevel, active: Boolean, modifier: Modifier = Modifier, segments: Int = 32) {
    val target = if (active) level.normalized else 0f
    val animated by animateFloatAsState(target, spring(stiffness = Spring.StiffnessMediumLow), label = "meter")

    var peakHold by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(level, active) {
        val p = if (active) level.normalizedPeak else 0f
        if (p > peakHold) peakHold = p
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(50)
            peakHold = (peakHold - 0.02f).coerceAtLeast(0f)
        }
    }

    Canvas(
        modifier
            .fillMaxWidth()
            .height(28.dp)
            .semantics { contentDescription = "Level audio ${"%.0f".format(level.rmsDbfs)} dBFS" }
    ) {
        val gap = 3.dp.toPx()
        val segW = (size.width - gap * (segments - 1)) / segments
        val lit = (animated * segments).toInt()
        for (i in 0 until segments) {
            val frac = i / segments.toFloat()
            val onColor = when {
                frac > 0.85f -> LGColors.Red
                frac > 0.65f -> LGColors.Amber
                else -> LGColors.Green
            }
            drawRoundRect(
                color = if (i < lit) onColor else LGColors.SurfaceHighest,
                topLeft = Offset(i * (segW + gap), 0f),
                size = Size(segW, size.height),
                cornerRadius = CornerRadius(3.dp.toPx()),
            )
        }
        if (peakHold > 0.01f) {
            val x = (peakHold * size.width).coerceAtMost(size.width - 2.dp.toPx())
            drawRect(LGColors.TextPrimary, Offset(x, 0f), Size(2.dp.toPx(), size.height))
        }
    }
}
