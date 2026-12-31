package org.signalpilot.core

import org.junit.Assert.*
import org.junit.Test

class NetworkDoctorTest {
    private val good = Performance(30.0, Timing(20.0, 2.0, 0, 8), null, 20.0, 10.0)
    private val wifi = Snapshot(Route.WIFI, true, wifi = Reading(Radio.WIFI, -52))
    private fun assess(test: Performance = good, goal: Goal = Goal.GENERAL, snapshot: Snapshot = wifi) =
        Checkup.capture(100L, snapshot, test).assess(goal)

    @Test fun goodResultsAndWeights() {
        for (goal in Goal.entries) {
            assertEquals(100, Factor.entries.sumOf { it.weight(goal) })
            assertTrue(assess(goal = goal).score!! in 95..100)
            assertEquals("No clear bottleneck", assess(goal = goal).findings.single().title)
        }
    }

    @Test fun profilesPrioritizeDifferentSymptoms() {
        val lag = good.copy(echo = Timing(125.0, 24.0, 0, 8))
        assertTrue(assess(lag, Goal.GAMING).score!! < assess(lag).score!!)
        val lowUpload = good.copy(upMbps = 1.1)
        val call = assess(lowUpload, Goal.CALL)
        assertTrue(call.score!! < assess(lowUpload, Goal.GAMING).score!!)
        assertTrue(call.findings.any { it.title == "Limited video upload" })
    }

    @Test fun poorLinkIsNotCongestion() {
        val weak = wifi.copy(wifi = Reading(Radio.WIFI, -85))
        val slow = good.copy(downMbps = 0.5, echo = Timing(360.0, 50.0, 0, 8))
        val result = assess(slow, snapshot = weak)
        assertTrue(result.findings.any { it.title == "Weak signal" })
        assertFalse(result.findings.any { it.title.contains("congestion") })
        assertEquals(Confidence.LOW, assess(slow).findings.single { it.title.contains("congestion") }.confidence)
    }

    @Test fun cellularInterferenceIsTentative() {
        val sample = Snapshot(Route.MOBILE, true, cellular = listOf(Reading(Radio.LTE, -83, -17, 4)))
        assertEquals(Confidence.LOW, assess(snapshot = sample).findings.single().confidence)
        assertEquals("No clear bottleneck", assess(snapshot = wifi.copy(cellular = sample.cellular)).findings.single().title)
    }

    @Test fun dnsIsSeparate() {
        val result = assess(good.copy(dnsMs = 500.0))
        assertEquals(15, result.ratings[Factor.DNS])
        assertEquals("Slow DNS lookup", result.findings.single().title)
        assertNull(assess(good.copy(dnsMs = Double.NaN)).values[Factor.DNS])
    }

    @Test fun partialTests() {
        val incomplete = good.copy(upMbps = null)
        assertNull(assess(incomplete, Goal.CALL).score)
        assertNotNull(assess(incomplete, Goal.GAMING).score)
        assertFalse(Factor.UP in assess(incomplete).values)
        val missing = good.copy(echo = Timing(null, null, 8, 8))
        assertNull(assess(missing).score)
        assertEquals(0.0, assess(missing).values[Factor.REPLIES])
    }

    @Test fun fallbackExcludesFailedEcho() {
        val tcp = good.copy(echo = Timing(null, null, 8, 8), tcp = Timing(28.0, 3.0, 0, 8))
        assertEquals(100.0, assess(tcp).values[Factor.REPLIES])
        val change = compareChecks(assess(), assess(tcp))
        assertNull(change.scoreDelta)
        assertFalse(change.changes.keys.any { it.timing })
        assertTrue(Factor.DOWN in change.changes)
    }

    @Test fun improvementRequiresMatchingFactors() {
        val before = assess(good.copy(downMbps = 1.0))
        val improved = compareChecks(before, assess())
        assertTrue(improved.scoreDelta!! > 0)
        assertEquals(19.0, improved.changes[Factor.DOWN])
        val vpn = assess(snapshot = Snapshot(Route.VPN, true))
        assertNull(compareChecks(before, vpn).scoreDelta)
        assertNotNull(vpn.score)
    }

    @Test(expected = IllegalArgumentException::class)
    fun cannotCompareDifferentGoals() { compareChecks(assess(), assess(goal = Goal.CALL)) }

    @Test(expected = IllegalArgumentException::class)
    fun rejectPortal() { assess(snapshot = wifi.copy(portal = true)) }
}
