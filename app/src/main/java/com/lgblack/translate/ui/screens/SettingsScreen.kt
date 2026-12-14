package com.lgblack.translate.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lgblack.translate.BuildConfig
import com.lgblack.translate.settings.AppSettings
import com.lgblack.translate.settings.isValidGatewayUrl
import com.lgblack.translate.translation.cloud.GatewayException
import com.lgblack.translate.translation.cloud.HttpGatewayClient
import com.lgblack.translate.ui.theme.LGColors
import com.lgblack.translate.subtitle.SubtitlePosition
import com.lgblack.translate.subtitle.SubtitleStyle
import com.lgblack.translate.ui.LocalAppContainer
import com.lgblack.translate.ui.components.BilingualSubtitle
import com.lgblack.translate.ui.components.LGCard
import com.lgblack.translate.ui.components.ModelSetupCard
import com.lgblack.translate.ui.components.ScreenHeader
import com.lgblack.translate.ui.components.SubtitleStage
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun SettingsScreen() {
    val c = LocalAppContainer.current
    val scope = rememberCoroutineScope()
    val settings by c.settings.settings.collectAsStateWithLifecycle(AppSettings())
    val style = settings.subtitleStyle
    fun update(s: SubtitleStyle) = scope.launch { c.settings.updateSubtitleStyle(s) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        ScreenHeader("Pengaturan", "Tampilan subtitle, AI cloud, dan perilaku aplikasi")

        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            LGCard(Modifier.weight(1f), title = "Gaya subtitle") {
                val fontRange = SubtitleStyle.MIN_FONT_SP.toFloat()..SubtitleStyle.MAX_FONT_SP.toFloat()
                CommitSlider("Ukuran teks Inggris", style.sourceFontSp.toFloat(), fontRange, { "${it.roundToInt()} sp" }) {
                    update(style.copy(sourceFontSp = it.roundToInt()))
                }
                CommitSlider("Ukuran teks Indonesia", style.translatedFontSp.toFloat(), fontRange, { "${it.roundToInt()} sp" }) {
                    update(style.copy(translatedFontSp = it.roundToInt()))
                }
                CommitSlider("Opasitas latar", style.backgroundOpacity, 0f..1f, { "${(it * 100).roundToInt()}%" }) {
                    update(style.copy(backgroundOpacity = it))
                }
                Text("Posisi", style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SubtitlePosition.entries.forEach { p ->
                        FilterChip(
                            selected = style.position == p,
                            onClick = { update(style.copy(position = p)) },
                            label = { Text(when (p) { SubtitlePosition.TOP -> "Atas"; SubtitlePosition.CENTER -> "Tengah"; SubtitlePosition.BOTTOM -> "Bawah" }) },
                        )
                    }
                }
                SwitchRow("Tampilkan teks Inggris (bilingual)", style.showSource) { update(style.copy(showSource = it)) }
                TextButton(onClick = { update(SubtitleStyle()) }) { Text("Kembalikan default") }
            }

            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                LGCard(Modifier.fillMaxWidth(), title = "Pratinjau gaya (contoh teks)") {
                    Box(
                        Modifier.fillMaxWidth().height(300.dp).clip(RoundedCornerShape(16.dp))
                            .background(Brush.linearGradient(listOf(Color(0xFF1B2A3A), Color(0xFF3A2B1B), Color(0xFF16261E))))
                    ) {
                        SubtitleStage(style, Modifier.fillMaxSize()) {
                            BilingualSubtitle(
                                source = "We need to reach the extraction point before nightfall.",
                                translated = "Kita harus sampai di titik evakuasi sebelum malam tiba.",
                                style = style,
                            )
                        }
                    }
                }
                ModelSetupCard(Modifier.fillMaxWidth(), showManage = true)
                CloudAiCard(settings)
                LGCard(Modifier.fillMaxWidth(), title = "Aplikasi") {
                    SwitchRow("Layar tetap menyala saat merekam", settings.keepScreenOn) {
                        scope.launch { c.settings.setKeepScreenOn(it) }
                    }
                    Text(
                        "Pengenalan suara: sherpa-onnx (Apache-2.0) dengan ${c.asrModels.spec.attribution}. " +
                            "Terjemahan: Google ML Kit (offline) dan, jika diaktifkan, Claude Haiku (Anthropic) lewat gateway Anda.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text("Versi ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/**
 * Optional cloud AI: Claude Haiku through the user's own Cloudflare gateway. Holds the gateway
 * URL and its APP_TOKEN (not a provider key — the Claude API key stays in Cloudflare).
 */
@Composable
private fun CloudAiCard(settings: AppSettings) {
    val c = LocalAppContainer.current
    val scope = rememberCoroutineScope()
    val status by c.cloud.status.collectAsStateWithLifecycle()
    var url by rememberSaveable { mutableStateOf(settings.gatewayUrl) }
    var token by rememberSaveable { mutableStateOf(settings.cloud.appToken) }
    var showToken by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var testing by remember { mutableStateOf(false) }
    LaunchedEffect(settings.gatewayUrl) { url = settings.gatewayUrl }
    LaunchedEffect(settings.cloud.appToken) { token = settings.cloud.appToken }
    val valid = isValidGatewayUrl(url)
    val dirty = url.trim() != settings.gatewayUrl || token.trim() != settings.cloud.appToken

    LGCard(Modifier.fillMaxWidth(), title = "AI cloud · Claude Haiku (opsional)") {
        Text(
            "Terjemahan ML Kit tetap tampil seketika; jika aktif, tiap baris dikirim ke Claude Haiku lewat " +
                "Cloudflare Worker Anda lalu diganti dengan hasil yang lebih natural. Butuh internet dan saldo " +
                "Claude API (sangat kecil). Gagal/kuota habis → otomatis tetap pakai ML Kit.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SwitchRow("Gunakan Claude Haiku", settings.cloud.enabled) {
            scope.launch { c.settings.setCloudEnabled(it); c.cloud.clearPause() }
        }
        OutlinedTextField(
            value = url,
            onValueChange = { url = it },
            label = { Text("URL Worker") },
            placeholder = { Text("https://lgblack-gateway.<akun>.workers.dev") },
            isError = !valid,
            supportingText = { if (!valid) Text("Harus diawali https://") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = token,
            onValueChange = { token = it },
            label = { Text("Token aplikasi (APP_TOKEN)") },
            supportingText = { Text("Bukan API key Claude — API key hanya disimpan di Cloudflare.") },
            visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                TextButton(onClick = { showToken = !showToken }) { Text(if (showToken) "Sembunyikan" else "Lihat") }
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.weight(1f))
            TextButton(
                onClick = {
                    testing = true
                    testResult = null
                    scope.launch {
                        testResult = runCloudTest(c.gateway)
                        testing = false
                    }
                },
                enabled = !testing && !dirty && settings.gatewayUrl.isNotBlank(),
            ) { Text(if (testing) "Mengetes…" else "Tes koneksi") }
            TextButton(
                onClick = {
                    scope.launch {
                        c.settings.setGatewayUrl(url)
                        c.settings.setAppToken(token)
                        c.cloud.clearPause()
                    }
                },
                enabled = valid && dirty,
            ) { Text("Simpan") }
        }
        testResult?.let { (ok, msg) ->
            Text(msg, style = MaterialTheme.typography.bodySmall,
                color = if (ok) LGColors.Green else MaterialTheme.colorScheme.error)
        }
        if (settings.cloud.enabled) {
            val line = when {
                !status.configured -> "Isi URL Worker dan token, lalu Simpan."
                status.lastError != null -> "Terakhir gagal: ${status.lastError} (sementara pakai ML Kit)"
                status.translatedLines > 0 ->
                    "${status.translatedLines} baris diterjemahkan Claude · rata-rata ${status.averageMillis ?: 0} ms"
                else -> "Siap. Mulai Live atau OCR Live."
            }
            Text(line, style = MaterialTheme.typography.bodySmall,
                color = if (status.lastError != null) LGColors.Amber else MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Health check, then one real translation through Claude (costs a fraction of a cent). */
private suspend fun runCloudTest(gateway: HttpGatewayClient): Pair<Boolean, String> = try {
    val h = gateway.health()
    when {
        !h.authConfigured -> false to "Gateway hidup, tapi APP_TOKEN belum dipasang di Cloudflare."
        !h.providerConfigured -> false to "Gateway hidup, tapi API key Claude belum dipasang di Cloudflare."
        else -> {
            val t = gateway.translate(listOf("Let's get out of here before the boss wakes up!"), emptyList())
            true to "Berhasil (${h.model}): \"${t.first()}\""
        }
    }
} catch (e: GatewayException) {
    false to (e.message ?: "Gagal")
}

/** Slider that updates locally while dragging and persists once on release. */
@Composable
private fun CommitSlider(
    label: String,
    saved: Float,
    range: ClosedFloatingPointRange<Float>,
    format: (Float) -> String,
    onCommit: (Float) -> Unit,
) {
    var local by remember(saved) { mutableFloatStateOf(saved) }
    Row {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(format(local), style = MaterialTheme.typography.bodyMedium)
    }
    Slider(value = local, onValueChange = { local = it }, onValueChangeFinished = { onCommit(local) }, valueRange = range)
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked, onChange)
    }
}
