package org.signalpilot.core

/** Only numeric observations and app-defined constants may enter the export schema. */
data class Telemetry(
    val timeMs: Long,
    val route: Route,
    val validated: Boolean,
    val portal: Boolean,
    val score: Int?,
    val wifi: Int?,
    val lte: Reading?,
    val nr: Reading?,
    val evidence: RadioEvidence = RadioEvidence()
) {
    companion object {
        fun capture(timeMs: Long, sample: Snapshot) = Telemetry(
            timeMs, sample.route, sample.validated, sample.portal, diagnose(sample).score,
            sample.wifi?.strength,
            sample.cellular.firstOrNull { it.radio == Radio.LTE },
            sample.cellular.firstOrNull { it.radio == Radio.NR }, sample.evidence
        )
    }

    fun fields(): Map<String, Any?> = linkedMapOf(
        "kind" to "sample", "timeMs" to timeMs, "route" to route.name,
        "validated" to validated, "portal" to portal, "score" to score,
        "wifiDbm" to wifi, "lteRsrp" to lte?.strength, "lteRsrq" to lte?.quality,
        "lteRssnr" to lte?.noiseRatio, "nrRsrp" to nr?.strength,
        "nrRsrq" to nr?.quality, "nrSinr" to nr?.noiseRatio,
        "dataType" to evidence.dataType?.name, "displayBase" to evidence.displayBase?.name,
        "displayHint" to evidence.display.name, "radioMode" to evidence.mode.name,
        "aggregation" to evidence.aggregation.name,
        "bandwidthsKhz" to evidence.bandwidthsKhz.takeIf { it.isNotEmpty() }?.joinToString("|")
    )
}

data class NetworkEvent(val timeMs: Long, val description: String) {
    fun fields() = mapOf("kind" to "event", "timeMs" to timeMs, "event" to description)
}

data class LogWindow(
    val samples: List<Telemetry> = emptyList(),
    val events: List<NetworkEvent> = emptyList()
) {
    fun append(next: Telemetry): LogWindow {
        val previous = samples.lastOrNull()
        val changes = mutableListOf<String>()
        if (previous == null) changes += "Monitoring started on ${next.route.label}"
        else {
            if (previous.route != next.route) changes += "${previous.route.label} to ${next.route.label}"
            if (previous.validated != next.validated)
                changes += if (next.validated) "Internet verified" else "Internet validation lost"
            if (previous.evidence.mode != next.evidence.mode)
                changes += "Radio report · ${next.evidence.mode.label}"
            if (previous.evidence.aggregation != next.evidence.aggregation)
                changes += "Aggregation · ${next.evidence.aggregation.label}"
            if (previous.portal != next.portal)
                changes += if (next.portal) "Sign-in required" else "Sign-in cleared"
            if (previous.lte?.strength == null && next.lte?.strength != null) changes += "LTE reading available"
            if (previous.lte?.strength != null && next.lte?.strength == null) changes += "LTE reading unavailable"
            if (previous.nr?.strength == null && next.nr?.strength != null) changes += "5G reading available"
            if (previous.nr?.strength != null && next.nr?.strength == null) changes += "5G reading unavailable"
        }
        return LogWindow(samples.takeLast(299) + next,
            (events + changes.map { NetworkEvent(next.timeMs, it) }).takeLast(100))
    }
}

fun exportCsv(rows: List<Map<String, Any?>>): String {
    val columns = listOf("kind","timeMs","route","validated","portal","score","wifiDbm",
        "lteRsrp","lteRsrq","lteRssnr","nrRsrp","nrRsrq","nrSinr","event","probe",
        "downMbps","upMbps","latencyMs","jitterMs","dnsMs","lossPercent",
        "dataType","displayBase","displayHint","radioMode","aggregation","bandwidthsKhz")
    return buildString {
        append(columns.joinToString(",")).append("\r\n")
        for (row in rows) {
            append(columns.joinToString(",") { column ->
                when (val value = row[column]) {
                    null -> ""
                    is String -> {
                        val safe = if (value.trimStart().firstOrNull() in listOf('=', '+', '-', '@')) "'$value" else value
                        "\"" + safe.replace("\"", "\"\"") + "\""
                    }
                    else -> value.toString()
                }
            }).append("\r\n")
        }
    }
}
