package org.signalpilot.core

import org.junit.Assert.*
import org.junit.Test

class PerformanceTest {
    @Test fun medianAndJitter() {
        val result = summarize(listOf(30.0, 10.0, 20.0, 60.0))
        assertEquals(25.0, result.medianMs)
        assertEquals(70.0 / 3, result.jitterMs)
        assertEquals(0.0, result.lossPercent)
    }
    @Test fun gapsAreNotZeroOrAdjacent() {
        val result = summarize(listOf(1.0, null, 40.0, 42.0))
        assertEquals(25.0, result.lossPercent)
        assertEquals(40.0, result.medianMs)
        assertEquals(2.0, result.jitterMs)
    }
    @Test fun missing() {
        assertNull(summarize(emptyList()).lossPercent)
        assertNull(summarize(listOf(null)).medianMs)
        assertNull(summarize(listOf(9.0)).jitterMs)
    }
    @Test fun rates() {
        assertEquals(8.0, throughputMbps(1000000, 1000000, 1000000000))
        assertNull(throughputMbps(100, 99, 1000))
        assertNull(throughputMbps(100, 100, 0))
    }
    @Test fun fallbackIsIndependent() {
        val report = Performance(4.0, summarize(listOf(null)), summarize(listOf(10.0, 40.0)), null, null)
        assertTrue(report.assessment.startsWith("Variable"))
        assertEquals(0.0, report.timing?.lossPercent)
    }
}
