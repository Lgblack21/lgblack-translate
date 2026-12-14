package com.lgblack.translate.translation

/**
 * Splits a recognised utterance into subtitle-sized chunks at sentence boundaries.
 * A long utterance (up to 20 s of speech) would otherwise become an unreadable wall of text.
 */
object SentenceSegmenter {
    private val boundary = Regex("(?<=[.!?…])\\s+(?=[\"'A-Z0-9])")

    fun sentences(text: String): List<String> =
        text.trim().split(boundary).map { it.trim() }.filter { it.isNotEmpty() }

    /**
     * One subtitle line per sentence. In game dialogue a sentence boundary is usually a change of
     * speaker, so sentences are never glued together; only a sentence longer than [maxChars] is
     * split, at the comma closest to its middle (or kept whole if it has none).
     */
    fun lines(text: String, maxChars: Int = 120): List<String> =
        sentences(text).flatMap { splitLong(it, maxChars) }

    private fun splitLong(sentence: String, maxChars: Int): List<String> {
        if (sentence.length <= maxChars) return listOf(sentence)
        val commas = Regex(",\\s+").findAll(sentence).map { it.range.first }.toList()
        val cut = commas.minByOrNull { kotlin.math.abs(it - sentence.length / 2) } ?: return listOf(sentence)
        val head = sentence.substring(0, cut + 1).trim()
        val tail = sentence.substring(cut + 1).trim()
        if (head.isEmpty() || tail.isEmpty()) return listOf(sentence)
        return splitLong(head, maxChars) + splitLong(tail, maxChars)
    }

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
