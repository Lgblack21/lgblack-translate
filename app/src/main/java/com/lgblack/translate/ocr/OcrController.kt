package com.lgblack.translate.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.lgblack.translate.core.AppLog
import com.lgblack.translate.subtitle.SubtitleHistoryRepository
import com.lgblack.translate.subtitle.SubtitleLine
import com.lgblack.translate.translation.TranslationContext
import com.lgblack.translate.translation.TranslationEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

data class TranslatedBlock(val block: OcrTextBlock, val translation: String?)

sealed interface ImageOcrState {
    data object Idle : ImageOcrState
    data object Processing : ImageOcrState
    data class Done(val bitmap: Bitmap, val blocks: List<TranslatedBlock>, val ocrMillis: Long) : ImageOcrState
    data class Error(val message: String) : ImageOcrState
}

data class LiveOcrState(
    val running: Boolean = false,
    val detectedText: String = "",
    val lastSource: String = "",
    val lastTranslation: String = "",
    val latencyMillis: Long? = null,
    val framesAnalyzed: Int = 0,
    val error: String? = null,
)

/**
 * OCR translation (Milestone 3):
 *  - Image mode: a screenshot / photo is recognised and every text block is translated.
 *  - Live mode: camera or capture-card frames are analysed a few times per second; only the
 *    subtitle area is read, and a subtitle is translated once when it becomes stable.
 */
class OcrController(
    private val context: Context,
    private val ocr: MlKitOcrEngine,
    private val translator: TranslationEngine,
    private val history: SubtitleHistoryRepository,
    private val scope: CoroutineScope,
    /** True if the cloud refiner will improve new live-OCR lines. */
    private val cloudPending: () -> Boolean = { false },
) {
    private val _image = MutableStateFlow<ImageOcrState>(ImageOcrState.Idle)
    val image: StateFlow<ImageOcrState> = _image.asStateFlow()

    private val _live = MutableStateFlow(LiveOcrState())
    val live: StateFlow<LiveOcrState> = _live.asStateFlow()

    private val tracker = OcrSubtitleTracker()
    private val busy = AtomicBoolean(false)
    private var lastFrameAt = 0L
    @Volatile var regionTop: Float = 0.55f
    private var imageJob: Job? = null
    private var counter = 0

    // ---------------- Image mode ----------------

    fun analyzeImage(uri: Uri) {
        imageJob?.cancel()
        imageJob = scope.launch {
            _image.value = ImageOcrState.Processing
            try {
                val bitmap = withContext(Dispatchers.IO) { decode(uri) }
                val result = ocr.recognize(InputImage.fromBitmap(bitmap, 0))
                AppLog.i(TAG, "Image OCR: ${result.blocks.size} blocks in ${result.millis} ms")
                val translated = mutableListOf<TranslatedBlock>()
                for (b in result.blocks) {
                    val text = b.text.replace('\n', ' ').trim()
                    val t = runCatching { translator.translate(text, TranslationContext(domain = "screen")).text }
                        .onFailure { if (it is CancellationException) throw it; AppLog.w(TAG, "Block translation failed", it) }
                        .getOrNull()
                    translated += TranslatedBlock(b, t)
                    _image.value = ImageOcrState.Done(bitmap, translated.toList(), result.millis)
                    if (t != null) addHistory(text, t, null)
                }
                _image.value = ImageOcrState.Done(bitmap, translated.toList(), result.millis)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.e(TAG, "Image OCR failed", e)
                _image.value = ImageOcrState.Error(e.message ?: "Gagal membaca gambar")
            }
        }
    }

    fun clearImage() { imageJob?.cancel(); _image.value = ImageOcrState.Idle }

    private fun decode(uri: Uri): Bitmap {
        val src = ImageDecoder.createSource(context.contentResolver, uri)
        return ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
            // Keep memory bounded: OCR does not need more than ~2560 px on the long side.
            val long = maxOf(info.size.width, info.size.height)
            if (long > 2560) {
                val s = 2560f / long
                decoder.setTargetSize((info.size.width * s).toInt(), (info.size.height * s).toInt())
            }
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    }

    // ---------------- Live mode ----------------

    fun setLiveRunning(running: Boolean) {
        tracker.reset()
        _live.update { LiveOcrState(running = running, lastSource = it.lastSource, lastTranslation = it.lastTranslation) }
    }

    /**
     * Called by the camera analyzer for every frame. Frames are dropped while the previous one
     * is still being processed or if they arrive faster than [MIN_INTERVAL_MS]. [release] must be
     * called exactly once, when the image buffer can be returned to the camera.
     */
    fun onFrame(image: InputImage, release: () -> Unit) {
        val now = System.currentTimeMillis()
        if (!_live.value.running || now - lastFrameAt < MIN_INTERVAL_MS || !busy.compareAndSet(false, true)) {
            release(); return
        }
        lastFrameAt = now
        scope.launch {
            try {
                val result = try { ocr.recognize(image) } finally { release() }
                val text = SubtitleRegionExtractor.extract(result, regionTop)
                _live.update { it.copy(detectedText = text, framesAnalyzed = it.framesAnalyzed + 1, error = null) }
                val confirmed = tracker.offer(text) ?: return@launch
                val t0 = System.nanoTime()
                val translated = translator.translate(confirmed, TranslationContext(domain = "subtitle")).text
                val latency = (System.nanoTime() - t0) / 1_000_000 + result.millis
                _live.update { it.copy(lastSource = confirmed, lastTranslation = translated, latencyMillis = latency) }
                addHistory(confirmed, translated, latency)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.e(TAG, "Live OCR failed", e)
                _live.update { it.copy(error = e.message ?: "OCR gagal") }
            } finally {
                busy.set(false)
            }
        }
    }

    private fun addHistory(source: String, translated: String, latency: Long?) {
        history.add(
            SubtitleLine(
                id = "ocr-${System.currentTimeMillis()}-${counter++}",
                source = source,
                translated = translated,
                timestampMillis = System.currentTimeMillis(),
                origin = SubtitleLine.Origin.OCR,
                latencyMillis = latency,
                provider = SubtitleLine.PROVIDER_MLKIT,
                awaitingCloud = cloudPending(),
            )
        )
    }

    private companion object {
        const val TAG = "Ocr"
        const val MIN_INTERVAL_MS = 350L // ≈3 analyses per second
    }
}
