package org.signalpilot.core

enum class Route(val label: String) {
    WIFI("Wi-Fi"), MOBILE("Mobile data"), VPN("VPN"), WIRED("Ethernet"), OTHER("Other"), NONE("Offline"), UNKNOWN("Unavailable")
}

enum class Radio(val label: String) {
    LTE("4G LTE"), NR("5G NR"), WIFI("Wi-Fi")
}

data class Reading(val radio: Radio, val dbm: Int?, val rsrq: Int? = null, val sinr: Int? = null) {
    val strength get() = dbm?.takeIf {
        when (radio) {
            Radio.WIFI -> it in -126..-1
            Radio.LTE -> it in -140..-43
            Radio.NR -> it in -156..-31
        }
    }
    val strongSignal get() = strength?.let { it >= if (radio == Radio.WIFI) -60 else -90 } == true
    val weakSignal get() = strength?.let { it < if (radio == Radio.WIFI) -75 else -110 } == true
    val poorQuality get() = (quality ?: 0) < -15 || (noiseRatio ?: 10) < 5
    val quality get() = rsrq?.takeIf { when (radio) {
        Radio.LTE -> it in -34..3
        Radio.NR -> it in -43..20
        else -> false
    } }
    val noiseRatio get() = sinr?.takeIf { when (radio) {
        Radio.LTE -> it in -20..30
        Radio.NR -> it in -23..40
        else -> false
    } }
}

data class Snapshot(
    val route: Route,
    val validated: Boolean = false,
    val portal: Boolean = false,
    val cellular: List<Reading> = emptyList(),
    val wifi: Reading? = null,
    val operator: String? = null,
    val evidence: RadioEvidence = RadioEvidence()
) {
    // A reported radio does not establish which bearer is carrying data.
    val primary get() = when (route) {
        Route.WIFI -> wifi
        Route.MOBILE -> if (evidence.dataType == null) {
            cellular.firstOrNull { it.strength != null } ?: cellular.firstOrNull()
        } else cellular.firstOrNull { it.radio == evidence.dataType && it.strength != null }
            ?: cellular.firstOrNull { it.radio == evidence.dataType }
        else -> null
    }
}

data class Report(val score: Int?, val title: String, val advice: String)

fun diagnose(sample: Snapshot): Report {
    if (sample.route == Route.UNKNOWN) return Report(null, "Status unavailable", "Reopen the app and check Android network settings.")
    if (sample.route == Route.NONE) return Report(0, "No active connection", "Check airplane mode, then enable Wi-Fi or mobile data.")
    if (sample.portal) return Report(null, "Sign-in required", "Open the network in Android settings and complete sign-in.")
    if (!sample.validated) return Report(null, "Internet unconfirmed", "Android has not verified internet access. Reconnect and try opening a page.")
    val link = sample.primary
    if (link?.strength == null) return Report(null, "Internet verified", "Android confirmed connectivity. Signal data is unavailable for this route.")
    val wireless = link.radio == Radio.WIFI
    val weak = link.weakSignal
    val strong = link.strongSignal
    val poor = link.poorQuality
    val score = (if (weak) 45 else if (strong) 95 else 75) - if (poor) 25 else 0
    return when {
        weak -> Report(score, "Weak signal", if (wireless) "Move closer to the router and compare readings." else "Compare readings near a window or outdoors.")
        poor -> Report(score, "Low radio quality", "Interference is possible. Compare another spot and repeat at a quieter time.")
        else -> Report(score, if (strong) "Strong signal" else "Fair signal", "If apps feel slow, compare Wi-Fi and mobile data. Signal alone cannot confirm congestion.")
    }
}
