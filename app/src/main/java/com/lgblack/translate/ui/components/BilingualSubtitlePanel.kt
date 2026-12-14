package com.lgblack.translate.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lgblack.translate.subtitle.SubtitleLine
import com.lgblack.translate.subtitle.SubtitlePosition
import com.lgblack.translate.subtitle.SubtitleStyle
import com.lgblack.translate.ui.theme.LGColors

/**
 * Renders an English line above its Indonesian translation using [SubtitleStyle].
 * Used by Live Translate (real data, later milestones) and Settings (style preview).
 */
@Composable
fun BilingualSubtitle(
    source: String,
    translated: String,
    style: SubtitleStyle,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color.Black.copy(alpha = style.backgroundOpacity))
            .padding(horizontal = 24.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (style.showSource && source.isNotBlank()) {
            AnimatedContent(source, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "src") {
                Text(
                    it,
                    fontSize = style.sourceFontSp.sp,
                    lineHeight = (style.sourceFontSp * 1.25f).sp,
                    color = LGColors.TextSecondary,
                    textAlign = TextAlign.Center,
                )
            }
        }
        AnimatedContent(translated, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "dst") {
            Text(
                it,
                fontSize = style.translatedFontSp.sp,
                lineHeight = (style.translatedFontSp * 1.25f).sp,
                fontWeight = FontWeight.SemiBold,
                color = LGColors.TextPrimary,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** Places a subtitle inside a stage area according to [SubtitleStyle.position]. */
@Composable
fun SubtitleStage(
    style: SubtitleStyle,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val alignment = when (style.position) {
        SubtitlePosition.TOP -> Alignment.TopCenter
        SubtitlePosition.CENTER -> Alignment.Center
        SubtitlePosition.BOTTOM -> Alignment.BottomCenter
    }
    Box(modifier.padding(20.dp), contentAlignment = alignment) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { content() }
    }
}

/**
 * The latest line (full size) with the line before it above, smaller and dimmed, when it was
 * said shortly before. In quick exchanges each character's sentence is its own line and the
 * previous one would otherwise vanish before it could be read.
 */
@Composable
fun RecentSubtitles(
    lines: List<SubtitleLine>,
    style: SubtitleStyle,
    modifier: Modifier = Modifier,
    previousWindowMillis: Long = 10_000,
) {
    val latest = lines.firstOrNull() ?: return
    val previous = lines.getOrNull(1)?.takeIf {
        latest.timestampMillis - it.timestampMillis in 0..previousWindowMillis
    }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (previous != null) {
            Text(
                previous.displayTranslation(),
                fontSize = (style.translatedFontSp * 0.62f).sp,
                lineHeight = (style.translatedFontSp * 0.62f * 1.25f).sp,
                color = LGColors.TextSecondary,
                textAlign = TextAlign.Center,
                maxLines = 2,
                modifier = Modifier
                    .alpha(0.7f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.Black.copy(alpha = style.backgroundOpacity * 0.6f))
                    .padding(horizontal = 16.dp, vertical = 6.dp),
            )
        }
        BilingualSubtitle(latest.source, latest.displayTranslation(), style)
    }
}

private fun SubtitleLine.displayTranslation(): String = when {
    translated != null -> translated
    translationFailed -> "(terjemahan gagal)"
    else -> "…"
}
