package org.signalpilot.core

import org.junit.Assert.*
import org.junit.Test

class SurveyTest {
    @Test fun separateAndReplace() {
        val f = Floor().mark(0, Reading(Radio.NR, -90)).mark(0, Reading(Radio.LTE, -115))
        assertEquals(setOf(0), f.weak(Radio.LTE))
        assertTrue(f.weak(Radio.NR).isEmpty())
        assertEquals(f, f.mark(0, Reading(Radio.NR, Int.MAX_VALUE)))
        assertEquals(-100, f.mark(0, Reading(Radio.NR, -100)).layer(Radio.NR)[0])
    }
    @Test(expected = IllegalArgumentException::class) fun skipWalls() {
        Floor(walls = setOf(3)).mark(3, Reading(Radio.WIFI, -81))
    }
    @Test fun history() {
        val f = Floor().mark(1, Reading(Radio.WIFI, -81))
        val g = f.mark(1, Reading(Radio.WIFI, -70)).mark(2, Reading(Radio.WIFI, -55))
        assertEquals(11.0, g.change(f, Radio.WIFI))
        assertNull(g.change(f.copy(name = "Elsewhere"), Radio.WIFI))
        assertNull(g.change(f.copy(rows = 5), Radio.WIFI))
        assertNull(g.change(f, Radio.LTE))
        assertEquals("C1", g.label(g.best(Radio.WIFI)!!))
    }
    @Test fun placement() {
        val f = Floor(walls = setOf(5)).mark(0, Reading(Radio.WIFI, -48)).mark(3, Reading(Radio.WIFI, -75))
        assertNull(f.routerTrial())
        assertEquals(9, f.mark(12, Reading(Radio.WIFI, -80)).routerTrial())
    }
    @Test fun bandsAndOverlap() {
        val c = channels(listOf(AirSignal(2417,-60), AirSignal(5180,-80,80,5210),
            AirSignal(5240,-50), AirSignal(5955,-55), AirSignal(2462,0)))
        assertEquals(1, c.first().overlap)
        assertEquals(0, c.first().count)
        assertEquals(0, c.single { it.number == 6 }.pressure)
        assertEquals(2, c.single { it.number == 48 }.overlap)
        assertEquals(1, c.last().number)
    }

    @Test fun specialFrequenciesAndUnsupportedAreHandled() {
        val result = channels(listOf(
            AirSignal(2484, -60),
            AirSignal(5935, -55),
            AirSignal(8000, -70)
        ))

        assertEquals(14, result.single { it.mhz == 2484 }.number)
        assertEquals(2, result.single { it.mhz == 5935 }.number)
        assertFalse(result.any { it.mhz == 8000 })
    }
}
