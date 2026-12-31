package org.signalpilot.core

import kotlin.math.roundToInt

enum class Goal(val label: String) {
    GENERAL("Everyday"), GAMING("Gaming"), CALL("Video calls")
}

enum class Confidence(val label: String) { LOW("Low"), MEDIUM("Medium"), HIGH("High") }

enum class Factor(val label: String, val unit: String, private val weights: List<Int>) {
    SIGNAL("Radio estimate", "pts", listOf(20, 10, 10)),
    LATENCY("Latency", "ms", listOf(15, 35, 15)),
    JITTER("Jitter", "ms", listOf(10, 25, 20)),
    REPLIES("Probes answered", "%", listOf(15, 20, 20)),
    DNS("DNS lookup", "ms", listOf(10, 2, 5)),
    DOWN("Download", "Mbps", listOf(20, 5, 10)),
    UP("Upload", "Mbps", listOf(10, 3, 20));

    fun weight(goal: Goal) = weights[goal.ordinal]
    val timing get() = this == LATENCY || this == JITTER || this == REPLIES
}

data class Finding(val title: String, val confidence: Confidence, val reason: String, val action: String)
data class Assessment(
    val goal: Goal,
    val score: Int?,
    val findings: List<Finding>,
    val values: Map<Factor, Double>,
    val ratings: Map<Factor, Int>,
    val method: String?
)

// Samples carry only the radio measurement for this route. No SIM or network IDs.
data class Checkup(val timeMs: Long, val route: Route, val link: Reading?, val test: Performance) {
    companion object {
        fun capture(timeMs: Long, snapshot: Snapshot, test: Performance): Checkup {
            require(snapshot.validated && !snapshot.portal && snapshot.route !in setOf(Route.NONE, Route.UNKNOWN))
            return Checkup(timeMs, snapshot.route, snapshot.primary, test)
        }
    }

    fun assess(goal: Goal): Assessment {
        val snapshot = Snapshot(route, validated = true, cellular = listOfNotNull(link), wifi = link)
        val radio = diagnose(snapshot)
        val timing = test.timing
        val method = when {
            test.tcp != null -> "TCP"
            test.echo != null -> "ICMP"
            else -> null
        }
        val values = linkedMapOf<Factor, Double>()
        val ratings = linkedMapOf<Factor, Int>()
        val issues = mutableListOf<Finding>()
        fun add(factor: Factor, value: Double?, rating: (Double) -> Int) {
            if (value == null || !value.isFinite() || value < 0) return
            values[factor] = value
            ratings[factor] = rating(value)
        }
        fun delayRating(value: Double, target: Int, severe: Int) = when {
            value < target -> 100
            value < severe -> 55
            else -> 15
        }
        fun speedRating(value: Double, target: Double) = when {
            value >= target -> 100
            value >= target / 2 -> 55
            else -> 15
        }
        add(Factor.SIGNAL, radio.score?.toDouble()) { it.toInt() }
        val delayLimit = when (goal) { Goal.GAMING -> 60; Goal.CALL -> 120; Goal.GENERAL -> 150 }
        val jitterLimit = if (goal == Goal.GAMING) 15 else 30
        val downTarget = when (goal) { Goal.GAMING -> 2.0; Goal.CALL -> 4.0; Goal.GENERAL -> 5.0 }
        val upTarget = if (goal == Goal.CALL) 3.0 else 1.0
        if (timing != null && timing.sent > 0 && timing.missed in 0..timing.sent) {
            if (timing.missed < timing.sent) {
                add(Factor.LATENCY, timing.medianMs) { delayRating(it, delayLimit, delayLimit * 2) }
                add(Factor.JITTER, timing.jitterMs) { delayRating(it, jitterLimit, jitterLimit * 2) }
            }
            add(Factor.REPLIES, 100.0 * (timing.sent - timing.missed) / timing.sent) {
                when { it == 100.0 -> 100; it >= 80 -> 45; else -> 0 }
            }
        }
        add(Factor.DNS, test.dnsMs) { delayRating(it, 200, 500) }
        add(Factor.DOWN, test.downMbps) { speedRating(it, downTarget) }
        add(Factor.UP, test.upMbps) { speedRating(it, upTarget) }
        fun slow(f: Factor) = (ratings[f] ?: 100) < 100
        val weak = link?.weakSignal == true
        val poor = link?.poorQuality == true
        if (weak) issues += Finding("Weak signal", Confidence.HIGH,
            "${link?.radio?.label} measured ${link?.strength} dBm at the end of the test.", radio.advice)
        if (poor && route == Route.MOBILE) issues += Finding("Possible interference", Confidence.LOW,
            "Low RSRQ or signal-to-noise ratio can also reflect load or obstructions.",
            "Move to a different spot and compare the Radio readings under similar load.")
        if (slow(Factor.REPLIES)) issues += Finding("Missed $method probes", Confidence.HIGH,
            "${timing!!.missed} of ${timing.sent} probes failed. Filtering or server limits may contribute.",
            "Repeat on another connection before attributing this to packet loss.")
        if (slow(Factor.JITTER) || slow(Factor.LATENCY)) issues += Finding(
            if (slow(Factor.JITTER)) "Variable delay" else "High delay", Confidence.MEDIUM,
            "The $method target is below $delayLimit ms latency and $jitterLimit ms jitter for ${goal.label.lowercase()}.",
            when (goal) {
                Goal.GAMING -> "Pause downloads and compare a nearby game server. This test measures a different endpoint."
                Goal.CALL -> "Pause cloud backups and compare a call with video disabled."
                Goal.GENERAL -> "Pause other transfers and compare the same test on another network."
            })
        if (slow(Factor.UP) && goal == Goal.CALL) issues += Finding("Limited video upload", Confidence.MEDIUM,
            "Upload was below $upTarget Mbps in this short run.", "Lower outgoing video resolution and retest.")
        if (slow(Factor.DOWN) || slow(Factor.UP) && goal != Goal.CALL) issues += Finding(
            "Limited transfer rate", Confidence.MEDIUM, "Short-test targets for ${goal.label.lowercase()} are $downTarget Mbps down and $upTarget Mbps up.",
            "Pause background transfers and repeat. Setup time can reduce short-test rates.")
        if (slow(Factor.DNS)) issues += Finding("Slow DNS lookup", Confidence.MEDIUM,
            "One Android lookup took at least 200 ms. Caching and connection delay can affect it.",
            "Repeat the test. If only DNS stays slow, compare your current DNS configuration with the network default.")
        if (link?.strongSignal == true && !poor && slow(Factor.DOWN) && (slow(Factor.LATENCY) || slow(Factor.JITTER)))
            issues += Finding("Possible congestion", Confidence.LOW,
                "Strong signal coincided with slow downloads and unstable or high delay. Server load or routing can look similar.",
                "Repeat here at a quieter time and compare the two runs.")
        val required = listOf(Factor.LATENCY, Factor.JITTER, Factor.REPLIES) +
            if (goal == Goal.GAMING) emptyList() else listOf(Factor.DOWN, Factor.UP)
        val missing = required.filterNot { it in values }
        val score = if (missing.isEmpty()) {
            val total = ratings.keys.sumOf { it.weight(goal) }
            val weighted = ratings.entries.sumOf { (factor, points) -> factor.weight(goal) * points }
            (weighted.toDouble() / total).roundToInt()
        } else null
        if (score == null) issues += Finding("Incomplete test", Confidence.HIGH,
            "Missing measurements · " + missing.joinToString { it.label }, "Repeat on a stable connection.")
        if (issues.isEmpty()) issues += Finding("No clear bottleneck", Confidence.MEDIUM,
            "Available readings met the selected targets during this short sample.",
            "If the problem returns, repeat the test while it is happening.")
        return Assessment(goal, score, issues, values, ratings, method)
    }
}

data class Improvement(val scoreDelta: Int?, val changes: Map<Factor, Double>)

fun compareChecks(before: Assessment, after: Assessment): Improvement {
    require(before.goal == after.goal)
    val comparable = before.method == after.method
    val common = (before.values.keys intersect after.values.keys).filter { comparable || !it.timing }
    val delta = if (before.score != null && after.score != null && comparable &&
        before.values.keys == after.values.keys) after.score - before.score else null
    return Improvement(delta, common.associateWith { after.values.getValue(it) - before.values.getValue(it) })
}
