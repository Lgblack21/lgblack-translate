package com.lgblack.translate.dubbing

import com.lgblack.translate.dubbing.DubbingQueuePolicy.Decision
import org.junit.Assert.assertEquals
import org.junit.Test

class DubbingQueuePolicyTest {
    @Test fun speaksEachTranslatedLineOnce() {
        val p = DubbingQueuePolicy()
        assertEquals(Decision.Skip, p.decide("a", null, 0, 100, 0))      // not translated yet
        assertEquals(Decision.Speak("Halo", false), p.decide("a", "Halo", 0, 200, 0))
        assertEquals(Decision.Skip, p.decide("a", "Halo", 0, 300, 0))   // already spoken
    }

    @Test fun skipsStaleLines() {
        val p = DubbingQueuePolicy(maxAgeMillis = 8000)
        assertEquals(Decision.Skip, p.decide("old", "Lama", 0, 9000, 0))
    }

    @Test fun flushesWhenBehind() {
        val p = DubbingQueuePolicy(maxBacklog = 2)
        assertEquals(Decision.Speak("Baru", true), p.decide("x", "Baru", 0, 10, 2))
    }

    @Test fun markSeenPreventsReadingOldHistory() {
        val p = DubbingQueuePolicy()
        p.markSeen(listOf("h1", "h2"))
        assertEquals(Decision.Skip, p.decide("h1", "Lama", 0, 1, 0))
        assertEquals(Decision.Speak("Baru", false), p.decide("n1", "Baru", 0, 1, 0))
    }

    @Test fun placeholderIsNotSpoken() {
        assertEquals(Decision.Skip, DubbingQueuePolicy().decide("a", "…", 0, 1, 0))
    }

    @Test fun voiceNames() {
        assertEquals("IDD (offline)", AndroidTtsDubbingEngine.prettyName("id-id-x-idd-local"))
        assertEquals("IDC (online)", AndroidTtsDubbingEngine.prettyName("id-id-x-idc-network"))
        assertEquals("SMTF00", AndroidTtsDubbingEngine.prettyName("id-ID-SMTf00"))
        assertEquals("IDD", AndroidTtsDubbingEngine.prettyName("in_ID_idd"))
        assertEquals("id-ID", AndroidTtsDubbingEngine.prettyName("id-ID"))
    }
}
