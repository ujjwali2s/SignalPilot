package org.signalpilot

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.signalpilot.core.*

@Composable internal fun DevicePanel(catalog: DeviceCatalog) {
    val local by catalog.current.collectAsState()
    val bundled by catalog.bundled.collectAsState()
    val imports by catalog.imported.collectAsState()
    val message by catalog.notice.collectAsState()
    var browse by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf<Capability?>(null) }
    var preview by rememberSaveable { mutableStateOf<String?>(null) }
    val save = rememberLauncherForActivityResult(CreateDocument("application/json"), catalog::save)
    val load = rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if (uri != null) {
            query = ""
            filter = null
            catalog.load(uri)
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        FilterChip(!browse, { browse = false }, { Text("This device") })
        FilterChip(browse, { browse = true }, { Text("Catalog") })
    }
    if (message.isNotEmpty()) Text(message, color = mint)
    if (browse) {
        val results = remember(bundled, imports, query, filter) {
            (imports + bundled).filter { it.matches(query, filter) }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(query, { query = it.take(80) }, Modifier.fillMaxWidth(),
                singleLine = true, placeholder = { Text("Search model, brand or region") },
                trailingIcon = { if (query.isNotEmpty()) TextButton({ query = "" }) { Text("Clear") } })
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(filter == null, { filter = null }, { Text("All") })
                for (item in listOf(Capability.NR, Capability.SA, Capability.NSA, Capability.LTE,
                    Capability.DUAL, Capability.ESIM, Capability.SINR, Capability.RSSNR)) {
                    FilterChip(filter == item, { filter = if (filter == item) null else item }, { Text(item.title) })
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton({ load.launch(arrayOf("application/json", "text/plain")) }) { Text("Import report") }
                if (imports.isNotEmpty()) TextButton({
                    catalog.imported.value = emptyList()
                    catalog.notice.value = ""
                }) { Text("Clear imports") }
            }
            Text("${results.size} results · Imported reports stay in memory", color = muted, fontSize = 13.sp)
        }
        key(query, filter, imports) {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(bottom = 28.dp)) {
                if (results.isEmpty()) item { Text("No results. Try another model name or clear the feature filter.") }
                items(results) { device ->
                    var expand by remember(device) { mutableStateOf(false) }
                    Panel {
                        Heading(device.name)
                        Text(when {
                            device in imports -> "Local import · unverified"
                            device.source != null -> "Manufacturer specs · ${device.region}"
                            else -> "Community observation"
                        }, color = muted)
                        device.apiLevel?.let { Text("Android ${device.androidVersion ?: "preview"} · API $it") }
                        if (local?.sameModel(device) == true) Text("Model name matches · check variant", color = mint)
                        Text(Capability.entries.filter { device.evidence(it) !in setOf(Evidence.UNKNOWN, Evidence.UNSUPPORTED) }
                            .joinToString(" · ") { it.title }.ifEmpty { "No confirmed features" })
                        TextButton({ expand = !expand }) { Text(if (expand) "Hide details" else "View details") }
                        if (expand) {
                            Features(device)
                            device.limitations().forEach { Text(it, color = muted) }
                            device.source?.let { Text(it, fontSize = 12.sp, color = mint) }
                        }
                    }
                }
            }
        }
    } else {
        val device = local ?: return
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Panel {
                Heading(device.name)
                Text("Android ${device.androidVersion ?: "preview"}  ·  API ${device.apiLevel}", color = muted)
                Text("Android declares hardware features. Observed readings come from this session. Unknown means there is no confirmation.", color = muted)
                Button({ preview = catalog.preview() }, Modifier.fillMaxWidth()) { Text("Review report") }
                if (bundled.any { it.sameModel(device) }) {
                    TextButton({ query = device.model; filter = null; browse = true }) { Text("View catalog matches") }
                }
            }
            Panel {
                Heading("Compatibility")
                Features(device)
            }
            Panel {
                Heading("Limitations")
                device.limitations().forEach { Text(it, color = muted) }
                Text("5G readings cannot distinguish standalone from non-standalone support.", color = muted)
            }
        }
    }
    preview?.let { report ->
        AlertDialog(onDismissRequest = { preview = null }, title = { Text("Review contribution") },
            text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Only these fields will be saved. Model and Android version can still identify rare devices. Nothing is uploaded automatically.")
                Text(report, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                Text("To contribute, review the file and submit it under devices/reports/ in a pull request. Use a model-based filename.")
            } },
            confirmButton = { TextButton({
                preview = null
                save.launch("SignalPilot-device.json")
            }) { Text("Save JSON") } },
            dismissButton = { TextButton({ preview = null }) { Text("Cancel") } })
    }
}

@Composable private fun Features(device: DeviceProfile) {
    Capability.entries.forEach { feature ->
        val status = device.evidence(feature)
        Row(Modifier.fillMaxWidth()) {
            Text(feature.title, Modifier.weight(1f))
            Text(status.label, color = when (status) {
                Evidence.UNKNOWN -> muted
                Evidence.UNSUPPORTED -> amber
                else -> mint
            })
        }
    }
}
