package org.signalpilot

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.lifecycle.*
import kotlinx.coroutines.*
import org.signalpilot.core.*
import org.signalpilot.radio.NetworkMonitor

private val ink = Color(0xff091519)
private val panel = Color(0xff12262c)
internal val mint = Color(0xff6af1c0)
internal val muted = Color(0xffa4bdc2)
internal val amber = Color(0xffffc375)
private val rounded = RoundedCornerShape(22.dp)

class PilotSession : ViewModel() {
    var checkups by mutableStateOf(emptyList<Checkup>())
    var goal by mutableStateOf(Goal.GENERAL)
    val tests = mutableStateMapOf<SimKey, SimTest>()
    var floor by mutableStateOf(Floor())
    var layer by mutableStateOf(Radio.WIFI)
    var baseline by mutableStateOf<Floor?>(null)
}

class MainActivity : ComponentActivity() {
    private val catalog by lazy { ViewModelProvider(this)[DeviceCatalog::class.java] }
    private val developer by lazy { ViewModelProvider(this)[Developer::class.java] }
    override fun onStop() {
        developer.api.stop()
        super.onStop()
    }

    private val session by lazy { ViewModelProvider(this)[PilotSession::class.java] }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val monitor = NetworkMonitor(this)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = mint, onPrimary = ink, surface = panel)) {
                val selectedTab = rememberSaveable { mutableIntStateOf(0) }
                var sims by remember { mutableStateOf(SimState(SimAccess.UNAVAILABLE)) }
                var history by remember { mutableStateOf(emptyList<Snapshot>()) }
                LaunchedEffect(Unit) {
                    lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                        try {
                            catalog.identify()
                            var first = true
                            while (isActive) {
                                monitor.watchRadio(withContext(Dispatchers.IO) { monitor.activeDataId() })
                                val (sample, subscriptions) = withContext(Dispatchers.IO) {
                                    monitor.sample() to monitor.subscriptions()
                                }
                                catalog.observe(sample, subscriptions)
                                developer.sample(sample)
                                sims = subscriptions
                                val keys = subscriptions.lines.map { it.key }
                                session.tests.keys.toList().filterNot { it in keys }.forEach { session.tests.remove(it) }
                                history = if (first) listOf(sample) else history.takeLast(29) + sample
                                first = false
                                val saver = getSystemService(android.os.PowerManager::class.java).isPowerSaveMode
                                delay(if (saver) 6000L else 2000L)
                            }
                        } finally {
                            monitor.stopWatching()
                        }
                    }
                }
                Surface(Modifier.fillMaxSize(), color = ink, contentColor = Color.White) {
                    val sample = history.lastOrNull()
                    if (sample == null) Box(contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                    else Dashboard(history, sample, session, sims, monitor, selectedTab, developer, catalog)
                }
            }
        }
    }
}

@Composable private fun Dashboard(history: List<Snapshot>, sample: Snapshot, session: PilotSession,
                                  sims: SimState, monitor: NetworkMonitor, selectedTab: MutableIntState, developer: Developer, catalog: DeviceCatalog) {
    var tab by selectedTab
    var devices by rememberSaveable { mutableStateOf(false) }
    androidx.activity.compose.BackHandler(enabled = devices) { devices = false }
    var report by remember { mutableStateOf<DoctorPage?>(null) }

    Column(Modifier.safeDrawingPadding().widthIn(max = 620.dp).padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(R.drawable.pilot), null, Modifier.size(36.dp))
            Text(" SignalPilot", fontSize = 23.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            EditionTools(monitor)
            TextButton({ devices = !devices }) { Text(if (devices) "← Back" else "Devices") }
        }
        if (devices) {
            DevicePanel(catalog)
            return@Column
        }
        Row(Modifier.fillMaxWidth().background(panel, rounded).padding(4.dp)) {
            listOf("Home", "Map", "Test", "SIMs", "Radio", "Dev").forEachIndexed { i, title ->
                Box(Modifier.weight(1f).background(if (tab == i) mint else panel, rounded)
                    .clickable { tab = i }.heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
                    Text(title, color = if (tab == i) ink else muted, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                }
            }
        }
        key(tab) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                when (tab) {
                    0 -> {
                        Overview(sample, history) { report = DoctorPage.LIVE }
                        if (session.checkups.isNotEmpty()) DoctorSummary(session) { report = DoctorPage.RESULT }
                    }
                    1 -> Coverage(sample, session)
                    2 -> TestPanel(sample, sims, session, monitor, developer) { report = DoctorPage.RESULT }
                    5 -> DeveloperPanel(developer)
                    3 -> SimPanel(sims, session) { tab = 2 }
                    else -> {
                        WifiAnalyzer()
                        Heading("Radio details")
                        RadioPanel(sample, sims.access) { tab = 3 }
                        Text("Data SIM • ${sample.operator ?: "Operator unavailable"}", color = muted)
                        if (sample.cellular.isEmpty()) Text("Android did not report LTE or 5G readings.")
                        (sample.cellular + listOfNotNull(sample.wifi)).forEach { link ->
                            Panel {
                                Heading(link.radio.label)
                                Metric(if (link.radio == Radio.WIFI) "RSSI" else "RSRP", link.strength, "dBm")
                                if (link.radio != Radio.WIFI) {
                                    Metric("RSRQ", link.quality, "dB")
                                    Metric(if (link.radio == Radio.NR) "SS-SINR" else "RSSNR", link.noiseRatio, "dB")
                                }
                            }
                        }
                        Text("Readings may be cached. A reported radio may be idle. Missing values appear as —.", color = muted)
                    }
                }
            }
        }
    }
    report?.let { page ->
        DoctorDialog(page, session, sample, history,
            close = { report = null },
            runTest = { report = null; tab = 2 })
    }
}

@Composable internal fun Panel(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().background(panel, rounded).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
}
@Composable internal fun Heading(label: String) {
    Text(label, fontWeight = FontWeight.SemiBold, fontSize = 21.sp)
}
@Composable private fun Metric(label: String, value: Int?, unit: String) {
    Row { Text(label, Modifier.weight(1f), color = muted); Text(value?.let { "$it $unit" } ?: "—") }
}

@Composable private fun Overview(sample: Snapshot, history: List<Snapshot>, run: () -> Unit) {
    val result = diagnose(sample)
    val link = sample.primary
    val accent = if ((result.score ?: 0) >= 75) mint else amber
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(112.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize().padding(6.dp)) {
                    val stroke = Stroke(9.dp.toPx(), cap = StrokeCap.Round)
                    drawArc(ink, 135f, 270f, false, style = stroke)
                    drawArc(accent, 135f, (result.score ?: 0) * 2.7f, false, style = stroke)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(result.score?.toString() ?: "—", fontSize = 34.sp, fontWeight = FontWeight.Bold)
                    Text("/ 100", color = muted, fontSize = 12.sp)
                }
            }
            Spacer(Modifier.width(16.dp))
            Column {
                Text("SIGNAL HEALTH", fontSize = 11.sp, letterSpacing = 1.sp, color = muted)
                Heading(result.title)
                Text(sample.route.label, color = accent)
            }
        }
        Button(run, Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text("Diagnose My Internet", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
    }
    Panel {
        Text("SIGNAL  /  ${link?.radio?.label ?: sample.route.label}", color = muted, letterSpacing = 1.sp, fontSize = 12.sp)
        Heading(link?.strength?.let { "$it dBm" } ?: "Reading unavailable")
        val points = history.takeLastWhile { it.route == sample.route && it.primary?.radio == link?.radio && it.operator == sample.operator }
            .map { it.primary?.strength }
        if (link?.strength != null) {
            Canvas(Modifier.fillMaxWidth().height(84.dp)) {
                repeat(4) { val y = size.height * it / 3
                    drawLine(muted.copy(alpha = .18f), Offset(0f,y), Offset(size.width,y)) }
                var last: Offset? = null
                points.forEachIndexed { i, v ->
                    val point = v?.let {
                        val top = if (link.radio == Radio.WIFI) -30 else -60
                        Offset(size.width * (30 - points.size + i) / 29, size.height * ((top - it) / 80f).coerceIn(.05f,.95f))
                    }
                    if (point != null) {
                        last?.let { drawLine(mint,it,point,3.dp.toPx()) }
                        drawCircle(mint, 2.dp.toPx(), point)
                    }
                    last = point
                }
            }
            Text("Last 30 samples  •  2 s / 6 s in Battery Saver", color = muted, fontSize = 13.sp)
        }
    }
    Text("Offline estimate  •  Open Test for speed checks", color = muted, fontSize = 13.sp)
}

@Composable private fun TestPanel(sample: Snapshot, sims: SimState, session: PilotSession, monitor: NetworkMonitor, developer: Developer, openReport: () -> Unit) {
    val owner = sims.testOwner(sample.route)
    val activity = androidx.activity.compose.LocalActivity.current as? ComponentActivity ?: return
    val scope = rememberCoroutineScope()
    var task by remember { mutableStateOf<Job?>(null) }
    var stage by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<Performance?>(null) }
    var route by remember { mutableStateOf("") }
    val ready = sample.validated && !sample.portal
    DisposableEffect(activity) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) task?.cancel()
        }
        activity.lifecycle.addObserver(observer)
        onDispose { activity.lifecycle.removeObserver(observer) }
    }
    Heading("Speed & stability")
    if (developer.enabled.collectAsState().value) Text("Developer Mode saves completed tests on this device.", color = mint)
    Panel {
        Text("${owner?.label ?: sample.route.label}  •  Quick test", color = mint)
        if (owner != null) Text("This result will appear in SIMs for this session.", color = muted)
        Text("Uses 2 MB download and 0.5 MB synthetic upload plus overhead. Cloudflare sees your IP address. Data charges may apply.", color = muted)
        if (task != null) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(stage)
            OutlinedButton({
                task?.cancel()
                stage = "Stopping…"
            }, Modifier.fillMaxWidth()) { Text("Cancel") }
        } else {
            if (!ready) Text("Connect to a verified internet connection first.", color = amber)
            if (stage.isNotEmpty()) Text(stage, color = amber)
            Button({
                result = null
                route = owner?.label ?: sample.route.label
                stage = "Starting"
                task = scope.launch {
                    try {
                        val completed = withContext(Dispatchers.IO) {
                            measure(activity.getSystemService(android.net.ConnectivityManager::class.java)!!,
                                owner, monitor, sample.route) {
                                stage = it
                            }
                        }
                        result = completed.test
                        session.checkups = session.checkups.takeLast(1) + completed
                        developer.record(completed.route, completed.test)
                        if (owner != null) session.tests[owner] = SimTest(completed.test, completed.timeMs)
                        stage = ""
                    } catch (e: CancellationException) {
                        stage = "Test stopped"
                        throw e
                    } catch (_: java.net.UnknownHostException) {
                        stage = "DNS lookup failed. Check your connection and retry."
                    } catch (_: IllegalStateException) {
                        stage = "Connection changed. Retry on one network."
                    } catch (_: Exception) {
                        stage = "Test unavailable. Check your connection and retry."
                    } finally {
                        task = null
                    }
                }
            }, Modifier.fillMaxWidth().heightIn(min = 48.dp), enabled = ready) {
                Text(if (result == null) "Run internet test" else "Test again")
            }
        }
    }
    if (task == null && session.checkups.isNotEmpty()) DoctorSummary(session, openReport)
    result?.let { r ->
        Panel {
            Heading("Last test  •  $route")
            Text(r.assessment, color = mint)
            ResultRow("Download", r.downMbps, "Mbps")
            ResultRow("Upload", r.upMbps, "Mbps")
            val mode = if (r.tcp == null) "ICMP" else "TCP"
            ResultRow("$mode latency", r.timing?.medianMs, "ms")
            ResultRow("$mode jitter", r.timing?.jitterMs, "ms")
            ResultRow("Packet loss", r.echo?.takeIf { it.medianMs != null }?.lossPercent, "%")
            ResultRow("DNS lookup", r.dnsMs, "ms")
            Text("${r.timing?.let { it.sent - it.missed }} of 8 $mode probes succeeded.", color = muted)
            if (r.tcp != null) Text("Ping unavailable or filtered. TCP timing cannot establish packet loss.", color = amber)
            if (r.upMbps == null || r.downMbps == null) Text("Incomplete transfers show as —. Try again later.", color = amber)
        }
    }
    Text("Short sample to speed.cloudflare.com. Rates include connection setup. DNS may be cached. Leaving this tab stops the test.", color = muted)
}

@Composable internal fun ResultRow(name: String, number: Double?, unit: String) {
    Row {
        Text(name, Modifier.weight(1f), color = muted)
        Text(number?.let { "%.2f %s".format(it, unit) } ?: "—", fontWeight = FontWeight.Bold)
    }
}

@Composable private fun SimPanel(state: SimState, session: PilotSession, openTest: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var denied by rememberSaveable { mutableStateOf(false) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        denied = !it
    }
    Heading("SIM comparison")
    when (state.access) {
        SimAccess.PERMISSION -> Panel {
            Heading("Compare operators")
            Text("Allow Phone access to list active SIMs and read each network’s signal. This is optional. SignalPilot does not read phone numbers, IMEI or IMSI.", color = muted)
            Button({ request.launch(android.Manifest.permission.READ_PHONE_STATE) },
                Modifier.fillMaxWidth()) { Text("Allow SIM access") }
            if (denied) {
                Text("Access declined. Other tools still work.", color = amber)
                TextButton({
                    context.startActivity(android.content.Intent(
                        android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        android.net.Uri.parse("package:${context.packageName}")))
                }) { Text("Open app settings") }
            }
        }
        SimAccess.UNSUPPORTED -> Text("This device has no telephony support.")
        SimAccess.UNAVAILABLE -> Text("Android could not list active SIMs. Check SIM settings or try again later.")
        SimAccess.READY -> {
            val lines = state.lines
            if (lines.isEmpty()) {
                Text("No active SIMs reported. Enable a SIM in Android settings.")
                return
            }
            if (lines.size == 1) Text("One SIM visible. Enable a second SIM to compare operators.", color = muted)
            else Panel {
                Heading("At this location")
                compareSims(lines, session.tests).forEach { Text(it) }
                Text("Signal readings can be cached. Stronger signal alone does not guarantee faster data.", color = muted)
            }
            lines.forEach { line ->
                Panel {
                    Heading(line.key.label)
                    val roles = listOfNotNull(
                        "Default data".takeIf { line.defaultData },
                        "Active data SIM".takeIf { line.activeData }
                    )
                    if (roles.isNotEmpty()) Text(roles.joinToString("  •  "), color = mint)
                    if (line.readings.isEmpty()) Text("No LTE or 5G readings from Android.", color = muted)
                    line.readings.forEach {
                        Metric("${it.radio.label} RSRP", it.strength, "dBm")
                        Metric("RSRQ", it.quality, "dB")
                        Metric(if (it.radio == Radio.NR) "SS-SINR" else "RSSNR", it.noiseRatio, "dB")
                    }
                    session.tests[line.key]?.let { test ->
                        HorizontalDivider()
                        Text("Mobile test · " + java.text.DateFormat.getTimeInstance().format(java.util.Date(test.timeMillis)), color = mint)
                        ResultRow("Download", test.result.downMbps, "Mbps")
                        ResultRow("Upload", test.result.upMbps, "Mbps")
                        val mode = if (test.result.tcp == null) "ICMP" else "TCP"
                        ResultRow("$mode latency", test.result.timing?.medianMs, "ms")
                        ResultRow("$mode jitter", test.result.timing?.jitterMs, "ms")
                    }
                }
            }
            if (lines.none { it.activeData })
                Text("Active data SIM unknown. Automatic test matching requires Android 11+ and a reported active subscription.", color = amber)
            Text("Turn off Wi-Fi and VPN. Select a data SIM in Android settings, confirm the operator on Test and run a test. Repeat for the other SIM. Results stay in memory.", color = muted)
            Button(openTest, Modifier.fillMaxWidth()) { Text("Open Test") }
            if (session.tests.isNotEmpty()) OutlinedButton({ session.tests.clear() }) { Text("Clear SIM results") }
        }
    }
}
