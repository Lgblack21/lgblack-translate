package com.lgblack.translate.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lgblack.translate.hardware.CameraOption
import com.lgblack.translate.models.ModelState
import com.lgblack.translate.ocr.ImageOcrState
import com.lgblack.translate.settings.AppSettings
import com.lgblack.translate.ui.LocalAppContainer
import com.lgblack.translate.ui.components.CameraOcrPreview
import com.lgblack.translate.ui.components.LGCard
import com.lgblack.translate.ui.components.ModelSetupCard
import com.lgblack.translate.ui.components.ScreenHeader
import com.lgblack.translate.ui.theme.LGColors
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private enum class OcrMode { IMAGE, LIVE }

@Composable
fun OcrScreen() {
    val c = LocalAppContainer.current
    val mt by c.translator.modelState.collectAsStateWithLifecycle()
    var mode by rememberSaveable { mutableStateOf(OcrMode.IMAGE) }

    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                ScreenHeader("OCR Translate", "Baca teks/subtitle di layar lalu terjemahkan — offline")
            }
            FilterChip(mode == OcrMode.IMAGE, { mode = OcrMode.IMAGE }, label = { Text("Screenshot / gambar") },
                leadingIcon = { Icon(Icons.Rounded.Image, null) })
            Spacer(Modifier.width(8.dp))
            FilterChip(mode == OcrMode.LIVE, { mode = OcrMode.LIVE }, label = { Text("Kamera / capture card live") },
                leadingIcon = { Icon(Icons.Rounded.CameraAlt, null) })
        }
        if (mt != ModelState.Ready) ModelSetupCard(Modifier.fillMaxWidth())
        when (mode) {
            OcrMode.IMAGE -> ImageOcr(Modifier.weight(1f))
            OcrMode.LIVE -> LiveOcr(Modifier.weight(1f))
        }
    }
}

@Composable
private fun ImageOcr(modifier: Modifier) {
    val c = LocalAppContainer.current
    val state by c.ocr.image.collectAsStateWithLifecycle()
    var showOriginal by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) c.ocr.analyzeImage(uri)
    }

    Row(modifier, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(
            Modifier.weight(1f).fillMaxSize().clip(RoundedCornerShape(20.dp)).background(LGColors.Surface),
            contentAlignment = Alignment.Center,
        ) {
            when (val s = state) {
                ImageOcrState.Idle -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Pilih screenshot game, foto layar TV, atau gambar apa pun.", textAlign = TextAlign.Center)
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                        Text("Pilih gambar")
                    }
                }
                ImageOcrState.Processing -> CircularProgressIndicator()
                is ImageOcrState.Error -> Text(s.message, color = MaterialTheme.colorScheme.error)
                is ImageOcrState.Done -> AnnotatedImage(s, showOriginal)
            }
        }
        Column(Modifier.width(360.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            LGCard(Modifier.fillMaxWidth()) {
                Button(
                    onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Pilih gambar lain") }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Tampilkan teks asli", Modifier.weight(1f))
                    Switch(showOriginal, { showOriginal = it })
                }
                Text(
                    "Tip: ambil screenshot PS5 (tombol Create) lalu kirim ke tablet, atau foto layar TV.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            (state as? ImageOcrState.Done)?.let { s ->
                Text("${s.blocks.size} blok teks · OCR ${s.ocrMillis} ms", style = MaterialTheme.typography.labelSmall)
                s.blocks.forEach { b ->
                    LGCard(Modifier.fillMaxWidth()) {
                        Text(b.block.text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(b.translation ?: "…", style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }
    }
}

/** Draws the image scaled to fit and paints each translation over its text block. */
@Composable
private fun AnnotatedImage(s: ImageOcrState.Done, showOriginal: Boolean) {
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val bw = s.bitmap.width.toFloat(); val bh = s.bitmap.height.toFloat()
        val density = LocalDensity.current
        val boxW = with(density) { maxWidth.toPx() }; val boxH = with(density) { maxHeight.toPx() }
        val scale = minOf(boxW / bw, boxH / bh)
        val dw = bw * scale; val dh = bh * scale
        Box(Modifier.size(with(density) { dw.toDp() }, with(density) { dh.toDp() })) {
            Image(s.bitmap.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
            if (!showOriginal) s.blocks.forEach { tb ->
                val t = tb.translation ?: return@forEach
                val b = tb.block.box
                val fontPx = (b.height * scale / maxOf(1, tb.block.lines.size) * 0.7f).coerceIn(9f, 48f)
                Box(
                    Modifier
                        .offset(with(density) { (b.left * scale).toDp() }, with(density) { (b.top * scale).toDp() })
                        .size(with(density) { (b.width * scale).toDp() }, with(density) { (b.height * scale).toDp() })
                        .background(Color.Black.copy(alpha = 0.82f), RoundedCornerShape(4.dp))
                        .border(1.dp, LGColors.Green.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                        .padding(2.dp),
                ) {
                    Text(t, color = Color.White, fontSize = with(density) { fontPx.toSp() }, lineHeight = with(density) { (fontPx * 1.1f).toSp() })
                }
            }
        }
    }
}

@Composable
private fun LiveOcr(modifier: Modifier) {
    val c = LocalAppContainer.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cameras by c.cameras.cameras.collectAsStateWithLifecycle()
    val live by c.ocr.live.collectAsStateWithLifecycle()
    val settings by c.settings.settings.collectAsStateWithLifecycle(AppSettings())
    var cameraId by rememberSaveable { mutableStateOf<String?>(null) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    var region by remember(settings.ocrRegionTop) { mutableFloatStateOf(settings.ocrRegionTop) }

    LaunchedEffect(cameras) {
        if (cameraId == null || cameras.none { it.id == cameraId }) {
            cameraId = (cameras.firstOrNull { it.facing == CameraOption.Facing.EXTERNAL }
                ?: cameras.firstOrNull { it.facing == CameraOption.Facing.BACK } ?: cameras.firstOrNull())?.id
        }
    }
    LaunchedEffect(region) { c.ocr.regionTop = region }
    DisposableEffect(Unit) { onDispose { c.ocr.setLiveRunning(false) } }

    Row(modifier, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        BoxWithConstraints(
            Modifier.weight(1f).fillMaxSize().clip(RoundedCornerShape(20.dp)).background(Color.Black),
        ) {
            val id = cameraId
            when {
                !granted -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Izin kamera diperlukan untuk OCR live.")
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = { permLauncher.launch(Manifest.permission.CAMERA) }) { Text("Izinkan kamera") }
                }
                id == null -> Text("Tidak ada kamera tersedia.", Modifier.align(Alignment.Center))
                else -> {
                    CameraOcrPreview(id, c.ocr::onFrame, { cameraError = it }, Modifier.fillMaxSize())
                    // Subtitle region guide
                    Box(
                        Modifier.fillMaxWidth()
                            .offset { IntOffset(0, (maxHeight * region).roundToPx()) }
                            .height(maxHeight * (1f - region))
                            .border(2.dp, LGColors.Green.copy(alpha = 0.7f))
                    )
                    if (live.lastTranslation.isNotBlank()) {
                        Text(
                            live.lastTranslation,
                            color = Color.White, fontSize = settings.subtitleStyle.translatedFontSp.sp,
                            fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                            modifier = Modifier.align(Alignment.TopCenter).padding(16.dp)
                                .background(Color.Black.copy(alpha = settings.subtitleStyle.backgroundOpacity), RoundedCornerShape(12.dp))
                                .padding(horizontal = 20.dp, vertical = 10.dp),
                        )
                    }
                }
            }
        }
        Column(Modifier.width(360.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            LGCard(Modifier.fillMaxWidth()) {
                Button(
                    onClick = { c.ocr.setLiveRunning(!live.running) },
                    enabled = granted && cameraId != null,
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                ) { Text(if (live.running) "Stop OCR" else "Mulai OCR live") }
                Text("Dianalisis: ${live.framesAnalyzed} frame" + (live.latencyMillis?.let { " · $it ms" } ?: ""),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                (cameraError ?: live.error)?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
            LGCard(Modifier.fillMaxWidth(), title = "Sumber video") {
                cameras.forEach { cam ->
                    FilterChip(cameraId == cam.id, { cameraId = cam.id; cameraError = null }, label = { Text(cam.label) })
                }
                if (cameras.none { it.facing == CameraOption.Facing.EXTERNAL }) {
                    Text(
                        if (c.cameras.externalCameraSupported) "Capture card UVC belum terdeteksi. Colokkan lalu tunggu beberapa detik."
                        else "Tablet ini tidak melaporkan dukungan kamera USB eksternal; video capture card tidak bisa dibaca. " +
                            "Gunakan kamera belakang yang diarahkan ke TV.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            LGCard(Modifier.fillMaxWidth(), title = "Area subtitle") {
                Text("Baca teks di bawah ${(region * 100).roundToInt()}% tinggi gambar (kotak hijau)", style = MaterialTheme.typography.bodySmall)
                Slider(region, { region = it }, valueRange = 0f..0.9f,
                    onValueChangeFinished = { scope.launch { c.settings.setOcrRegionTop(region) } })
            }
            LGCard(Modifier.fillMaxWidth(), title = "Terbaca sekarang") {
                Text(live.detectedText.ifBlank { "—" }, style = MaterialTheme.typography.bodyMedium)
            }
            if (live.lastSource.isNotBlank()) {
                LGCard(Modifier.fillMaxWidth(), title = "Subtitle terakhir") {
                    Text(live.lastSource, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(live.lastTranslation, style = MaterialTheme.typography.titleMedium)
                }
            }
            OutlinedButton(onClick = { c.cameras.refresh() }, modifier = Modifier.fillMaxWidth()) { Text("Pindai ulang kamera") }
        }
    }
}
