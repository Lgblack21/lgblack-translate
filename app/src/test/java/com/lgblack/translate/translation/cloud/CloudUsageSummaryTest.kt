package com.lgblack.translate.translation.cloud

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CloudUsageSummaryTest {
    @Test fun accumulatesCostExactly() {
        var s = CloudUsageSummary()
        repeat(1000) { s = s.plus(CloudUsage(lines = 2, inputTokens = 120, outputTokens = 30, costUsd = 0.000027)) }
        assertEquals(1000L, s.requests)
        assertEquals(2000L, s.lines)
        assertEquals(0.027, s.totalCostUsd, 1e-12)
        assertNull(s.estimatedRemainingUsd)
    }

    @Test fun remainingBalanceCountsOnlyUsageAfterItWasSet() {
        var s = CloudUsageSummary().plus(CloudUsage(1, 0, 0, 1.0)) // spent before the balance was entered
        s = s.withBalance(5.0, nowMillis = 42)
        assertEquals(5.0, s.estimatedRemainingUsd!!, 1e-12)
        s = s.plus(CloudUsage(1, 0, 0, 0.25)).plus(CloudUsage(1, 0, 0, null))
        assertEquals(4.75, s.estimatedRemainingUsd!!, 1e-12)
        assertEquals(0.25, s.costSinceBalanceUsd, 1e-12)
        assertEquals(1L, s.unpricedRequests)
        assertEquals(42L, s.balanceSetAtMillis)
    }

    @Test fun formatsSmallAndNormalAmounts() {
        assertEquals("$4.97", CloudUsageSummary.formatUsd(4.9712))
        assertEquals("$0.0031", CloudUsageSummary.formatUsd(0.00312))
        assertEquals("$0.00", CloudUsageSummary.formatUsd(0.0))
    }
}
