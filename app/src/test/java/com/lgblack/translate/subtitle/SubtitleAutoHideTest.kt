package com.lgblack.translate.subtitle

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.cancel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleAutoHideTest {
    private fun line(id: String, translated: String? = "Ayo pergi.", source: String = "Let's go.") =
        SubtitleLine(id, source, translated, 0L, SubtitleLine.Origin.SPEECH)

    @Test fun displayTimeGrowsWithLengthAndIsCapped() {
        assertNull(SubtitleAutoHide.displayMillis(line("a"), 0))
        assertEquals(4_000L, SubtitleAutoHide.displayMillis(line("a"), 4))
        assertEquals(4_400L, SubtitleAutoHide.displayMillis(line("a", translated = "x".repeat(50)), 4))
        assertEquals(7_000L, SubtitleAutoHide.displayMillis(line("a", translated = "x".repeat(500)), 4))
    }

    @Test fun lineHidesAfterItsTimeAndRefinementDoesNotBringItBack() = runBlocking {
        val scope = CoroutineScope(Dispatchers.Default)
        val history = MutableStateFlow<List<SubtitleLine>>(emptyList())
        val onScreen = history.autoHide(flowOf(4), holdMillis = { _, _ -> 150L })
            .stateIn(scope, SharingStarted.Eagerly, emptyList())
        try {
            // Untranslated line stays up (shows "…") — the timer has not started.
            history.value = listOf(line("u0.0", translated = null))
            delay(300)
            assertEquals(1, onScreen.value.size)
            // Translation arrives: visible, then gone after the hold time.
            history.value = listOf(line("u0.0"))
            withTimeout(1_000) { onScreen.first { it.isNotEmpty() && it[0].translated != null } }
            withTimeout(1_000) { onScreen.first { it.isEmpty() } }
            // A late Claude refinement of the same line must not re-show it.
            history.value = listOf(line("u0.0", translated = "Ayo cabut."))
            delay(100)
            assertTrue(onScreen.value.isEmpty())
            // A new line shows up again (with the previous one in the list for the dimmed row).
            history.value = listOf(line("u1.0"), line("u0.0"))
            withTimeout(1_000) { onScreen.first { it.firstOrNull()?.id == "u1.0" } }
            assertEquals(2, onScreen.value.size)
        } finally {
            scope.cancel()
        }
    }

    @Test fun zeroSecondsKeepsLinesUntilTheNextOne() = runBlocking {
        val lines = listOf(line("a"))
        val shown = flowOf(lines).autoHide(flowOf(0)).first()
        assertEquals(lines, shown)
    }
}
