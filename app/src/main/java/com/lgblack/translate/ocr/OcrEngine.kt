package com.lgblack.translate.ocr

/** Axis-aligned box in upright image pixel coordinates (pure, JVM-testable). */
data class Box(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width get() = right - left
    val height get() = bottom - top
    val centerY get() = (top + bottom) / 2
}

data class OcrLine(val text: String, val box: Box)

data class OcrTextBlock(val text: String, val box: Box, val lines: List<OcrLine>)

/** Result for one image; [imageWidth]/[imageHeight] are upright (rotation already applied). */
data class OcrResult(
    val blocks: List<OcrTextBlock>,
    val imageWidth: Int,
    val imageHeight: Int,
    val millis: Long,
)
