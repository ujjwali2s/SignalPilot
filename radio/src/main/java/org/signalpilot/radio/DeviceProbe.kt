package org.signalpilot.radio

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.TelephonyManager
import org.signalpilot.core.*

/** Call on a worker thread. Restricted modem APIs may return nothing even on capable devices. */
fun deviceProfile(context: Context): DeviceProfile {
    val pm = context.packageManager
    val features = mutableMapOf<Capability, Evidence>()
    fun declare(feature: Capability, present: Boolean) {
        if (present) features[feature] = Evidence.DECLARED
    }
    declare(Capability.WIFI, pm.hasSystemFeature(PackageManager.FEATURE_WIFI))
    declare(Capability.TELEPHONY, pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY))
    declare(Capability.ESIM, pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY_EUICC))
    val modem = context.getSystemService(TelephonyManager::class.java)
    if (modem != null) {
        if (Build.VERSION.SDK_INT >= 30) {
            declare(Capability.DUAL, runCatching { modem.supportedModemCount >= 2 }.getOrDefault(false))
        }
        val mask = if (Build.VERSION.SDK_INT >= 33)
            runCatching { modem.supportedRadioAccessFamily }.getOrDefault(0L) else 0L
        if (mask > 0) {
            declare(Capability.NR, mask and TelephonyManager.NETWORK_TYPE_BITMASK_NR != 0L)
            declare(Capability.LTE, mask and TelephonyManager.NETWORK_TYPE_BITMASK_LTE != 0L)
        }
    }
    return DeviceProfile(Build.MANUFACTURER.trim(), Build.MODEL.trim(), features,
        Build.VERSION.RELEASE.substringBefore('.').toIntOrNull(), Build.VERSION.SDK_INT)
}
