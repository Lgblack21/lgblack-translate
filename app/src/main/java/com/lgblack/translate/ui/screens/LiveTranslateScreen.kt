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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lgblack.translate.audio.AudioInputDevice
import com.lgblack.translate.audio.CaptureState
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
import com.lgblack.translate.ui.theme.LGColors

@Composable
fun LiveTranslateScreen(permission: MicPermissionState) {
    BoxWithConstraints(Modifier.fillMaxSize().padding(24.dp)) {
        if (maxWidth >= 840.dp) {
            // Landscape tablet / gaming layout: controls left, large subtitles right.
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                Column(
                    Modifier.width(380.dp).fillMaxHeight().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) { ControlPanel(permission) }
                SubtitleArea(Modifier.weight(1f).fillMaxHeight())
            }
        } else {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                SubtitleArea(Modifier.fillMaxWidth().height(360.dp))
                ControlPanel(permission)
            }
        }
    }
}

@Composable
private fun ControlPanel(permission: MicPermissionState) {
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

    // Latency (honest: nothing to measure until Milestone 2)
    LGCard(Modifier.fillMaxWidth(), title = "Latensi terjemahan") {
        Text("— ms", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Diukur setelah mesin ASR + terjemahan terhubung (Milestone 2).",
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
        if (latest != null) {
            SubtitleStage(settings.subtitleStyle, Modifier.fillMaxSize()) {
                BilingualSubtitle(latest.source, latest.translated ?: "…", settings.subtitleStyle)
            }
        } else {
            Column(
                Modifier.align(Alignment.Center).padding(48.dp).heightIn(min = 120.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Belum ada subtitle", style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                Text(
                    "Transkripsi Inggris dan terjemahan Indonesia akan tampil besar di sini setelah " +
                        "mesin pengenalan ucapan terhubung (Milestone 2). Saat ini capture audio, level meter " +
                        "dan deteksi suara sudah berfungsi.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
