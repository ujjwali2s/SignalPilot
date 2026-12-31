package org.signalpilot.core

import org.junit.Assert.*
import org.junit.Test

class TelemetryTest {
    private val wifi = Snapshot(Route.WIFI, true, wifi = Reading(Radio.WIFI, -56), operator = "secret")
    private val cell = Snapshot(Route.MOBILE, cellular = listOf(Reading(Radio.NR, -95, Int.MAX_VALUE, 12)))
    @Test fun noIdentifiers() {
        val fields = Telemetry.capture(10, wifi).fields()
        assertFalse(fields.toString().contains("secret"))
        assertFalse(fields.containsKey("operator"))
        assertEquals(-56, fields["wifiDbm"])
        assertNull(fields["nrRsrp"])
        assertNull(Telemetry.capture(11, cell).fields()["nrRsrq"])
    }
    @Test fun onlyTransitions() {
        val log = LogWindow().append(Telemetry.capture(0, wifi))
            .append(Telemetry.capture(1, wifi)).append(Telemetry.capture(2, cell))
        assertEquals(3, log.samples.size)
        assertEquals(4, log.events.size)
        assertTrue(log.events.any { it.description == "Internet validation lost" })
        assertTrue(log.events.any { it.description == "5G reading available" })
    }
    @Test fun bounded() {
        val log = (1L..400L).fold(LogWindow()) { buffer, time ->
            buffer.append(Telemetry.capture(time, if (time % 2 == 0L) wifi else cell))
        }
        assertEquals(300, log.samples.size)
        assertEquals(101L, log.samples.first().timeMs)
        assertEquals(100, log.events.size)
        assertEquals(400L, log.events.last().timeMs)
    }
    @Test fun csv() {
        val data = exportCsv(listOf(Telemetry.capture(20, wifi).fields(),
            NetworkEvent(21, "=sum(1,2) \"quoted\"").fields()))
        assertTrue(data.contains(",95,-56,"))
        assertTrue(data.contains("\"'=sum(1,2) \"\"quoted\"\"\""))
        assertFalse(data.contains("null"))
        assertTrue(data.endsWith("\r\n"))
    }
}
