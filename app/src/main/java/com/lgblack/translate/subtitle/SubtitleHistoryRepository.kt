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

    fun clear() {
        _lines.value = emptyList()
    }

    private fun normalize(s: String) = s.trim().lowercase().replace(Regex("\\s+"), " ")
}
