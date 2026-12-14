package com.lgblack.translate.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lgblack.translate.audio.CaptureState
import com.lgblack.translate.session.PipelineState
import com.lgblack.translate.settings.AppSettings
import com.lgblack.translate.ui.LocalAppContainer
import com.lgblack.translate.ui.MicPermissionState
import com.lgblack.translate.ui.components.RecentSubtitles
import com.lgblack.translate.ui.components.SubtitleStage
import com.lgblack.translate.ui.findActivity
import com.lgblack.translate.ui.theme.LGColors
import kotlinx.coroutines.delay

/** Font size multiplier in full-screen mode, relative to the user's subtitle style. */
private const val FULLSCREEN_SCALE = 1.3f

/**
 * Subtitles only, on black, edge to edge: no navigation rail, no controls, no system bars.
 * Tap anywhere to show Start/Stop and the exit button for a few seconds; Back also exits.
 */
@Composable
fun FullscreenSubtitleScreen(permission: MicPermissionState, onExit: () -> Unit) {
    val c = LocalAppContainer.current
    val view = LocalView.current
    val settings by c.settings.settings.collectAsStateWithLifecycle(AppSettings())
    // On-screen lines disappear a few seconds after they were shown (SubtitleAutoHide);
    // the full history is only needed to tell "nothing yet" from "line already hidden".
    val lines by c.onScreen.collectAsStateWithLifecycle()
    val allLines by c.history.lines.collectAsStateWithLifecycle()
    val partial by c.session.pipeline.partialText.collectAsStateWithLifecycle()
    val capture by c.audioEngine.state.collectAsStateWithLifecycle()
    val pipelineState by c.session.state.collectAsStateWithLifecycle()
    val running = capture is CaptureState.Running || capture is CaptureState.Starting

    // Hide status + navigation bars while in full screen; a swipe from the edge shows them briefly.
    DisposableEffect(Unit) {
        val window = view.context.findActivity()?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { controller?.show(WindowInsetsCompat.Type.systemBars()) }
    }
    BackHandler(onBack = onExit)

    var controlsVisible by remember { mutableStateOf(!running) }
    var touch by remember { mutableIntStateOf(0) }
    LaunchedEffect(controlsVisible, touch, running) {
        if (controlsVisible && running) {
            delay(4_000)
            controlsVisible = false
        }
    }

    val style = settings.subtitleStyle.let {
        it.copy(
            sourceFontSp = (it.sourceFontSp * FULLSCREEN_SCALE).toInt(),
            translatedFontSp = (it.translatedFontSp * FULLSCREEN_SCALE).toInt(),
        )
    }
    val latest = lines.firstOrNull()

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                controlsVisible = !controlsVisible
                touch++
            }
    ) {
        if (partial.isNotBlank() && settings.subtitleStyle.showSource) {
            Text(
                partial,
                style = MaterialTheme.typography.headlineSmall,
                fontStyle = FontStyle.Italic,
                color = LGColors.GreenSoft,
                textAlign = TextAlign.Center,
                maxLines = 3,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 32.dp, start = 48.dp, end = 48.dp),
            )
        }
        if (latest != null) {
            SubtitleStage(style, Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp)) {
                RecentSubtitles(lines, style)
            }
        } else if (partial.isBlank() && (allLines.isEmpty() || pipelineState != PipelineState.Listening)) {
            Text(
                when {
                    pipelineState == PipelineState.Listening -> "Mendengarkan…"
                    running -> "Menyiapkan…"
                    else -> "Ketuk layar, lalu tekan Start"
                },
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.Center),
            )
        }

        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.7f))
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Button(
                    onClick = {
                        touch++
                        if (running) c.session.stop() else permission.withPermission { c.session.start() }
                    },
                    colors = if (running) ButtonDefaults.buttonColors(containerColor = LGColors.Red) else ButtonDefaults.buttonColors(),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(if (running) Icons.Rounded.Stop else Icons.Rounded.Mic, null, Modifier.size(22.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (running) "Stop" else "Start")
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        when {
                            pipelineState == PipelineState.Listening -> "Mendengarkan"
                            pipelineState is PipelineState.Error -> (pipelineState as PipelineState.Error).message
                            running -> "Menyiapkan…"
                            else -> "Berhenti"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        "Ketuk layar untuk menyembunyikan tombol · ukuran font di Pengaturan",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedButton(onClick = onExit, shape = RoundedCornerShape(14.dp)) {
                    Icon(Icons.Rounded.FullscreenExit, null, Modifier.size(22.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Keluar")
                }
            }
        }
    }
}
