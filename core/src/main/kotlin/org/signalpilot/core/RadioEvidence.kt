package org.signalpilot.core

enum class DisplayHint(val label: String) {
    UNKNOWN("Unavailable"), NONE("No override"), LTE_CA("LTE CA"), LTE_PRO("LTE Advanced Pro"),
    NR_NSA("5G NSA"), NR_ADVANCED("5G Advanced"), NR_NSA_MMWAVE("5G NSA mmWave")
}

enum class RadioMode(val label: String) {
    UNKNOWN("Mode unknown"), LTE("LTE reported"), NR("5G NR · SA likely"),
    NSA("5G NSA indicated"), CONFLICT("Radio reports disagree")
}

enum class Aggregation(val label: String) {
    UNKNOWN("Unconfirmed"), LTE_CA("LTE CA indicated"), MULTIPLE("Multiple bandwidths")
}

/** Per-subscription Android reports. No subscription handle or cell identity is exported. */
data class RadioEvidence(
    val dataType: Radio? = null,
    val displayBase: Radio? = null,
    val display: DisplayHint = DisplayHint.UNKNOWN,
    val bandwidthsKhz: List<Int> = emptyList()
) {
    val mode: RadioMode get() = when {
        dataType == null -> RadioMode.UNKNOWN
        displayBase != null && displayBase != dataType -> RadioMode.CONFLICT
        dataType == Radio.NR -> when (display) {
            DisplayHint.LTE_CA, DisplayHint.LTE_PRO, DisplayHint.NR_NSA, DisplayHint.NR_NSA_MMWAVE -> RadioMode.CONFLICT
            else -> RadioMode.NR
        }
        dataType == Radio.LTE -> when (display) {
            DisplayHint.NR_NSA, DisplayHint.NR_NSA_MMWAVE -> RadioMode.NSA
            else -> RadioMode.LTE
        }
        else -> RadioMode.UNKNOWN
    }

    val aggregation: Aggregation get() = when {
        mode == RadioMode.CONFLICT || mode == RadioMode.UNKNOWN -> Aggregation.UNKNOWN
        display == DisplayHint.LTE_CA && dataType == Radio.LTE -> Aggregation.LTE_CA
        bandwidthsKhz.size >= 2 -> Aggregation.MULTIPLE
        else -> Aggregation.UNKNOWN
    }

    fun explanation(route: Route): String = when {
        route != Route.MOBILE -> "Current route is ${route.label}. Cellular reports may describe an idle connection."
        mode == RadioMode.CONFLICT -> "Android data and display reports disagree. Wait for another update."
        mode == RadioMode.NSA -> "LTE is the base. The NSA indicator can mean 5G availability or a secondary NR connection."
        mode == RadioMode.NR -> "Android reports NR as the data type, consistent with standalone 5G. Traffic on NR is unverified."
        display == DisplayHint.NR_ADVANCED -> "The advanced 5G display indicator alone cannot identify the connection mode."
        mode == RadioMode.LTE -> "An LTE data type can also occur on 5G non-standalone networks."
        else -> "Signal measurements alone cannot establish the data type."
    }
}

fun servingBandwidths(values: IntArray): List<Int> =
    values.filter { it in 1..400_000 }.take(32)
