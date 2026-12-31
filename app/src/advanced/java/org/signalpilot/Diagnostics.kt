package org.signalpilot

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.telephony.*
import org.signalpilot.core.*
import org.signalpilot.radio.NetworkMonitor

internal data class LabSample(
    val observation: Observation,
    val cqi: Int?,
    val advance: Int?,
    val csiPower: Int?,
    val csiQuality: Int?,
    val csiSinr: Int?,
    val nrAdvance: Int?,
    val evidence: RadioEvidence,
    val phonePermission: Boolean
)

private inline fun <T> available(block: () -> T): T? =
    try { block() } catch (_: RuntimeException) { null }

internal fun inspect(context: Context, monitor: NetworkMonitor): LabSample {
    val permitted = context.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED
    val id = monitor.activeDataId()
    val snapshot = monitor.sample()
    val phone = available {
        val service = context.getSystemService(TelephonyManager::class.java)
        val selected = id ?: SubscriptionManager.getDefaultDataSubscriptionId()
        if (SubscriptionManager.isValidSubscriptionId(selected)) service?.createForSubscriptionId(selected) else null
    }
    val technology = snapshot.evidence.dataType
    val signals = available { phone?.signalStrength?.cellSignalStrengths }.orEmpty()
    val stable = id == monitor.activeDataId()
    val lte = signals.filterIsInstance<CellSignalStrengthLte>().firstOrNull()?.takeIf { stable }
    val nr = signals.filterIsInstance<CellSignalStrengthNr>().firstOrNull()?.takeIf { stable }
    val link = when (snapshot.route) {
        Route.WIFI -> snapshot.wifi
        Route.MOBILE -> snapshot.cellular.firstOrNull { it.radio == technology && it.strength != null }
        else -> null
    }
    val observation = Observation(SystemClock.elapsedRealtime(), snapshot.route, snapshot.validated,
        id?.takeIf { stable }, technology?.takeIf { stable }, link)
    return LabSample(observation,
        lte?.cqi?.takeIf { it in 0..15 },
        lte?.timingAdvance?.takeIf { it in 0..1282 },
        nr?.csiRsrp?.takeIf { it in -156..-31 },
        nr?.csiRsrq?.takeIf { it in -43..20 },
        nr?.csiSinr?.takeIf { it in -23..40 },
        if (Build.VERSION.SDK_INT >= 34) nr?.timingAdvanceMicros?.takeIf { it in 0..3846 } else null,
        if (stable) snapshot.evidence else RadioEvidence(), permitted)
}
