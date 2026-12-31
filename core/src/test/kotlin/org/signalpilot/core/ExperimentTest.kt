package org.signalpilot.core

import org.junit.Assert.*
import org.junit.Test

class ExperimentTest {
    private val rules = LabRules()
    private fun wifi(time: Long, dbm: Int? = -85) =
        Observation(time, Route.WIFI, true, null, null, Reading(Radio.WIFI, dbm))
    private fun mobile(time: Long, radio: Radio? = Radio.LTE, id: Int? = 1) =
        Observation(time, Route.MOBILE, true, id, radio, radio?.let { Reading(it, -115) })
    private fun run(vararg readings: Observation, config: LabRules = rules) =
        readings.fold(Experiment()) { state, observation -> state.accept(observation, config) }

    @Test fun firesOncePerWeakRun() {
        val state = run(wifi(0), wifi(2000), wifi(4000), wifi(6000))
        assertEquals(1, state.events.count { it.action != null })
        assertEquals(0, state.accept(wifi(8000, -75), rules).weak)
        assertEquals(0, state.accept(wifi(8000, -127), rules).weak)
    }
    @Test fun userThresholdsAndActions() {
        val r = rules.copy(wifiDbm = -65, persistence = 2, freeze = true)
        val state = run(wifi(0, -68), wifi(2000, -69), config = r)
        assertTrue(state.frozen)
        assertSame(state, state.accept(wifi(4000), r))
        assertFalse(state.resume().frozen)
        assertNull(state.resume().previous)
        assertFalse(run(wifi(0), wifi(2000), config = r.copy(watchPower = false)).frozen)
    }
    @Test fun knownTechOnlyOnSameSim() {
        val state = run(mobile(0), mobile(2000, Radio.NR), mobile(4000), mobile(6000, Radio.NR))
        assertEquals(3, state.radios.size)
        assertEquals(0, state.routes.size)
        assertEquals(1, state.events.count { it.action != null })
        assertTrue(state.accept(mobile(8000, id = 2), rules).radios.isEmpty())
        assertTrue(state.accept(mobile(8000, null), rules).radios.isEmpty())
        assertTrue(state.accept(mobile(8000, id = null), rules).radios.isEmpty())
        assertTrue(state.accept(wifi(8000), rules).radios.isEmpty())
    }
    @Test fun gapsBreakContinuity() {
        val gap = run(mobile(0), mobile(8000, Radio.NR))
        assertTrue(gap.radios.isEmpty())
        assertEquals(1, gap.weak)
        assertEquals(1, run(mobile(0), mobile(2000, id = 2)).weak)
        assertEquals(0, run(mobile(0, id = null)).weak)
        assertEquals(0, run(wifi(0), wifi(2000).copy(route = Route.UNKNOWN), mobile(4000)).routes.size)
    }
    @Test fun routeWindowExpires() {
        val state = run(wifi(0), mobile(2000), wifi(4000), mobile(6000))
        assertTrue(state.events.last().action!!.contains("route changes"))
        val later = (4..33).fold(state) { s, i -> s.accept(mobile(i * 2000L), rules) }
        assertTrue(later.routes.isEmpty())
    }
    @Test fun validationIsIndependent() {
        val unverified = wifi(0, -50).copy(validated = false)
        val state = run(unverified, unverified.copy(elapsedMs = 2000), unverified.copy(elapsedMs = 4000))
        assertEquals(0, state.weak)
        assertEquals(3, state.unverified)
        assertTrue(state.events.last().action!!.contains("sign-in"))
        assertEquals(0, state.accept(wifi(6000), rules).unverified)
    }
    @Test fun noAlertsWhenDisabledAndBoundedMemory() {
        val disabled = rules.copy(watchChanges = false, watchPower = false, watchValidation = false)
        val end = (0..150).fold(Experiment()) { state, i ->
            state.accept(if (i % 2 == 0) wifi(i * 2000L) else mobile(i * 2000L), disabled)
        }
        assertEquals(80, end.events.size)
        assertTrue(end.events.none { it.action != null })
    }
}
