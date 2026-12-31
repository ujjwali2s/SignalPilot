package org.signalpilot

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import java.text.DateFormat
import java.util.Date

private fun stamp(time: Long) =
    DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.MEDIUM).format(Date(time))

@Composable internal fun DeveloperPanel(dev: Developer) {
    val enabled by dev.enabled.collectAsState()
    val data by dev.data.collectAsState()
    val notice by dev.notice.collectAsState()
    var confirm by remember { mutableStateOf(false) }
    var page by remember { mutableIntStateOf(0) }
    val json = rememberLauncherForActivityResult(CreateDocument("application/json")) { uri ->
        uri?.let { dev.export(it, false) }
    }
    val csv = rememberLauncherForActivityResult(CreateDocument("text/csv")) { uri ->
        uri?.let { dev.export(it, true) }
    }
    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { Heading("Developer Mode") }
        Switch(enabled, dev::toggle)
    }
    if (!enabled) {
        Panel {
            Heading("Inspect your connection")
            Text("Keep up to 300 readings and 100 events in memory. Save the last 100 completed speed tests on this device, including time and connection type.", color = muted)
            Text("Turning this off clears live logs. Saved tests remain until you clear them. Local API access requires a separate start.", color = muted)
            Button({ dev.toggle(true) }, Modifier.fillMaxWidth()) { Text("Enable Developer Mode") }
        }
        return
    }
    val window = data.window
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        listOf("Live", "Events", "History").forEachIndexed { i, title ->
            FilterChip(selected = i == page, onClick = { page = i }, label = { Text(title) })
        }
    }
    when (page) {
        0 -> {
            ApiPanel(dev.api)
            Panel {
                val last = window.samples.lastOrNull()
                Heading(last?.route?.label ?: "Waiting for data")
                if (last != null) {
                    Text(stamp(last.timeMs), color = muted)
                    ResultRow("Wi-Fi RSSI", last.wifi?.toDouble(), "dBm")
                    ResultRow("LTE RSRP", last.lte?.strength?.toDouble(), "dBm")
                    ResultRow("5G RSRP", last.nr?.strength?.toDouble(), "dBm")
                }
            }
        }
        1 -> Panel {
            Heading("Network events")
            if (window.events.isEmpty()) Text("Waiting for a reading.", color = muted)
            window.events.asReversed().forEach {
                Text(stamp(it.timeMs), color = muted)
                Text(it.description)
                HorizontalDivider()
            }
        }
        2 -> HistoryPanel(data.tests)
    }
    Panel {
        Heading("Export & storage")
        Text("${window.samples.size} samples · ${window.events.size} events · ${data.tests.size} tests", color = muted)
        Text("Includes timestamps and radio metrics. Choose a trusted destination.", color = muted)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton({ json.launch("SignalPilot.json") }, Modifier.weight(1f)) { Text("JSON") }
            OutlinedButton({ csv.launch("SignalPilot.csv") }, Modifier.weight(1f)) { Text("CSV") }
        }
        TextButton({ confirm = true }) { Text("Clear logs and history", color = amber) }
        if (notice.isNotEmpty()) Text(notice, color = mint)
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false },
        title = { Text("Delete developer data?") },
        text = { Text("Clears saved tests and live logs. Existing exports and SIM cards are unchanged. Live sampling will resume.") },
        confirmButton = { TextButton({ dev.clear(); confirm = false }) { Text("Delete") } },
        dismissButton = { TextButton({ confirm = false }) { Text("Cancel") } })
}

@Composable private fun ApiPanel(api: LocalApi) {
    val state by api.state.collectAsState()
    val token by api.token.collectAsState()
    var reveal by remember(token) { mutableStateOf(false) }
    Panel {
        Heading("Local API")
        Text("127.0.0.1:$PORT  ·  REST + WebSocket", fontFamily = FontFamily.Monospace, color = mint)
        Text("Read-only access to live data and saved tests. Stops when the app leaves the foreground.", color = muted)
        when (state) {
            ApiState.LIVE -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button({ reveal = true }, Modifier.weight(1f)) { Text("Token") }
                OutlinedButton(api::stop, Modifier.weight(1f)) { Text("Stop API") }
            }
            ApiState.STARTING -> Text("Starting…")
            ApiState.STOPPING -> Text("Stopping…")
            else -> {
                if (state == ApiState.FAILED) Text("Server unavailable. Check port $PORT and retry.", color = amber)
                Button(api::start, Modifier.fillMaxWidth()) { Text("Start local API") }
            }
        }
    }
    if (reveal && token.isNotEmpty()) AlertDialog(
        properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
        onDismissRequest = { reveal = false },
        title = { Text("Session token") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Send this in the Authorization header as a Bearer token. Keep it private. Restart the API to replace it.")
            SelectionContainer { Text(token, fontFamily = FontFamily.Monospace) }
        } },
        confirmButton = { TextButton({ reveal = false }) { Text("Hide") } })
}

@Composable private fun HistoryPanel(tests: List<SavedTest>) {
    if (tests.isEmpty()) {
        Text("Run a speed test with Developer Mode enabled to start your history.", color = muted)
        return
    }
    val latest = tests.first()
    val prior = tests.drop(1).firstOrNull { it.route == latest.route }
    Panel {
        Heading("Latest · ${latest.route}")
        Text(stamp(latest.timeMs), color = muted)
        ResultRow("Download", latest.downMbps, "Mbps")
        ResultRow("Upload", latest.upMbps, "Mbps")
        ResultRow("${latest.probe} latency", latest.latencyMs, "ms")
        ResultRow("Jitter", latest.jitterMs, "ms")
        ResultRow("DNS", latest.dnsMs, "ms")
        ResultRow("Packet loss", latest.lossPercent, "%")
        HorizontalDivider()
        if (prior == null) Text("Repeat on this connection type to see changes.", color = muted)
        else {
            Text("Change since ${stamp(prior.timeMs)}", color = mint)
            Text("Same connection type. The network or operator may differ.", color = muted)
            fun delta(now: Double?, before: Double?) = if (now != null && before != null) now - before else null
            ResultRow("Download Δ", delta(latest.downMbps, prior.downMbps), "Mbps")
            ResultRow("Upload Δ", delta(latest.upMbps, prior.upMbps), "Mbps")
            if (prior.probe == latest.probe) ResultRow("Latency Δ", delta(latest.latencyMs, prior.latencyMs), "ms")
        }
    }
    if (tests.size > 1) Panel {
        Heading("Previous tests")
        tests.drop(1).forEach {
            Text("${stamp(it.timeMs)} · ${it.route}", color = muted)
            ResultRow("Download", it.downMbps, "Mbps")
            ResultRow("Upload", it.upMbps, "Mbps")
            ResultRow("${it.probe} latency", it.latencyMs, "ms")
            HorizontalDivider()
        }
    }
}
