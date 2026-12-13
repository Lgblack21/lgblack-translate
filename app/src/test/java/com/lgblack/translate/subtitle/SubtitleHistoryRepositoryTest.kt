package com.lgblack.translate.subtitle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleHistoryRepositoryTest {
    private fun line(id: String, src: String, dst: String? = null) =
        SubtitleLine(id, src, dst, 0L, SubtitleLine.Origin.SPEECH)

    @Test fun newestFirst() {
        val repo = SubtitleHistoryRepository()
        repo.add(line("1", "Hello"))
        repo.add(line("2", "World"))
        assertEquals(listOf("2", "1"), repo.lines.value.map { it.id })
    }

    @Test fun sameIdReplacesInPlace() {
        val repo = SubtitleHistoryRepository()
        repo.add(line("1", "Hello"))
        repo.add(line("2", "Bye"))
        assertTrue(repo.add(line("1", "Hello", "Halo")))
        assertEquals(2, repo.lines.value.size)
        assertEquals("Halo", repo.lines.value.first { it.id == "1" }.translated)
    }

    @Test fun consecutiveDuplicateTextIsDropped() {
        val repo = SubtitleHistoryRepository()
        repo.add(line("1", "Watch out!"))
        assertFalse(repo.add(line("2", "  watch   OUT! ")))
        assertEquals(1, repo.lines.value.size)
    }

    @Test fun capacityIsBounded() {
        val repo = SubtitleHistoryRepository(maxLines = 3)
        (1..5).forEach { repo.add(line("$it", "line $it")) }
        assertEquals(listOf("5", "4", "3"), repo.lines.value.map { it.id })
    }
}
