package org.signalpilot.core

import org.junit.Assert.*
import org.junit.Test

class CompatibilityTest {
    private val base = DeviceProfile("Example", "Phone X", emptyMap(), 10, 29)
    private val sample = Snapshot(Route.WIFI, cellular = listOf(
        Reading(Radio.NR, -90, -12, 10), Reading(Radio.LTE, -100, Int.MAX_VALUE, 8)))
    @Test fun evidenceDoesNotImplyMode() {
        val result = base.observe(sample, emptyList())
        assertEquals(Evidence.OBSERVED, result.evidence(Capability.NR))
        assertEquals(Evidence.OBSERVED, result.evidence(Capability.SINR))
        assertEquals(Evidence.UNKNOWN, result.evidence(Capability.SA))
        assertEquals(Evidence.UNKNOWN, result.evidence(Capability.NSA))
        assertEquals(Evidence.UNKNOWN, result.evidence(Capability.LTE_QUALITY))
        assertEquals(result, result.observe(Snapshot(Route.NONE), emptyList()))
    }
    @Test fun rejectsSentinels() {
        val reading = Reading(Radio.NR, Int.MAX_VALUE, Int.MAX_VALUE, Int.MAX_VALUE)
        assertEquals(base, base.observe(sample.copy(cellular = listOf(reading)), emptyList()))
        assertFalse(base.matches("", Capability.NR))
    }
    @Test fun secondarySim() {
        val first = SimLine(SimKey(1,0,"A"), true, true, emptyList())
        val other = SimLine(SimKey(2,1,"B"), false, false, sample.cellular)
        val result = base.observe(Snapshot(Route.NONE), listOf(first,other))
        assertEquals(Evidence.OBSERVED, result.evidence(Capability.DUAL))
        assertTrue(result.matches("PHONE  example", Capability.SINR))
        assertTrue(result.matches("android 10"))
        assertTrue(result.limitations().any { "Android 11" in it })
    }
    @Test fun modelAndFeatureMatching() {
        val spec = base.copy(features = mapOf(Capability.NR to Evidence.UNSUPPORTED), region = "India")
        assertTrue(spec.matches("india x"))
        assertFalse(spec.matches("India", Capability.NR))
        assertTrue(base.sameModel(spec.copy(model = "phone x")))
        assertFalse(base.sameModel(spec.copy(model = "phone x pro")))
    }
    @Test fun reportsCannotClaimUnsupportedOrCertified() {
        assertTrue(Capability.entries.none { Evidence.LISTED in it.reportValues() || Evidence.UNSUPPORTED in it.reportValues() })
        assertEquals(setOf(Evidence.UNKNOWN), Capability.BAND.reportValues())
        assertFalse(Evidence.DECLARED in Capability.SINR.reportValues())
    }
}
