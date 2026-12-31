package org.signalpilot.core

data class LabRules(
    val wifiDbm: Int = -75,
    val mobileDbm: Int = -110,
    val persistence: Int = 3,
    val changes: Int = 3,
    val watchPower: Boolean = true,
    val watchChanges: Boolean = true,
    val watchValidation: Boolean = true,
    val freeze: Boolean = false
) {
    init {
        require(wifiDbm in -95..-45 && mobileDbm in -130..-75)
        require(persistence in 2..10 && changes in 2..8)
    }
}

data class Observation(
    val elapsedMs: Long,
    val route: Route,
    val validated: Boolean,
    val subscription: Int?,
    val dataRadio: Radio?,
    val link: Reading?
) {
    val technology get() = dataRadio?.takeIf {
        route == Route.MOBILE && subscription != null && it != Radio.WIFI
    }
}

data class LabEvent(val elapsedMs: Long, val description: String, val action: String? = null)

data class Experiment(
    val previous: Observation? = null,
    val routes: List<Long> = emptyList(),
    val radios: List<Long> = emptyList(),
    val weak: Int = 0,
    val unverified: Int = 0,
    val events: List<LabEvent> = emptyList(),
    val frozen: Boolean = false
) {
    /** Break continuity when the UI was hidden or the poller missed several intervals. */
    fun resume() = Experiment(events = events)

    fun accept(now: Observation, rules: LabRules): Experiment {
        if (frozen) return this
        val t = now.elapsedMs
        val last = previous?.takeIf { t - it.elapsedMs in 1..6000 }
        val log = mutableListOf<LabEvent>()
        fun record(text: String, suggestion: String? = null) { log += LabEvent(t, text, suggestion) }

        val routeChanged = last != null && last.route != now.route &&
            last.route != Route.UNKNOWN && now.route != Route.UNKNOWN
        val sameSim = now.subscription != null && now.subscription == last?.subscription
        val radioChanged = sameSim && last?.technology != null && now.technology != null &&
            last.technology != now.technology
        fun recent(old: List<Long>, changed: Boolean, continuous: Boolean): List<Long> {
            val kept = if (continuous) old.filter { t - it < 60_000 } else emptyList()
            return if (changed) kept + t else kept
        }
        val paths = recent(routes, routeChanged, last != null && now.route != Route.UNKNOWN)
        val types = recent(radios, radioChanged, sameSim && now.technology != null)
        if (last == null) record("Started on ${now.route.label}")
        if (routeChanged) record("${last!!.route.label} → ${now.route.label}",
            if (rules.watchChanges && paths.size == rules.changes)
                "Repeated route changes. Compare one connection at a time in the same spot." else null)
        if (radioChanged) record("Data type · ${last!!.technology!!.label} → ${now.technology!!.label}",
            if (rules.watchChanges && types.size == rules.changes)
                "Repeated LTE/NR changes. Compare delay near a window before changing network preferences." else null)
        if (last != null && last.validated != now.validated)
            record(if (now.validated) "Internet verified" else "Internet validation lost")

        val wifi = now.route == Route.WIFI
        val mobile = now.route == Route.MOBILE
        val strength = now.link?.strength
        val usable = (wifi && now.link?.radio == Radio.WIFI) ||
            (mobile && now.link != null && now.link.radio != Radio.WIFI && now.subscription != null)
        val threshold = if (wifi) rules.wifiDbm else rules.mobileDbm
        val consecutive = last?.route == now.route && (wifi || sameSim) && last.link?.radio == now.link?.radio
        val low = if (usable && strength != null && strength < threshold)
            1 + (if (consecutive) weak else 0) else 0
        if (rules.watchPower && low == rules.persistence) record(
            "${now.link!!.radio.label} · $low readings below $threshold dBm",
            if (wifi) "Move closer to the router and compare Wi-Fi RSSI."
            else "Compare signal at a window and an interior spot using Map.")
        val invalid = if (!now.validated && (wifi || mobile))
            1 + (if (last?.route == now.route && (!mobile || last.subscription == now.subscription)) unverified else 0)
            else 0
        if (rules.watchValidation && invalid == rules.persistence)
            record("${now.route.label} · $invalid unverified readings",
                "Check for a sign-in page and reconnect. Android has not verified internet access.")
        return Experiment(now, paths, types, low, invalid, (events + log).takeLast(80),
            rules.freeze && log.any { it.action != null })
    }
}
