package com.lgblack.translate.translation

/**
 * Splits a recognised utterance into subtitle-sized chunks at sentence boundaries.
 * A long utterance (up to 12 s of speech) would otherwise become an unreadable wall of text.
 */
object SentenceSegmenter {
    private val boundary = Regex("(?<=[.!?…])\\s+(?=[\"'A-Z0-9])")

    fun sentences(text: String): List<String> =
        text.trim().split(boundary).map { it.trim() }.filter { it.isNotEmpty() }

    /** Groups sentences into chunks of at most [maxChars] (a single long sentence stays whole). */
    fun chunks(text: String, maxChars: Int = 110): List<String> {
        val out = mutableListOf<String>()
        val current = StringBuilder()
        for (s in sentences(text)) {
            if (current.isNotEmpty() && current.length + 1 + s.length > maxChars) {
                out += current.toString(); current.clear()
            }
            if (current.isNotEmpty()) current.append(' ')
            current.append(s)
        }
        if (current.isNotEmpty()) out += current.toString()
        return out
    }
}
