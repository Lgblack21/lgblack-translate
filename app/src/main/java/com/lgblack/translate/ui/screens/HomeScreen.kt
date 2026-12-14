package com.lgblack.translate.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lgblack.translate.audio.CaptureState
import com.lgblack.translate.models.ModelState
import com.lgblack.translate.settings.AppSettings
import com.lgblack.translate.hardware.UsbDeviceClassifier.Category
import com.lgblack.translate.ui.LocalAppContainer
import com.lgblack.translate.ui.MicPermissionState
import com.lgblack.translate.ui.components.LGCard
import com.lgblack.translate.ui.components.LevelMeter
import com.lgblack.translate.ui.components.ScreenHeader
import com.lgblack.translate.ui.components.StatusRow
import com.lgblack.translate.ui.components.StatusTone

@Composable
fun HomeScreen(permission: MicPermissionState, onOpenLive: () -> Unit) {
    val c = LocalAppContainer.current
    val capture by c.audioEngine.state.collectAsStateWithLifecycle()
    val level by c.audioEngine.level.collectAsStateWithLifecycle()
    val usb by c.usbScanner.devices.collectAsStateWithLifecycle()
    val settings by c.settings.settings.collectAsStateWithLifecycle(AppSettings())
    val elapsed = rememberElapsed(capture)
    val running = capture is CaptureState.Running

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        ScreenHeader("LGBlack Translate", "Terjemahan audio & layar real-time · Inggris → Indonesia")

        // Hero / quick start
        LGCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        if (running) "Sesi aktif · $elapsed" else "Siap menerjemahkan",
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    Text(
                        if (running) "Audio sedang ditangkap. Buka Live untuk melihat subtitle."
                        else "Arahkan tablet ke speaker TV, lalu tekan Mulai Cepat. Terjemahan berjalan offline & gratis.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Button(
                    onClick = {
                        if (running) c.session.stop()
                        else permission.withPermission { c.session.start(); onOpenLive() }
                    },
                    contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
                    modifier = Modifier.height(56.dp),
                ) {
                    Icon(if (running) Icons.Rounded.Stop else Icons.Rounded.PlayArrow, null, Modifier.size(22.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (running) "Berhenti" else "Mulai Cepat")
                }
            }
            LevelMeter(level, running)
        }

        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            LGCard(Modifier.weight(1f), title = "Status sistem") {
                val (captureText, captureTone) = capture.describe()
                StatusRow(Icons.Rounded.Mic, "Input audio", captureText, captureTone)
                val asr by c.asrModels.state.collectAsStateWithLifecycle()
                val mt by c.translator.modelState.collectAsStateWithLifecycle()
                val ready = asr == ModelState.Ready && mt == ModelState.Ready
                StatusRow(
                    Icons.Rounded.Psychology, "Mesin AI offline (suara + terjemahan)",
                    if (ready) "Siap" else "Model belum lengkap",
                    if (ready) StatusTone.OK else StatusTone.WARN,
                )
                val captureCards = usb.count { it.category == Category.CAPTURE_CARD_AV || it.category == Category.VIDEO_UVC }
                StatusRow(
                    Icons.Rounded.Usb, "Capture card USB",
                    if (captureCards > 0) "$captureCards terdeteksi" else "Tidak ada",
                    if (captureCards > 0) StatusTone.OK else StatusTone.IDLE,
                )
            }
            LGCard(Modifier.weight(1f), title = "Bahasa & sesi") {
                StatusRow(Icons.Rounded.Language, "Bahasa sumber", "English", StatusTone.OK)
                StatusRow(Icons.Rounded.Translate, "Bahasa target", "Bahasa Indonesia", StatusTone.OK)
                StatusRow(Icons.Rounded.Mic, "Format audio", "16 kHz · mono · PCM16", StatusTone.OK)
                val web by c.outputs.web.collectAsStateWithLifecycle()
                val ext by c.outputs.externalDisplayName.collectAsStateWithLifecycle()
                val dub = settings.dubbing.enabled
                StatusRow(
                    Icons.Rounded.Tv, "Output TV",
                    listOfNotNull(ext?.let { "Layar: $it" }, if (web.running) "Browser: ${web.clients} terhubung" else null)
                        .joinToString(" · ").ifEmpty { "Tidak aktif" },
                    if (ext != null || web.running) StatusTone.OK else StatusTone.IDLE,
                )
                StatusRow(Icons.Rounded.RecordVoiceOver, "Dubbing Indonesia", if (dub) "Aktif" else "Mati",
                    if (dub) StatusTone.OK else StatusTone.IDLE)
                StatusRow(
                    Icons.Rounded.PlayArrow, "Sesi saat ini",
                    elapsed?.let { "Berjalan $it" } ?: "Tidak ada",
                    if (running) StatusTone.OK else StatusTone.IDLE,
                )
            }
        }

        if (capture is CaptureState.Error) {
            LGCard(Modifier.fillMaxWidth(), title = "Error") {
                Text((capture as CaptureState.Error).message, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}
