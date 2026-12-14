package com.lgblack.translate.subtitle

import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * How long a finished subtitle stays on screen, like subtitles in a film: it disappears a few
 * seconds after it appeared instead of staying until somebody speaks again.
 */
object SubtitleAutoHide {
    /** Extra reading time for long lines: per character beyond [SHORT_LINE_CHARS], capped. */
    private const val SHORT_LINE_CHARS = 40
    private const val MILLIS_PER_EXTRA_CHAR = 40L
    private const val MAX_EXTRA_MILLIS = 3_000L

    /** Display time of [line]; `null` when auto-hide is off ([baseSeconds] ≤ 0). */
    fun displayMillis(line: SubtitleLine, baseSeconds: Int): Long? {
        if (baseSeconds <= 0) return null
        val chars = (line.translated ?: line.source).length
        val extra = ((chars - SHORT_LINE_CHARS).coerceAtLeast(0) * MILLIS_PER_EXTRA_CHAR).coerceAtMost(MAX_EXTRA_MILLIS)
        return baseSeconds * 1_000L + extra
    }

    /** A line counts as shown from the moment its translation (or failure) is on screen. */
    fun isReady(line: SubtitleLine) = line.translated != null || line.translationFailed
}

/**
 * The lines that should be visible now: the history (newest first) while the latest line is
 * fresh, then an empty list once it has been readable for its display time. The timer starts
 * when the latest line is translated and is not restarted by later edits to the same line
 * (e.g. the Claude refinement), so a hidden line never pops back up.
 */
fun Flow<List<SubtitleLine>>.autoHide(
    baseSeconds: Flow<Int>,
    clock: () -> Long = System::currentTimeMillis,
    holdMillis: (SubtitleLine, Int) -> Long? = SubtitleAutoHide::displayMillis,
): Flow<List<SubtitleLine>> = channelFlow {
    var readyId: String? = null
    var readyAt = 0L
    launch {
        combine(this@autoHide, baseSeconds) { lines, seconds -> lines to seconds }.collectLatest { (lines, seconds) ->
            val latest = lines.firstOrNull()
            val hold = latest?.let { holdMillis(it, seconds) }
            if (latest == null || hold == null || !SubtitleAutoHide.isReady(latest)) {
                send(lines)
                return@collectLatest
            }
            if (latest.id != readyId) {
                readyId = latest.id
                readyAt = clock()
            }
            val remaining = readyAt + hold - clock()
            if (remaining > 0) {
                send(lines)
                delay(remaining)
            }
            send(emptyList())
        }
    }
    awaitClose()
}
