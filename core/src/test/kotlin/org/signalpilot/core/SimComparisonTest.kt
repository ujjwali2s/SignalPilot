package org.signalpilot.core

import org.junit.Assert.*
import org.junit.Test

class SimComparisonTest {
    private val a = SimLine(SimKey(11, 0, "Same"), true, false, listOf(Reading(Radio.LTE, -100)))
    private val b = SimLine(SimKey(13, 1, "Same"), false, true, listOf(Reading(Radio.LTE, -85)))
    private val ready = SimState(SimAccess.READY, listOf(a,b))

    @Test fun onlyActiveCellularGetsATest() {
        assertEquals(b.key, ready.testOwner(Route.MOBILE))
        Route.values().filterNot { it == Route.MOBILE }.forEach { assertNull(ready.testOwner(it)) }
        assertNull(ready.copy(access = SimAccess.PERMISSION).testOwner(Route.MOBILE))
    }
    @Test fun ambiguousOrUnknownData() {
        assertNull(ready.copy(lines = listOf(a)).testOwner(Route.MOBILE))
        assertNull(ready.copy(lines = listOf(a.copy(activeData = true), b)).testOwner(Route.MOBILE))
    }
    @Test fun sameOperatorSeparateSlots() {
        assertTrue(compareSims(ready.lines, emptyMap()).first().contains("SIM 2 · Same leads by 15 dB"))
        assertTrue(compareSims(listOf(a), emptyMap()).isEmpty())
    }
    @Test fun signalRequiresComparableData() {
        for (reading in listOf(Reading(Radio.NR, -70), Reading(Radio.LTE, Int.MAX_VALUE))) {
            assertTrue(compareSims(listOf(a, b.copy(readings = listOf(reading))), emptyMap()).first().startsWith("No shared"))
        }
        val close = b.copy(readings = listOf(Reading(Radio.LTE, -96)))
        assertTrue(compareSims(listOf(a, close), emptyMap()).first().contains("within"))
    }
    @Test fun compareMeasurementsSeparately() {
        val x = Performance(10.0, summarize(listOf(15.0)), null, 4.0, 10.0)
        val y = x.copy(echo = summarize(listOf(30.0)), downMbps = 8.0, upMbps = 10.1)
        fun findings(other: Performance) = compareSims(ready.lines, mapOf(a.key to SimTest(x, 1), b.key to SimTest(other, 2)))
        assertTrue(findings(y).contains("Lower delay · SIM 1 · Same"))
        assertTrue(findings(y).contains("Faster download · SIM 2 · Same"))
        assertTrue(findings(y).contains("Faster upload · Within 5%."))
        assertFalse(findings(y.copy(tcp = y.echo, downMbps = null)).any { it.startsWith("Lower") || it.startsWith("Faster download") })
    }
}
