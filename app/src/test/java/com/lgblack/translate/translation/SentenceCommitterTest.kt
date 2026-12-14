package com.lgblack.translate.translation

import org.junit.Assert.assertEquals
import org.junit.Test

class SentenceCommitterTest {
    @Test fun sentenceIsCommittedOnlyOnceStableAndFollowedBySpeech() {
        val c = SentenceCommitter()
        // Boundary just appeared, only one word after it: not yet.
        assertEquals(emptyList<String>(), c.onPartial("u", "Don't lie to me. Fine").committed)
        // Two words after it and unchanged since the last partial: committed.
        val u = c.onPartial("u", "Don't lie to me. Fine I was")
        assertEquals(listOf("Don't lie to me."), u.committed)
        assertEquals("Fine I was", u.pending)
        // Later partials only show the remainder; the Final returns only what is left.
        assertEquals("Fine I was with Jason", c.onPartial("u", "Don't lie to me. Fine I was with Jason").pending)
        assertEquals(listOf("Fine, I was with Jason."), c.onFinal("u", "Don't lie to me. Fine, I was with Jason."))
    }

    @Test fun changedSentenceIsNotCommitted() {
        val c = SentenceCommitter()
        c.onPartial("u", "Where the hell were you? I was")
        // The recogniser revised the first sentence: wait for it to read the same twice.
        assertEquals(emptyList<String>(), c.onPartial("u", "Where the hell were you last night? I was").committed)
        assertEquals(
            listOf("Where the hell were you last night?"),
            c.onPartial("u", "Where the hell were you last night? I was at").committed,
        )
    }

    @Test fun repunctuatedEarlierTextDoesNotDuplicateLines() {
        val c = SentenceCommitter()
        c.onPartial("u", "Relax. I got a plan")
        assertEquals(listOf("Relax."), c.onPartial("u", "Relax. I got a plan you").committed)
        // The model later merges "Relax. I" into "Relax, I": the committed word is still skipped.
        assertEquals(listOf("I got a plan, you know."), c.onFinal("u", "Relax, I got a plan, you know."))
    }

    @Test fun newUtteranceStartsFresh() {
        val c = SentenceCommitter()
        c.onPartial("u1", "Go now. Move it")
        c.onPartial("u1", "Go now. Move it")
        assertEquals(listOf("Okay. Coming."), listOf(c.onFinal("u2", "Okay. Coming.").joinToString(" ")))
        assertEquals("Hey", c.onPartial("u3", "Hey").pending)
    }

    @Test fun finalWithoutPartialsIsSplitPerSentence() {
        assertEquals(listOf("Run!", "Get to the boat!"), SentenceCommitter().onFinal("u", "Run! Get to the boat!"))
    }
}
