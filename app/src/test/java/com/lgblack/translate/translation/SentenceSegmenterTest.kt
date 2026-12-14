package com.lgblack.translate.translation

import org.junit.Assert.assertEquals
import org.junit.Test

class SentenceSegmenterTest {
    @Test fun splitsSentences() {
        assertEquals(
            listOf("Ask not what your country can do for you.", "Ask what you can do for your country"),
            SentenceSegmenter.sentences("Ask not what your country can do for you. Ask what you can do for your country"),
        )
    }

    @Test fun keepsAbbreviationLikeLowercaseContinuation() {
        assertEquals(1, SentenceSegmenter.sentences("Wait... what is that?").size)
    }

    @Test fun shortUtteranceIsOneChunk() {
        assertEquals(listOf("Run! Get to the boat!"), SentenceSegmenter.chunks("Run! Get to the boat!"))
    }

    @Test fun longUtteranceIsSplitIntoReadableChunks() {
        val text = "We need to move now. The bridge is about to collapse and the enemy is right behind us. " +
            "Grab the supplies. Meet me at the extraction point before nightfall."
        val chunks = SentenceSegmenter.chunks(text, maxChars = 110)
        assertEquals(2, chunks.size)
        chunks.forEach { assert(it.length <= 110) }
        assertEquals(text, chunks.joinToString(" "))
    }

    @Test fun emptyInput() {
        assertEquals(emptyList<String>(), SentenceSegmenter.chunks("   "))
    }
}
