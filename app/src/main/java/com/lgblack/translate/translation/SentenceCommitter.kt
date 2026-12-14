package com.lgblack.translate.translation

/**
 * Commits finished sentences while an utterance is still being recognised.
 *
 * Why: in fast game dialogue characters answer each other with pauses of 0.1–0.4 s, too short
 * for end-of-speech detection, so one "utterance" can hold a whole exchange (measured: ten lines
 * of a two-voice dialogue became a single 12 s final). The streaming recogniser does punctuate
 * those turns ("Where were you? I was at the club."), so a sentence that is followed by more
 * speech is treated as finished and becomes its own subtitle line straight away.
 *
 * A sentence is committed only when it is stable: it is followed by at least [minTailWords]
 * words and it read the same in the previous partial. Committed text is tracked by word count,
 * which survives the recogniser re-punctuating earlier text ("Fine. I was" → "Fine, I was").
 * Not thread-safe; use from one collector.
 */
class SentenceCommitter(private val minTailWords: Int = 2) {
    data class Update(
        /** Sentences that became final with this partial, in order. */
        val committed: List<String>,
        /** The part of the utterance still being spoken (for the live preview). */
        val pending: String,
    )

    private var utteranceId: String? = null
    private var committedWords = 0
    private var previous: List<String> = emptyList()

    fun onPartial(utteranceId: String, text: String): Update {
        if (utteranceId != this.utteranceId) reset(utteranceId)
        val rest = SentenceSegmenter.sentences(remainder(text))
        val committed = mutableListOf<String>()
        var tail = rest.sumOf { wordCount(it) }
        for ((i, sentence) in rest.withIndex()) {
            if (i == rest.lastIndex) break // the last sentence may still be growing
            tail -= wordCount(sentence)
            if (tail < minTailWords || previous.getOrNull(i) != sentence) break
            committed += sentence
        }
        committedWords += committed.sumOf { wordCount(it) }
        previous = if (committed.isEmpty()) rest else rest.drop(committed.size)
        return Update(committed.flatMap { SentenceSegmenter.lines(it) }, previous.joinToString(" "))
    }

    /** Returns the lines of [text] not yet committed, and starts afresh for the next utterance. */
    fun onFinal(utteranceId: String, text: String): List<String> {
        val skip = if (utteranceId == this.utteranceId) committedWords else 0
        val words = words(text)
        reset(null)
        return SentenceSegmenter.lines(words.drop(skip).joinToString(" "))
    }

    private fun remainder(text: String) = words(text).drop(committedWords).joinToString(" ")

    private fun reset(id: String?) {
        utteranceId = id
        committedWords = 0
        previous = emptyList()
    }

    private companion object {
        val space = Regex("\\s+")
        fun words(text: String) = text.trim().split(space).filter { it.isNotEmpty() }
        fun wordCount(text: String) = words(text).size
    }
}
