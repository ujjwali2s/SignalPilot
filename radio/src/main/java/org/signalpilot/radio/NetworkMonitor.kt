package org.signalpilot.radio

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities.*
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.telephony.*
import org.signalpilot.core.*

/** Call on a worker thread. Returns cached Android observations, never requests a scan. */
class NetworkMonitor(context: Context) {
    private val app = context.applicationContext
    private val watcher = RadioWatcher(app)

    /** Call on the main thread before foreground sampling and after subscription changes. */
    fun watchRadio(activeSubscription: Int?) {
        watcher.bind(activeSubscription?.takeIf { hasPhoneAccess() && SubscriptionManager.isValidSubscriptionId(it) })
    }

    fun stopWatching() = watcher.close()

    private fun hasPhoneAccess() =
        app.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED

    private val connectivity = app.getSystemService(ConnectivityManager::class.java)

    @Suppress("DEPRECATION")
    fun sample(): Snapshot {
        val caps = try {
            val network = connectivity?.activeNetwork ?: return Snapshot(Route.NONE)
            connectivity.getNetworkCapabilities(network) ?: return Snapshot(Route.UNKNOWN)
        } catch (_: RuntimeException) {
            return Snapshot(Route.UNKNOWN)
        }
        val route = when {
            caps.hasTransport(TRANSPORT_VPN) -> Route.VPN
            caps.hasTransport(TRANSPORT_WIFI) -> Route.WIFI
            caps.hasTransport(TRANSPORT_CELLULAR) -> Route.MOBILE
            caps.hasTransport(TRANSPORT_ETHERNET) -> Route.WIRED
            else -> Route.OTHER
        }
        val wifi = if (route == Route.WIFI) optional {
            val info = caps.transportInfo as? WifiInfo
                ?: app.getSystemService(WifiManager::class.java)?.connectionInfo
            Reading(Radio.WIFI, info?.rssi)
        } else null
        val active = activeDataId()
        val phone = optional {
            val manager = app.getSystemService(TelephonyManager::class.java)
            val id = active ?: SubscriptionManager.getDefaultDataSubscriptionId()
            if (manager != null && SubscriptionManager.isValidSubscriptionId(id))
                manager.createForSubscriptionId(id) else manager
        }
        val links = readings(phone)
        val operator = optional { phone?.networkOperatorName?.takeIf { it.isNotBlank() } }
        val evidence = if (active != null && hasPhoneAccess()) {
            val type = optional { phone?.dataNetworkType?.let(::cellularType) }
            watcher.read(active).copy(dataType = type)
        } else RadioEvidence()
        if (active != activeDataId()) return Snapshot(Route.UNKNOWN)
        return Snapshot(route, caps.hasCapability(NET_CAPABILITY_VALIDATED),
            caps.hasCapability(NET_CAPABILITY_CAPTIVE_PORTAL), links, wifi, operator, evidence)
    }

    /** Optional comparison. Consumers must declare and request READ_PHONE_STATE themselves. */
    fun subscriptions(): SimState {
        if (!app.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY))
            return SimState(SimAccess.UNSUPPORTED)
        if (app.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED)
            return SimState(SimAccess.PERMISSION)
        val manager = app.getSystemService(TelephonyManager::class.java)
            ?: return SimState(SimAccess.UNAVAILABLE)
        val infos = optional {
            app.getSystemService(SubscriptionManager::class.java)?.activeSubscriptionInfoList
        } ?: return SimState(SimAccess.UNAVAILABLE)
        val preferred = optional { SubscriptionManager.getDefaultDataSubscriptionId() }
        val active = activeDataId()
        val lines = infos.filter { it.simSlotIndex >= 0 && SubscriptionManager.isValidSubscriptionId(it.subscriptionId) }
            .distinctBy { it.subscriptionId }.sortedBy { it.simSlotIndex }.map { info ->
                val id = info.subscriptionId
                val phone = optional { manager.createForSubscriptionId(id) }
                val carrier = optional { phone?.networkOperatorName }?.takeIf { it.isNotBlank() }
                    ?: info.carrierName?.toString()?.takeIf { it.isNotBlank() } ?: "Unknown operator"
                SimLine(SimKey(id, info.simSlotIndex, carrier), id == preferred, id == active, readings(phone))
            }
        return SimState(SimAccess.READY, lines)
    }

    fun activeDataId(): Int? = if (Build.VERSION.SDK_INT >= 30) optional {
        SubscriptionManager.getActiveDataSubscriptionId().takeIf { SubscriptionManager.isValidSubscriptionId(it) }
    } else null

    private fun readings(phone: TelephonyManager?): List<Reading> =
        optional {
            phone?.signalStrength?.cellSignalStrengths?.mapNotNull {
                when (it) {
                    is CellSignalStrengthNr -> Reading(Radio.NR, it.ssRsrp, it.ssRsrq, it.ssSinr)
                    is CellSignalStrengthLte -> Reading(Radio.LTE, it.rsrp, it.rsrq,
                        if (Build.VERSION.SDK_INT >= 31) it.rssnr else null)
                    else -> null
                }
            }
        }.orEmpty()

    // Telephony and Wi-Fi services can be absent or restricted independently.
    private inline fun <T> optional(read: () -> T): T? =
        try { read() } catch (_: RuntimeException) { null }
}
