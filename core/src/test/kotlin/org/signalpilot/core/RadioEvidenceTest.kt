package org.signalpilot.core

import org.junit.Assert.*
import org.junit.Test

class RadioEvidenceTest {
    private val lte = RadioEvidence(Radio.LTE, Radio.LTE, DisplayHint.NONE)
    private val nr = RadioEvidence(Radio.NR, Radio.NR, DisplayHint.NONE)
    private val mixed = Snapshot(Route.MOBILE, true, cellular = listOf(
        Reading(Radio.LTE, -86), Reading(Radio.NR, -119)
    ))

    @Test fun noGuessFromSignalOrBrandingAlone() {
        assertEquals(RadioMode.UNKNOWN, mixed.evidence.mode)
        for (hint in DisplayHint.entries) {
            val e = RadioEvidence(display = hint)
            assertEquals(RadioMode.UNKNOWN, e.mode)
            assertEquals(Aggregation.UNKNOWN, e.aggregation)
        }
        assertEquals(RadioMode.LTE, lte.copy(display = DisplayHint.NR_ADVANCED).mode)
        assertEquals(RadioMode.NR, nr.copy(display = DisplayHint.NR_ADVANCED).mode)
    }

    @Test fun saAndNsaAreDistinct() {
        assertEquals(RadioMode.NR, nr.mode)
        assertEquals(RadioMode.NSA, lte.copy(display = DisplayHint.NR_NSA).mode)
        assertEquals(RadioMode.NSA, lte.copy(display = DisplayHint.NR_NSA_MMWAVE).mode)
        assertEquals(RadioMode.LTE, lte.mode)
        assertTrue(nr.explanation(Route.WIFI).contains("idle"))
    }

    @Test fun contradictionsDoNotConfirmAggregation() {
        for (e in listOf(lte.copy(displayBase = Radio.NR), nr.copy(display = DisplayHint.LTE_CA),
            nr.copy(display = DisplayHint.NR_NSA))) {
            assertEquals(RadioMode.CONFLICT, e.mode)
            assertEquals(Aggregation.UNKNOWN, e.copy(bandwidthsKhz = listOf(10000,10000)).aggregation)
        }
    }

    @Test fun duplicateWidthsAreLegitimate() {
        val widths = servingBandwidths(intArrayOf(-1, 0, 20000, 20000, Int.MAX_VALUE, 400001))
        assertEquals(listOf(20000,20000), widths)
        assertEquals(Aggregation.MULTIPLE, lte.copy(bandwidthsKhz = widths).aggregation)
        assertEquals(Aggregation.UNKNOWN, nr.copy(bandwidthsKhz = listOf(100000)).aggregation)
    }

    @Test fun onlyCaOverrideIsExplicit() {
        assertEquals(Aggregation.LTE_CA, lte.copy(display = DisplayHint.LTE_CA).aggregation)
        for (hint in listOf(DisplayHint.LTE_PRO, DisplayHint.NR_NSA, DisplayHint.NR_ADVANCED))
            assertEquals(Aggregation.UNKNOWN, lte.copy(display = hint).aggregation)
    }

    @Test fun matchMeasurementToReportedBearer() {
        assertEquals(-119, mixed.copy(evidence = nr).primary?.strength)
        assertEquals(-86, mixed.copy(evidence = lte).primary?.strength)
        assertNull(mixed.copy(evidence = nr, cellular = mixed.cellular.take(1)).primary)
        val wireless = mixed.copy(route = Route.WIFI, evidence = nr, wifi = Reading(Radio.WIFI, -55))
        assertEquals(-55, wireless.primary?.strength)
    }

    @Test fun exportAndTransition() {
        val e = lte.copy(display = DisplayHint.LTE_CA, bandwidthsKhz = listOf(20000,10000))
        val first = Telemetry.capture(1, mixed.copy(evidence = lte))
        val second = Telemetry.capture(2, mixed.copy(evidence = e))
        val window = LogWindow().append(first).append(second).append(second.copy(timeMs = 3))
        assertEquals(2, window.events.size)
        assertEquals("LTE_CA", second.fields()["aggregation"])
        assertTrue(exportCsv(listOf(second.fields())).contains("20000|10000"))
        assertTrue(second.fields().keys.none { "subscription" in it.lowercase() })
    }
}
