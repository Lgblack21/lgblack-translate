package com.lgblack.translate.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lgblack.translate.hardware.UsbDeviceClassifier.Category
import com.lgblack.translate.hardware.UsbDeviceSummary
import com.lgblack.translate.ui.LocalAppContainer
import com.lgblack.translate.ui.components.LGCard
import com.lgblack.translate.ui.components.ScreenHeader
import com.lgblack.translate.ui.components.StatusDot
import com.lgblack.translate.ui.components.StatusTone

@Composable
fun DevicesScreen() {
    val c = LocalAppContainer.current
    val usb by c.usbScanner.devices.collectAsStateWithLifecycle()
    val inputs by c.audioDevices.inputs.collectAsStateWithLifecycle()

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { ScreenHeader("Perangkat", "Input audio & perangkat USB yang terhubung") }
            OutlinedButton(onClick = { c.usbScanner.refresh(); c.audioDevices.refresh() }) {
                Icon(Icons.Rounded.Refresh, null); Spacer(Modifier.width(6.dp)); Text("Pindai ulang")
            }
        }

        LGCard(Modifier.fillMaxWidth(), title = "Input audio Android") {
            if (inputs.isEmpty()) Text("Tidak ada input audio terdeteksi.")
            inputs.forEach { d ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusDot(StatusTone.OK); Spacer(Modifier.width(10.dp))
                    Text(d.label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Text("type ${d.type}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Text(
                "Capture card yang menyediakan USB Audio Class akan muncul di sini sebagai \"USB Audio\" " +
                    "dan bisa dipilih di layar Live.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        LGCard(Modifier.fillMaxWidth(), title = "Perangkat USB (USB Host)") {
            if (!c.usbScanner.isUsbHostSupported) {
                Text("Perangkat ini tidak melaporkan dukungan USB Host.", color = MaterialTheme.colorScheme.error)
            } else if (usb.isEmpty()) {
                Text("Tidak ada perangkat USB terhubung.", style = MaterialTheme.typography.bodyLarge)
            }
            usb.forEach { UsbRow(it) }
        }

        LGCard(Modifier.fillMaxWidth(), title = "Catatan perangkat keras") {
            listOf(
                "Kabel \"HDMI ke USB-C\" biasa adalah adaptor layar, BUKAN capture card — tidak akan terdeteksi sebagai input video.",
                "Gunakan capture card HDMI yang mendukung UVC (USB Video Class) dan UAC (USB Audio Class).",
                "PS5 mengaktifkan HDCP. Matikan HDCP di Settings → System → HDMI pada PS5 untuk gameplay. " +
                    "Konten berproteksi (Netflix, dsb.) tetap terlindungi; aplikasi ini tidak melewati DRM.",
                "Streaming video UVC dari capture card dijadwalkan di Milestone 4. Saat ini hanya deteksi.",
            ).forEach { Text("•  $it", style = MaterialTheme.typography.bodyMedium) }
        }
    }
}

@Composable
private fun UsbRow(d: UsbDeviceSummary) {
    val (label, tone) = when (d.category) {
        Category.CAPTURE_CARD_AV -> "Capture card (video UVC + audio UAC)" to StatusTone.OK
        Category.VIDEO_UVC -> "Perangkat video UVC" to StatusTone.OK
        Category.AUDIO_UAC -> "Perangkat audio USB (UAC)" to StatusTone.OK
        Category.STORAGE -> "Penyimpanan USB" to StatusTone.IDLE
        Category.HID -> "Perangkat input (HID)" to StatusTone.IDLE
        Category.HUB -> "USB hub" to StatusTone.IDLE
        Category.OTHER -> "Tidak didukung untuk capture" to StatusTone.WARN
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        StatusDot(tone); Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                listOf(d.manufacturer, d.productName).filter { it.isNotBlank() }.joinToString(" "),
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                "$label · ${d.vidPid}" + buildString {
                    if (d.hasVideoStreaming) append(" · video stream")
                    if (d.hasAudioStreaming) append(" · audio stream")
                },
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
