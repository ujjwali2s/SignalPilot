package org.signalpilot

import android.Manifest.permission.*
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.wifi.WifiManager
import android.net.wifi.ScanResult
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import org.signalpilot.core.*

@SuppressLint("MissingPermission")
private fun cachedAir(context: Context): List<AirSignal> {
    val wifi = context.applicationContext.getSystemService(WifiManager::class.java) ?: return emptyList()
    val now = SystemClock.elapsedRealtime()
    return wifi.scanResults.filter { now - it.timestamp / 1000 in 0L..120000L }.map {
        val width = when (it.channelWidth) {
            ScanResult.CHANNEL_WIDTH_40MHZ -> 40
            ScanResult.CHANNEL_WIDTH_80MHZ, ScanResult.CHANNEL_WIDTH_80MHZ_PLUS_MHZ -> 80
            ScanResult.CHANNEL_WIDTH_160MHZ -> 160
            ScanResult.CHANNEL_WIDTH_320MHZ -> 320
            else -> 20
        }
        AirSignal(it.frequency, it.level, width, it.centerFreq0.takeIf { c -> c > 0 && width > 20 } ?: it.frequency)
    }
}

@Composable internal fun WifiAnalyzer() {
    var open by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var results by remember { mutableStateOf(emptyList<AirChannel>()) }
    var info by remember { mutableStateOf("") }
    fun refresh() {
        results = emptyList()
        if (context.checkSelfPermission(ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            info = "Precise location access is required for cached Wi-Fi results. Other tools still work."
        } else if (!context.getSystemService(LocationManager::class.java).isLocationEnabled) {
            info = "Android location services are off."
        } else scope.launch {
            info = "Reading channel data…"
            runCatching { withContext(Dispatchers.IO) { channels(cachedAir(context)) } }
                .onSuccess {
                    results = it
                    info = if (it.isEmpty()) "No recent results. Check Wi-Fi and try later."
                        else "Snapshot  ·  Channel, MHz, primary / overlapping signals"
                }.onFailure { info = "Channel data unavailable on this device." }
        }
    }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { refresh() }
    Panel {
        TextButton({ open = !open }) { Text(if (open) "Hide Wi-Fi channels" else "Wi-Fi channel analyzer") }
        if (open) {
            Text("Android requires precise location permission to read recent Wi-Fi scans. Only channel frequencies, widths and levels are analyzed locally. No GPS, names or addresses are saved.", color = muted)
            Button({
                if (context.checkSelfPermission(ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) refresh()
                else request.launch(arrayOf(ACCESS_COARSE_LOCATION, ACCESS_FINE_LOCATION))
            }) { Text("Read cached channels") }
            if (info.isNotBlank()) Text(info)
            val low = results.filter { it.mhz < 2500 && it.number in listOf(1,6,11) }
            low.minByOrNull { it.pressure }?.let { best ->
                Text(if (low.all { it.pressure == best.pressure }) "No clear preference among 1, 6 and 11."
                    else "2.4 GHz  ·  Try ${low.filter { it.pressure == best.pressure }.joinToString(" or ") { it.number.toString() }} at 20 MHz where permitted.", color = mint)
            }
            results.forEach {
                Text("Ch ${it.number}     ${it.mhz} MHz     ${it.count} / ${it.overlap}")
                Box(Modifier.fillMaxWidth().height(5.dp).background(muted.copy(alpha = .18f))) {
                    Box(Modifier.fillMaxWidth(it.pressure.toFloat() / results.maxOf { c -> c.pressure }.coerceAtLeast(1)).fillMaxHeight().background(amber))
                }
            }
            if (results.isNotEmpty()) Text("Relative overlap estimate from scans up to two minutes old, including your router. Traffic and non-Wi-Fi interference are unknown.", color = muted)
        }
    }
}
