package org.signalpilot.core

import org.junit.Assert.*
import org.junit.Test

class DoctorTest {
    private val lte = Reading(Radio.LTE, -85, -10, 15)
    private val mobile = Snapshot(Route.MOBILE, true, cellular = listOf(lte))
    @Test fun missingMetrics() {
        val invalid = Reading(Radio.NR, Int.MAX_VALUE, Int.MAX_VALUE, Int.MAX_VALUE)
        assertNull(invalid.strength)
        assertNull(invalid.quality)
        assertNull(invalid.noiseRatio)
        assertNull(diagnose(mobile.copy(cellular = listOf(invalid))).score)
        assertNull(Reading(Radio.WIFI, -127).strength)
    }
    @Test fun routeIsolation() {
        assertNull(diagnose(mobile.copy(route = Route.VPN)).score)
        assertNull(diagnose(mobile.copy(route = Route.WIFI)).score)
        assertEquals(45, diagnose(mobile.copy(route = Route.WIFI, wifi = Reading(Radio.WIFI, -82))).score)
    }
    @Test fun connectivityFirst() {
        assertEquals(0, diagnose(Snapshot(Route.NONE)).score)
        assertNull(diagnose(mobile.copy(validated = false)).score)
        assertEquals("Sign-in required", diagnose(mobile.copy(portal = true)).title)
    }
    @Test fun qualityPenalty() {
        assertEquals(95, diagnose(mobile).score)
        assertEquals(70, diagnose(mobile.copy(cellular = listOf(lte.copy(sinr = 2)))).score)
        assertEquals(20, diagnose(mobile.copy(cellular = listOf(Reading(Radio.NR, -115, -18)))).score)
    }
    @Test fun thresholds() {
        assertEquals(75, diagnose(mobile.copy(cellular = listOf(lte.copy(dbm = -110)))).score)
        assertEquals(95, diagnose(Snapshot(Route.WIFI, true, wifi = Reading(Radio.WIFI, -60))).score)
    }
}
