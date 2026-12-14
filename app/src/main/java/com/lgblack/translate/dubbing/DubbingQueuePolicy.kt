package com.lgblack.translate.dubbing

/**
 * Decides what the dub should say so it stays close to the on-screen dialogue (pure, tested).
 *
 * - Each line is spoken at most once.
 * - Lines older than [maxAgeMillis] are skipped (no reading out stale subtitles).
 * - If the TTS engine already has [maxBacklog] utterances pending, the queue is flushed and
 *   only the newest line is spoken: being in sync matters more than completeness.
 */
class DubbingQueuePolicy(
    private val maxAgeMillis: Long = 8_000,
    private val maxBacklog: Int = 2,
    private val rememberIds: Int = 500,
) {
    sealed interface Decision {
        data object Skip : Decision
        data class Speak(val text: String, val flush: Boolean) : Decision
    }

    private val seen = LinkedHashSet<String>()

    /** Marks ids as already handled (e.g. history that existed before dubbing was switched on). */
    fun markSeen(ids: Collection<String>) { ids.forEach(::remember) }

    fun decide(id: String, text: String?, createdAtMillis: Long, nowMillis: Long, pendingInEngine: Int): Decision {
        if (text.isNullOrBlank() || text == "…") return Decision.Skip // not translated yet: decide later
        if (id in seen) return Decision.Skip
        remember(id)
        if (nowMillis - createdAtMillis > maxAgeMillis) return Decision.Skip
        return Decision.Speak(text.trim(), flush = pendingInEngine >= maxBacklog)
    }

    private fun remember(id: String) {
        seen += id
        if (seen.size > rememberIds) seen.remove(seen.first())
    }
}
