package org.signalpilot.core

enum class SimAccess { PERMISSION, UNSUPPORTED, UNAVAILABLE, READY }

// Android subscription IDs are local routing handles. Keep these keys in memory only.
data class SimKey(val subscription: Int, val slot: Int, val operator: String) {
    val label get() = "SIM ${slot + 1} · $operator"
}

data class SimLine(
    val key: SimKey,
    val defaultData: Boolean,
    val activeData: Boolean,
    val readings: List<Reading>
)

data class SimState(val access: SimAccess, val lines: List<SimLine> = emptyList()) {
    fun testOwner(route: Route): SimKey? =
        if (access == SimAccess.READY && route == Route.MOBILE)
            lines.singleOrNull { it.activeData }?.key else null
}

data class SimTest(val result: Performance, val timeMillis: Long)

fun compareSims(lines: List<SimLine>, tests: Map<SimKey, SimTest>): List<String> {
    if (lines.size < 2) return emptyList()
    val findings = mutableListOf<String>()
    for (radio in listOf(Radio.LTE, Radio.NR)) {
        val powers = lines.mapNotNull { line ->
            line.readings.firstOrNull { it.radio == radio && it.strength != null }
                ?.strength?.let { line.key to it }
        }.sortedByDescending { it.second }
        if (powers.size != lines.size) continue
        val gap = powers.first().second - powers[1].second
        findings += if (gap < 5) "${radio.label} · Leading signals are within 5 dB."
            else "${radio.label} · ${powers.first().first.label} leads by $gap dB. Try a speed test there."
    }
    if (findings.isEmpty()) findings += "No shared LTE or 5G reading. Compare mobile tests instead."
    val results = lines.mapNotNull { line -> tests[line.key]?.let { line.key to it.result } }
    if (results.size != lines.size) {
        findings += "Run one mobile test per SIM in the same spot."
        return findings
    }
    fun leader(label: String, lower: Boolean = false, metric: (Performance) -> Double?) {
        val ranked = results.mapNotNull { (key, test) -> metric(test)?.let { key to it } }
            .sortedBy { if (lower) it.second else -it.second }
        if (ranked.size != results.size) return
        val first = ranked[0]
        val second = ranked[1]
        findings += if (kotlin.math.abs(first.second - second.second) <= maxOf(first.second, second.second) * 0.05)
            "$label · Within 5%." else "$label · ${first.first.label}"
    }
    leader("Faster download") { it.downMbps }
    leader("Faster upload") { it.upMbps }
    if (results.map { it.second.tcp != null }.distinct().size == 1)
        leader("Lower delay", true) { it.timing?.medianMs }
    return findings
}
