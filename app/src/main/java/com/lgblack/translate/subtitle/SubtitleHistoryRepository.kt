package com.lgblack.translate.subtitle

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * In-memory subtitle history for the current app session (newest first).
 *
 * Deduplication: a line with the same id replaces the earlier one (e.g. when its
 * translation arrives), and an identical consecutive source text is ignored — this
 * protects against ASR/OCR re-emitting the same sentence.
 * Persistence to Room/D1 is planned for a later milestone.
 */
class SubtitleHistoryRepository(private val maxLines: Int = 500) {
    private val _lines = MutableStateFlow<List<SubtitleLine>>(emptyList())
    val lines: StateFlow<List<SubtitleLine>> = _lines.asStateFlow()

    /** Returns false if the line was dropped as a duplicate. */
    fun add(line: SubtitleLine): Boolean {
        var accepted = true
        _lines.update { current ->
            val existing = current.indexOfFirst { it.id == line.id }
            when {
                existing >= 0 -> current.toMutableList().also { it[existing] = line }
                current.firstOrNull()?.let { normalize(it.source) == normalize(line.source) } == true -> {
                    accepted = false
                    current
                }
                else -> (listOf(line) + current).take(maxLines)
            }
        }
        return accepted
    }

    /**
     * Replaces the line with [id] by `transform(line)` if it is still in the history.
     * Never re-adds a line that was cleared meanwhile. Returns true if a line was updated.
     */
    fun update(id: String, transform: (SubtitleLine) -> SubtitleLine): Boolean {
        var updated = false
        _lines.update { current ->
            val i = current.indexOfFirst { it.id == id }
            if (i < 0) current else current.toMutableList().also { it[i] = transform(it[i]); updated = true }
        }
        return updated
    }

    fun clear() {
        _lines.value = emptyList()
    }

    private fun normalize(s: String) = s.trim().lowercase().replace(Regex("\\s+"), " ")
}
