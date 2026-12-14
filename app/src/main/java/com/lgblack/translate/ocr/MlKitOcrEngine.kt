package com.lgblack.translate.ocr

import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.lgblack.translate.core.await

/**
 * On-device Latin text recognition (ML Kit, model bundled in the APK — works offline).
 * Bounding boxes come back in upright coordinates of the rotated image.
 */
class MlKitOcrEngine {
    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    suspend fun recognize(image: InputImage): OcrResult {
        val t0 = System.nanoTime()
        val text = recognizer.process(image).await()
        val rotated = image.rotationDegrees % 180 != 0
        val w = if (rotated) image.height else image.width
        val h = if (rotated) image.width else image.height
        val blocks = text.textBlocks.mapNotNull { b ->
            val bb = b.boundingBox ?: return@mapNotNull null
            OcrTextBlock(
                text = b.text,
                box = Box(bb.left, bb.top, bb.right, bb.bottom),
                lines = b.lines.mapNotNull { l ->
                    l.boundingBox?.let { OcrLine(l.text, Box(it.left, it.top, it.right, it.bottom)) }
                },
            )
        }
        return OcrResult(blocks, w, h, (System.nanoTime() - t0) / 1_000_000)
    }

    fun close() = recognizer.close()
}
