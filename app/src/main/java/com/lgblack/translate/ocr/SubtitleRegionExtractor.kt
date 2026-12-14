package com.lgblack.translate.ocr

/**
 * Picks the subtitle text out of an OCR result: lines whose centre lies in the lower part of
 * the frame (below [regionTop] × height), ordered top→bottom, left→right, joined into one string.
 * Tiny text (HUD counters, logos) is ignored.
 */
object SubtitleRegionExtractor {
    fun extract(result: OcrResult, regionTop: Float, minLineHeightFraction: Float = 0.018f): String {
        if (result.imageHeight <= 0) return ""
        val topPx = (result.imageHeight * regionTop.coerceIn(0f, 1f)).toInt()
        val minH = (result.imageHeight * minLineHeightFraction).toInt()
        return result.blocks.asSequence()
            .flatMap { it.lines.asSequence() }
            .filter { it.box.centerY >= topPx && it.box.height >= minH }
            .filter { line -> line.text.count { it.isLetter() } >= 2 }
            .sortedWith(compareBy({ it.box.top / maxOf(1, minH) }, { it.box.left }))
            .joinToString(" ") { it.text.trim() }
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
