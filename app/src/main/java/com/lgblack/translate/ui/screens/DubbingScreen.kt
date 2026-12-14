package com.lgblack.translate.ui.screens

import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.tts.TextToSpeech
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lgblack.translate.dubbing.DubbingVoice
import com.lgblack.translate.dubbing.TtsState
import com.lgblack.translate.settings.AppSettings
import com.lgblack.translate.settings.DubbingSettings
import com.lgblack.translate.ui.LocalAppContainer
import com.lgblack.translate.ui.components.LGCard
import com.lgblack.translate.ui.components.ScreenHeader
import com.lgblack.translate.ui.components.StatusDot
import com.lgblack.translate.ui.components.StatusTone
import kotlinx.coroutines.launch

@Composable
fun DubbingScreen() {
    val c = LocalAppContainer.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by c.settings.settings.collectAsStateWithLifecycle(AppSettings())
    val d = settings.dubbing
    val tts by c.ttsEngine.state.collectAsStateWithLifecycle()
    val speaking by c.ttsEngine.speaking.collectAsStateWithLifecycle()
    var voices by remember { mutableStateOf<List<DubbingVoice>>(emptyList()) }
    LaunchedEffect(tts) { voices = c.ttsEngine.availableVoices() }
    fun update(n: DubbingSettings) = scope.launch { c.settings.updateDubbing(n) }
    fun open(intent: Intent) = try { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: ActivityNotFoundException) {}

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        ScreenHeader("Voice Dubbing", "Bacakan terjemahan dalam bahasa Indonesia")
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                LGCard(Modifier.fillMaxWidth(), title = "Status") {
                    val (text, tone) = when (val s = tts) {
                        TtsState.Initializing -> "Menyiapkan mesin suara…" to StatusTone.WARN
                        is TtsState.Unavailable -> s.message to StatusTone.ERROR
                        is TtsState.Ready -> if (s.indonesianAvailable) "Siap · ${s.engine}" to StatusTone.OK
                            else "Data suara Indonesia belum terpasang" to StatusTone.WARN
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StatusDot(tone); Spacer(Modifier.width(8.dp)); Text(text, Modifier.weight(1f))
                        if (speaking) Text("🔊 berbicara", color = MaterialTheme.colorScheme.primary)
                    }
                    if ((tts as? TtsState.Ready)?.indonesianAvailable == false) {
                        Button(onClick = { open(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA)) }) { Text("Pasang data suara Indonesia") }
                    }
                    OutlinedButton(onClick = { open(Intent("com.android.settings.TTS_SETTINGS")) }) { Text("Pengaturan Text-to-Speech Android") }
                }
                LGCard(Modifier.fillMaxWidth(), title = "Dubbing") {
                    SwitchLine("Aktifkan dubbing otomatis", d.enabled) { update(d.copy(enabled = it)) }
                    Text(
                        "Setiap subtitle Indonesia baru (dari Live maupun OCR) akan dibacakan. Jika tertinggal, " +
                            "kalimat lama dilewati agar tetap sinkron dengan dialog.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    RateSlider("Kecepatan bicara", d.speechRate) { update(d.copy(speechRate = it)) }
                    RateSlider("Nada suara", d.pitch) { update(d.copy(pitch = it)) }
                    Button(onClick = { c.dubbing.test() }, enabled = tts is TtsState.Ready) { Text("Coba suara") }
                }
                LGCard(Modifier.fillMaxWidth(), title = "Audio") {
                    SwitchLine("Kecilkan audio aplikasi lain di tablet saat dubbing", d.duckOtherAudio) { update(d.copy(duckOtherAudio = it)) }
                    SwitchLine("Bisukan pengenalan suara saat dubbing berbicara", d.muteRecognitionWhileSpeaking) {
                        update(d.copy(muteRecognitionWhileSpeaking = it))
                    }
                    Text(
                        "Volume TV/PS5 tidak bisa dikecilkan oleh aplikasi. Untuk hasil terbaik pakai headset " +
                            "Bluetooth untuk dubbing dan kecilkan volume TV. Opsi bisu mencegah mikrofon " +
                            "menangkap suara dubbing dari speaker tablet (dialog selama dubbing tidak terbaca).",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            LGCard(Modifier.weight(1f), title = "Pilihan suara Indonesia") {
                VoiceOption("Default perangkat", d.voiceName.isEmpty()) { update(d.copy(voiceName = "")) }
                voices.forEach { v ->
                    VoiceOption(v.displayName + if (v.isNetwork) " · butuh internet" else "", d.voiceName == v.id) {
                        update(d.copy(voiceName = v.id))
                    }
                }
                if (voices.isEmpty() && tts is TtsState.Ready) {
                    Text("Tidak ada suara Indonesia terdaftar. Pasang lewat Pengaturan Text-to-Speech " +
                        "(Samsung TTS atau Speech Services by Google → Bahasa Indonesia).",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun VoiceOption(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(selected, onClick = onClick, role = Role.RadioButton).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected, null); Spacer(Modifier.width(8.dp)); Text(label)
    }
}

@Composable
private fun SwitchLine(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(checked, onChange)
    }
}

@Composable
private fun RateSlider(label: String, saved: Float, onCommit: (Float) -> Unit) {
    var v by remember(saved) { mutableFloatStateOf(saved) }
    Row { Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium); Text("%.1f×".format(v)) }
    Slider(v, { v = it }, valueRange = 0.5f..2.0f, onValueChangeFinished = { onCommit(v) })
}
