package org.signalpilot.core

enum class Capability(val key: String, val title: String) {
    WIFI("wifi", "Wi-Fi"),
    TELEPHONY("telephony", "Cellular hardware"),
    LTE("supportsLTE", "4G LTE"),
    NR("supports5G", "5G NR"),
    SA("supports5GSA", "5G standalone"),
    NSA("supports5GNSA", "5G non-standalone"),
    DUAL("dualSim", "Dual SIM"),
    ESIM("esim", "eSIM"),
    LTE_POWER("lteRsrp", "LTE RSRP"),
    LTE_QUALITY("lteRsrq", "LTE RSRQ"),
    RSSNR("lteRssnr", "LTE RSSNR"),
    NR_POWER("nrRsrp", "5G SS-RSRP"),
    NR_QUALITY("nrRsrq", "5G SS-RSRQ"),
    SINR("exposesSINR", "5G SS-SINR"),
    BAND("bandSelection", "Manual band selection")
}

enum class Evidence(val label: String) {
    UNKNOWN("Unknown"), DECLARED("Android"), OBSERVED("Observed"),
    LISTED("Listed"), UNSUPPORTED("Unsupported")
}

data class DeviceProfile(
    val manufacturer: String,
    val model: String,
    val features: Map<Capability, Evidence>,
    val androidVersion: Int? = null,
    val apiLevel: Int? = null,
    val region: String? = null,
    val source: String? = null
) {
    val name get() = if (model.startsWith("$manufacturer ", true)) model else "$manufacturer $model"
    fun evidence(feature: Capability) = features[feature] ?: Evidence.UNKNOWN

    /** Only positive measurement evidence accumulates. Missing samples are inconclusive. */
    fun observe(snapshot: Snapshot, lines: List<SimLine>): DeviceProfile {
        val next = features.toMutableMap()
        fun seen(feature: Capability) { next[feature] = Evidence.OBSERVED }
        if (snapshot.wifi?.strength != null) seen(Capability.WIFI)
        if (lines.map { it.key.slot }.distinct().size >= 2) seen(Capability.DUAL)
        for (reading in snapshot.cellular + lines.flatMap { it.readings }) {
            if (reading.radio == Radio.WIFI) continue
            if (reading.strength == null && reading.quality == null && reading.noiseRatio == null) continue
            seen(Capability.TELEPHONY)
            val nr = reading.radio == Radio.NR
            seen(if (nr) Capability.NR else Capability.LTE)
            if (reading.strength != null) seen(if (nr) Capability.NR_POWER else Capability.LTE_POWER)
            if (reading.quality != null) seen(if (nr) Capability.NR_QUALITY else Capability.LTE_QUALITY)
            if (reading.noiseRatio != null) seen(if (nr) Capability.SINR else Capability.RSSNR)
        }
        return if (features == next) this else copy(features = next)
    }

    fun matches(query: String, required: Capability? = null): Boolean {
        if (required != null && evidence(required) in setOf(Evidence.UNKNOWN, Evidence.UNSUPPORTED)) return false
        val text = listOfNotNull(manufacturer, model, region, androidVersion?.let { "Android $it" },
            apiLevel?.let { "API $it" }).joinToString(" ")
        return query.trim().split(Regex("\\s+")).all { text.contains(it, ignoreCase = true) }
    }

    fun sameModel(other: DeviceProfile) =
        manufacturer.trim().equals(other.manufacturer.trim(), true) && model.trim().equals(other.model.trim(), true)

    fun limitations(): List<String> = buildList {
        if (evidence(Capability.TELEPHONY) == Evidence.UNKNOWN && source == null)
            add("Android has not confirmed cellular hardware. Wi-Fi tools remain available.")
        if (evidence(Capability.NR) == Evidence.UNSUPPORTED)
            add("This variant does not support 5G. Use LTE coverage tests.")
        if (evidence(Capability.NR) == Evidence.UNKNOWN)
            add("No confirmed 5G capability. Check the regional model and try again on a 5G connection.")
        if (source == null && evidence(Capability.SINR) == Evidence.UNKNOWN)
            add("No valid 5G SINR seen. Android or the modem may withhold it.")
        if (apiLevel != null && apiLevel < 31) add("SignalPilot reads LTE RSSNR only on Android 12 or later.")
        if (apiLevel != null && apiLevel < 30) add("Automatic SIM test matching requires Android 11 or later.")
        if (evidence(Capability.BAND) == Evidence.UNKNOWN) add("Band selection is unverified. Standard Edition cannot change bands.")
    }
}

fun Capability.reportValues(): Set<Evidence> = when (this) {
    Capability.SA, Capability.NSA, Capability.BAND -> setOf(Evidence.UNKNOWN)
    Capability.ESIM -> setOf(Evidence.UNKNOWN, Evidence.DECLARED)
    Capability.WIFI, Capability.TELEPHONY, Capability.LTE, Capability.NR, Capability.DUAL ->
        setOf(Evidence.UNKNOWN, Evidence.DECLARED, Evidence.OBSERVED)
    else -> setOf(Evidence.UNKNOWN, Evidence.OBSERVED)
}
