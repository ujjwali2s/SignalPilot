package org.signalpilot

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.os.SystemClock
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.*
import androidx.lifecycle.*
import kotlinx.coroutines.*
import org.signalpilot.core.*
import org.signalpilot.radio.NetworkMonitor

@Composable internal fun EditionTools(monitor: NetworkMonitor) {
    var open by rememberSaveable { mutableStateOf(false) }
    val context = androidx.activity.compose.LocalActivity.current as? MainActivity ?: return
    TextButton({ open = true }) { Text("Lab", color = amber) }
    if (open) Dialog(onDismissRequest = { open = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { Heading("Advanced Lab") }
                    TextButton({ open = false }) { Text("Close") }
                }
                Lab(context, monitor)
            }
        }
    }
}

@Composable private fun Lab(activity: MainActivity, monitor: NetworkMonitor) {
    var page by remember { mutableIntStateOf(0) }
    var rules by remember { mutableStateOf(LabRules()) }
    var running by remember { mutableStateOf(false) }
    var state by remember { mutableStateOf(Experiment()) }
    var sample by remember { mutableStateOf<LabSample?>(null) }
    var start by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    fun reset() {
        state = Experiment()
        sample = null
        start = SystemClock.elapsedRealtime()
    }
    LaunchedEffect(running) {
        if (running) activity.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            state = state.resume()
            while (isActive && running) {
                val next = withContext(Dispatchers.IO) { inspect(activity, monitor) }
                sample = next
                state = state.accept(next.observation, rules)
                if (state.frozen) running = false else delay(2000)
            }
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        listOf("Session", "Rules", "Controls").forEachIndexed { i, title ->
            FilterChip(page == i, { page = i }, { Text(title) })
        }
    }
    key(page) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            when (page) {
                0 -> {
                    Panel {
                        Text(when {
                            running -> "● Sampling every 2 s"
                            state.frozen -> "Paused by rule"
                            sample == null -> "Ready to monitor"
                            else -> "Paused"
                        }, color = if (state.frozen) amber else mint)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button({
                                if (!running && sample == null) start = SystemClock.elapsedRealtime()
                                running = !running
                            }, Modifier.weight(1f)) {
                                Text(if (running) "Pause" else if (sample == null) "Start" else "Resume")
                            }
                            OutlinedButton({ running = false; reset() }, Modifier.weight(1f)) { Text("Reset") }
                        }
                        if (sample == null) Text("Monitor route changes and reported data types while this window is visible. Closing or rotating clears the session.", color = muted)
                        else {
                            Text("${sample!!.observation.route.label}  ·  ${sample!!.observation.technology?.label ?: "Data type unknown"}")
                            Text("Last 60 s of current run", color = muted)
                            Text("${state.routes.size} route changes  ·  ${state.radios.size} LTE/NR changes")
                            state.events.lastOrNull { it.action != null }?.let {
                                Text("Last alert · ${it.description}", color = amber)
                                Text(it.action!!)
                            }
                        }
                    }
                    sample?.let { item ->
                        Panel {
                            Heading("5G & carrier aggregation")
                            Text(item.evidence.mode.label, color = mint)
                            Text(item.evidence.explanation(item.observation.route), color = muted)
                            EvidenceRows(item.evidence)
                        }
                        Panel {
                            Heading("Modem readings")
                            listOf("LTE CQI" to item.cqi, "LTE timing index" to item.advance,
                                "NR CSI-RSRP · dBm" to item.csiPower, "NR CSI-RSRQ · dB" to item.csiQuality,
                                "NR CSI-SINR · dB" to item.csiSinr, "NR timing index" to item.nrAdvance).forEach { (label, value) ->
                                Row { Text(label, Modifier.weight(1f), color = muted); Text(value?.toString() ?: "—") }
                            }
                            Text("Cached radio readings can be idle. Timing indices cannot establish tower distance. A dash means unavailable.", color = muted)
                            if (!item.phonePermission) Text("For data type tracking, grant optional Phone access in SIMs.", color = amber)
                        }
                    }
                    Panel {
                        Heading("Timeline")
                        Text("LTE/NR changes require active mobile data, a known SIM and consecutive Android data types. NSA can still report LTE. Changes do not prove a handover.", color = muted)
                        state.events.asReversed().forEach {
                            HorizontalDivider()
                            Text("+${(it.elapsedMs - start) / 1000}s  ·  ${it.description}")
                            it.action?.let { action -> Text(action, color = amber) }
                        }
                    }
                }
                1 -> {
                    Text("Editing a rule pauses and resets this session. Rules run locally and never change network settings.", color = muted)
                    RuleEditor(rules) { running = false; reset(); rules = it }
                }
                else -> Controls(activity)
            }
        }
    }
}

@Composable private fun RuleEditor(r: LabRules, edit: (LabRules) -> Unit) {
    Panel {
        Toggle("Weak signal", r.watchPower) { edit(r.copy(watchPower = it)) }
        if (r.watchPower) {
            Step("Wi-Fi dBm", r.wifiDbm, -95..-45, 5) { edit(r.copy(wifiDbm = it)) }
            Step("Mobile dBm", r.mobileDbm, -130..-75, 5) { edit(r.copy(mobileDbm = it)) }
        }
        Toggle("Internet unverified", r.watchValidation) { edit(r.copy(watchValidation = it)) }
        if (r.watchPower || r.watchValidation) {
            Text("Trigger once after consecutive readings below the limit or without validation.", color = muted)
            Step("Readings", r.persistence, 2..10, 1) { edit(r.copy(persistence = it)) }
        }
        Toggle("Repeated changes", r.watchChanges) { edit(r.copy(watchChanges = it)) }
        if (r.watchChanges) Step("Changes / min", r.changes, 2..8, 1) { edit(r.copy(changes = it)) }
        Toggle("Pause on alert", r.freeze) { edit(r.copy(freeze = it)) }
        Text("Each trigger records an explanation in Timeline. Pause on alert also freezes the live readings.", color = muted)
        TextButton({ edit(LabRules()) }) { Text("Restore defaults") }
    }
}

@Composable private fun Toggle(title: String, value: Boolean, change: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f))
        Switch(value, change)
    }
}

@Composable private fun Step(title: String, value: Int, range: IntRange, step: Int, change: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f))
        TextButton({ change(value - step) }, enabled = value - step in range) { Text("−") }
        Text(value.toString(), color = mint)
        TextButton({ change(value + step) }, enabled = value + step in range) { Text("+") }
    }
}

@Composable private fun Controls(context: Context) {
    val pm = context.packageManager
    val phone = pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)
    val wifi = pm.hasSystemFeature(PackageManager.FEATURE_WIFI)
    var failure by remember { mutableStateOf(false) }
    Panel {
        Heading("Android controls")
        Text("Choose a system screen. Review the current setting before changing it. Android and your carrier decide which options appear.", color = muted)
        val actions = listOf("Internet panel" to Settings.Panel.ACTION_INTERNET_CONNECTIVITY,
            "Wi-Fi" to Settings.ACTION_WIFI_SETTINGS, "Mobile network" to Settings.ACTION_DATA_ROAMING_SETTINGS,
            "Network operator" to Settings.ACTION_NETWORK_OPERATOR_SETTINGS)
        actions.forEachIndexed { index, (label, action) ->
            val intent = Intent(action)
            val supported = (index == 0 || if (index == 1) wifi else phone) && intent.resolveActivity(pm) != null
            OutlinedButton({
                failure = try {
                    context.startActivity(intent)
                    false
                } catch (_: RuntimeException) { true }
            }, Modifier.fillMaxWidth(), enabled = supported) {
                Text(if (supported) label else "$label · unavailable")
            }
        }
        if (failure) Text("Android could not open this screen.", color = amber)
        Text("Direct band locks and automatic SIM changes are unavailable in this build.", color = muted)
    }
}
