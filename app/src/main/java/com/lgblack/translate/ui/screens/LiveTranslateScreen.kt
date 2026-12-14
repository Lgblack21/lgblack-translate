package com.lgblack.translate.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lgblack.translate.audio.AudioInputDevice
import com.lgblack.translate.audio.CaptureState
import com.lgblack.translate.models.ModelState
import com.lgblack.translate.session.PipelineState
import com.lgblack.translate.ui.components.ModelSetupCard
import com.lgblack.translate.settings.AppSettings
import com.lgblack.translate.ui.LocalAppContainer
import com.lgblack.translate.ui.MicPermissionState
import com.lgblack.translate.ui.MicPermissionStatus
import com.lgblack.translate.ui.components.BilingualSubtitle
import com.lgblack.translate.ui.components.LGCard
import com.lgblack.translate.ui.components.LevelMeter
import com.lgblack.translate.ui.components.StatusDot
import com.lgblack.translate.ui.components.StatusTone
import com.lgblack.translate.ui.components.SubtitleStage
import com.lgblack.translate.translation.cloud.CloudUsageSummary
import com.lgblack.translate.ui.theme.LGColors

@Composable
fun LiveTranslateScreen(permission: MicPermissionState, onFullscreen: () -> Unit = {}) {
    BoxWithConstraints(Modifier.fillMaxSize().padding(24.dp)) {
        if (maxWidth >= 840.dp) {
            // Landscape tablet / gaming layout: controls left, large subtitles right.
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                Column(
                    Modifier.width(380.dp).fillMaxHeight().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) { ControlPanel(permission, onFullscreen) }
                SubtitleArea(Modifier.weight(1f).fillMaxHeight())
            }
        } else {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                SubtitleArea(Modifier.fillMaxWidth().height(360.dp))
                ControlPanel(permission, onFullscreen)
            }
        }
    }
}

@Composable
private fun ControlPanel(permission: MicPermissionState, onFullscreen: () -> Unit) {
    val c = LocalAppContainer.current
    val capture by c.audioEngine.state.collectAsStateWithLifecycle()
    val level by c.audioEngine.level.collectAsStateWithLifecycle()
    val speech by c.audioEngine.speechDetected.collectAsStateWithLifecycle()
    val inputs by c.audioDevices.inputs.collectAsStateWithLifecycle()
    val selectedId by c.session.selectedInputId.collectAsStateWithLifecycle()
    val running = capture is CaptureState.Running || capture is CaptureState.Starting
    val elapsed = rememberElapsed(capture)

    // Start / stop
    LGCard(Modifier.fillMaxWidth()) {
        Button(
            onClick = { if (running) c.session.stop() else permission.withPermission { c.session.start() } },
            modifier = Modifier.fillMaxWidth().height(64.dp),
            colors = if (running) ButtonDefaults.buttonColors(containerColor = LGColors.Red) else ButtonDefaults.buttonColors(),
            shape = RoundedCornerShape(16.dp),
        ) {
            Icon(if (running) Icons.Rounded.Stop else Icons.Rounded.Mic, null, Modifier.size(26.dp))
            Spacer(Modifier.width(10.dp))
            Text(if (running) "Stop" else "Start", style = MaterialTheme.typography.titleLarge)
        }
        OutlinedButton(
            onClick = onFullscreen,
            modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = RoundedCornerShape(16.dp),
        ) {
            Icon(Icons.Rounded.Fullscreen, null, Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp))
            Text("Layar penuh (subtitle saja)")
        }
        val (text, tone) = capture.describe()
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusDot(tone)
            Spacer(Modifier.width(8.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            if (elapsed != null) Text(elapsed, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        }
        PermissionNotice(permission)
        (capture as? CaptureState.Error)?.let {
            Text(it.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }
    }

    // Level meter + VAD
    LGCard(Modifier.fillMaxWidth(), title = "Level mikrofon") {
        LevelMeter(level, capture is CaptureState.Running)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (capture is CaptureState.Running) "%.1f dBFS".format(level.rmsDbfs) else "— dBFS",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            VoiceIndicator(speech && capture is CaptureState.Running)
        }
        (capture as? CaptureState.Running)?.let {
            Text(
                "Noise suppression: ${if (it.noiseSuppression) "aktif" else "tidak tersedia"}",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (it.requestedDevice != null && it.routedDevice?.id != it.requestedDevice.id) {
                Text(
                    "Android mengarahkan ke ${it.routedDevice?.label ?: "input default"}, bukan ${it.requestedDevice.label}.",
                    style = MaterialTheme.typography.bodySmall, color = LGColors.Amber,
                )
            }
        }
    }

    // AI engine + latency
    val pipelineState by c.session.state.collectAsStateWithLifecycle()
    val latency by c.session.pipeline.latency.collectAsStateWithLifecycle()
    val pipelineError by c.session.pipeline.lastError.collectAsStateWithLifecycle()
    val asrState by c.asrModels.state.collectAsStateWithLifecycle()
    val mtState by c.translator.modelState.collectAsStateWithLifecycle()
    val modelsReady = asrState == ModelState.Ready && mtState == ModelState.Ready

    if (!modelsReady) ModelSetupCard(Modifier.fillMaxWidth())

    val cloud by c.cloud.status.collectAsStateWithLifecycle()
    val usage by c.cloudUsage.collectAsStateWithLifecycle()
    LGCard(Modifier.fillMaxWidth(), title = if (cloud.enabled) "Mesin AI · offline + Claude" else "Mesin AI · offline") {
        val (text, tone) = pipelineState.describe(modelsReady)
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusDot(tone); Spacer(Modifier.width(8.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium)
        }
        Text(
            "Suara: Kroko (sherpa-onnx) · Terjemahan: Google ML Kit" +
                if (cloud.enabled) ", lalu diperhalus Claude Haiku" else "",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (cloud.enabled) {
            val msg = when {
                !cloud.configured -> "Claude: URL/token gateway belum diisi (Pengaturan) — memakai ML Kit"
                cloud.lastError != null -> "Claude: ${cloud.lastError} — sementara memakai ML Kit"
                cloud.translatedLines > 0 -> "Claude: ${cloud.translatedLines} baris · rata-rata ${cloud.averageMillis ?: 0} ms setelah baris muncul"
                else -> "Claude: siap"
            }
            val remaining = usage.estimatedRemainingUsd
            val balance = remaining?.let { " · saldo ±${CloudUsageSummary.formatUsd(it.coerceAtLeast(0.0))}" } ?: ""
            Text(msg + balance, style = MaterialTheme.typography.bodySmall,
                color = if (cloud.lastError != null || !cloud.configured ||
                    (remaining != null && remaining < CloudUsageSummary.LOW_BALANCE_USD)) LGColors.Amber else LGColors.GreenSoft)
        }
        (pipelineState as? PipelineState.Error)?.let {
            Text(it.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        pipelineError?.let {
            Text("Terjemahan: $it", color = LGColors.Amber, style = MaterialTheme.typography.bodySmall)
        }
    }

    LGCard(Modifier.fillMaxWidth(), title = "Latensi subtitle") {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(latency.lastMillis?.let { "$it ms" } ?: "— ms", style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.weight(1f))
            latency.averageMillis?.let {
                Text("rata-rata $it ms · ${latency.count} kalimat", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Text(
            "Diukur dari akhir kalimat terdeteksi sampai terjemahan tampil. Akhir kalimat sendiri " +
                "terdeteksi ±1 detik setelah pembicara berhenti.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    // Input selection
    LGCard(Modifier.fillMaxWidth(), title = "Sumber audio") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${inputs.size} input terdeteksi", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            IconButton(onClick = { c.audioDevices.refresh() }) { Icon(Icons.Rounded.Refresh, "Muat ulang daftar input") }
        }
        InputOption("Otomatis (default Android)", selectedId == null) { c.session.selectInput(null) }
        inputs.forEach { d -> InputOption(d.label, selectedId == d.id, hint = hintFor(d)) { c.session.selectInput(d) } }
    }
}

private fun hintFor(d: AudioInputDevice): String? = when (d.kind) {
    AudioInputDevice.Kind.BUILT_IN_MIC -> "Mode Mikrofon: tangkap suara dari speaker TV"
    AudioInputDevice.Kind.USB -> "Mode HDMI Capture / USB audio"
    else -> null
}

@Composable
private fun InputOption(label: String, selected: Boolean, hint: String? = null, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .selectable(selected, onClick = onClick, role = Role.RadioButton)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(8.dp))
        Column {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            if (hint != null) Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun VoiceIndicator(active: Boolean) {
    val color by animateColorAsState(if (active) LGColors.Green else LGColors.SurfaceHighest, label = "vad")
    Row(
        Modifier.clip(RoundedCornerShape(50)).border(1.dp, color, RoundedCornerShape(50)).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(6.dp))
        Text(if (active) "Suara terdeteksi" else "Hening", style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun PermissionNotice(permission: MicPermissionState) {
    when (permission.status) {
        MicPermissionStatus.DENIED -> Text(
            "Izin mikrofon ditolak. LGBlack Translate memerlukan mikrofon untuk mendengar audio TV.",
            color = LGColors.Amber, style = MaterialTheme.typography.bodySmall,
        )
        MicPermissionStatus.PERMANENTLY_DENIED -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "Izin mikrofon diblokir. Aktifkan di Pengaturan Android → Aplikasi → LGBlack Translate → Izin.",
                color = LGColors.Amber, style = MaterialTheme.typography.bodySmall,
            )
            OutlinedButton(onClick = permission::openAppSettings) { Text("Buka pengaturan aplikasi") }
        }
        else -> Unit
    }
}

@Composable
private fun SubtitleArea(modifier: Modifier) {
    val c = LocalAppContainer.current
    val settings by c.settings.settings.collectAsStateWithLifecycle(AppSettings())
    val lines by c.history.lines.collectAsStateWithLifecycle()
    val partial by c.session.pipeline.partialText.collectAsStateWithLifecycle()
    val pipelineState by c.session.state.collectAsStateWithLifecycle()
    val latest = lines.firstOrNull()

    Box(
        modifier
            .clip(RoundedCornerShape(24.dp))
            .background(LGColors.Surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(24.dp))
    ) {
        Text(
            "EN → ID",
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.align(Alignment.TopStart).padding(20.dp),
        )
        if (partial.isNotBlank()) {
            // Live English hypothesis while the speaker is still talking.
            Text(
                partial,
                style = MaterialTheme.typography.titleLarge,
                fontStyle = FontStyle.Italic,
                color = LGColors.GreenSoft,
                textAlign = TextAlign.Center,
                maxLines = 3,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 52.dp, start = 32.dp, end = 32.dp),
            )
        }
        if (latest != null) {
            SubtitleStage(settings.subtitleStyle, Modifier.fillMaxSize()) {
                BilingualSubtitle(
                    latest.source,
                    when {
                        latest.translated != null -> latest.translated
                        latest.translationFailed -> "(terjemahan gagal)"
                        else -> "…"
                    },
                    settings.subtitleStyle,
                )
            }
        } else if (partial.isBlank()) {
            Column(
                Modifier.align(Alignment.Center).padding(48.dp).heightIn(min = 120.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    if (pipelineState == PipelineState.Listening) "Mendengarkan…" else "Belum ada subtitle",
                    style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center,
                )
                Text(
                    when (pipelineState) {
                        PipelineState.Listening -> "Ucapan bahasa Inggris akan muncul di sini, lalu terjemahan Indonesianya."
                        PipelineState.ModelsMissing -> "Unduh model offline di panel kiri untuk mengaktifkan subtitle."
                        else -> "Tekan Start untuk mulai mendengarkan audio TV."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

private fun PipelineState.describe(modelsReady: Boolean): Pair<String, StatusTone> = when (this) {
    PipelineState.Idle -> (if (modelsReady) "Siap" else "Model belum diunduh") to (if (modelsReady) StatusTone.OK else StatusTone.IDLE)
    PipelineState.ModelsMissing -> "Hanya level audio — model belum siap" to StatusTone.WARN
    PipelineState.LoadingModel -> "Memuat model suara…" to StatusTone.WARN
    PipelineState.Listening -> "Mendengarkan & menerjemahkan" to StatusTone.OK
    is PipelineState.Error -> "Error mesin AI" to StatusTone.ERROR
}
