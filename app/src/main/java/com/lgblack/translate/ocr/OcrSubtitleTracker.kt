package com.lgblack.translate.ocr

/**
 * Turns a noisy stream of per-frame OCR text into "a new subtitle appeared" events.
 *
 * - A text must be seen in [stableFrames] consecutive frames (similar enough) before it is
 *   emitted, filtering out half-faded subtitles and one-frame OCR errors.
 * - Once emitted, the same subtitle (similarity ≥ [sameThreshold]) is not emitted again while
 *   it stays on screen, even if OCR wobbles by a character or two.
 * - After the screen shows no subtitle, the next text is treated as new.
 */
class OcrSubtitleTracker(
    private val stableFrames: Int = 2,
    private val sameThreshold: Float = 0.8f,
    private val minLetters: Int = 3,
) {
    private var candidate: String = ""
    private var candidateCount = 0
    private var lastEmitted: String = ""

    /** Returns the subtitle text to translate, or null when nothing new is confirmed. */
    fun offer(rawText: String): String? {
        val text = rawText.trim()
        if (text.count { it.isLetter() } < minLetters) {
            candidate = ""; candidateCount = 0
            lastEmitted = "" // subtitle disappeared: the next one is new even if identical
            return null
        }
        if (similarity(text, candidate) >= sameThreshold) {
            candidateCount++
            if (text.length > candidate.length) candidate = text // keep the most complete reading
        } else {
            candidate = text; candidateCount = 1
        }
        if (candidateCount >= stableFrames && similarity(candidate, lastEmitted) < sameThreshold) {
            lastEmitted = candidate
            return candidate
        }
        return null
    }

    fun reset() { candidate = ""; candidateCount = 0; lastEmitted = "" }

    companion object {
        private fun norm(s: String) = s.lowercase().filter { it.isLetterOrDigit() }

        /** 1 − normalised Levenshtein distance on letters/digits only (case/punctuation ignored). */
        fun similarity(a: String, b: String): Float {
            val x = norm(a); val y = norm(b)
            if (x.isEmpty() && y.isEmpty()) return 1f
            if (x.isEmpty() || y.isEmpty()) return 0f
            var prev = IntArray(y.length + 1) { it }
            var cur = IntArray(y.length + 1)
            for (i in 1..x.length) {
                cur[0] = i
                for (j in 1..y.length) {
                    cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + if (x[i - 1] == y[j - 1]) 0 else 1)
                }
                val t = prev; prev = cur; cur = t
            }
            return 1f - prev[y.length].toFloat() / maxOf(x.length, y.length)
        }
    }
}
