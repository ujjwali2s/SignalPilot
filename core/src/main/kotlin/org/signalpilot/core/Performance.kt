package org.signalpilot.core

import kotlin.math.abs

/** Each null represents a missed reply, in transmission order. */
data class Timing(val medianMs: Double?, val jitterMs: Double?, val missed: Int, val sent: Int) {
    val lossPercent get() = if (sent == 0) null else 100.0 * missed / sent
}

fun summarize(samples: List<Double?>): Timing {
    val valid = samples.filterNotNull().sorted()
    val median = if (valid.isEmpty()) null
        else (valid[(valid.size - 1) / 2] + valid[valid.size / 2]) / 2
    val changes = samples.zipWithNext().mapNotNull { (a,b) ->
        if (a == null || b == null) null else abs(a - b)
    }
    return Timing(median, changes.takeIf { it.isNotEmpty() }?.average(),
        samples.size - valid.size, samples.size)
}

fun throughputMbps(expected: Int, transferred: Int, nanos: Long): Double? =
    if (expected > 0 && transferred == expected && nanos > 0) transferred * 8000.0 / nanos else null

data class Performance(
    val dnsMs: Double,
    val echo: Timing?,
    val tcp: Timing?,
    val downMbps: Double?,
    val upMbps: Double?
) {
    val timing get() = tcp ?: echo
    val assessment get() = when {
        timing?.medianMs == null -> "No timing replies. The network or server may filter probes."
        timing!!.missed > 0 -> "Some probes failed. Repeat on another network to check whether the issue persists."
        (timing!!.jitterMs ?: 0.0) >= 20 -> "Variable delay. Pause other transfers and repeat before a call or game."
        timing!!.medianMs!! >= 120 -> "High delay to this server. Compare another connection."
        else -> "Consistent replies during this short sample."
    }
}
