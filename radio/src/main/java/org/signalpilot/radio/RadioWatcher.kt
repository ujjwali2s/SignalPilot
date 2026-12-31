package org.signalpilot.radio

import android.annotation.TargetApi
import android.content.Context
import android.os.Build
import android.telephony.*
import org.signalpilot.core.*

internal fun cellularType(value: Int): Radio? = when (value) {
    TelephonyManager.NETWORK_TYPE_LTE -> Radio.LTE
    TelephonyManager.NETWORK_TYPE_NR -> Radio.NR
    else -> null
}

/** One listener per foreground monitor. Queued events update only their own binding. */
internal class RadioWatcher(private val app: Context) : AutoCloseable {
    private class Binding(val id: Int) {
        @Volatile var value = RadioEvidence()
        var cancel: (() -> Unit)? = null

        @TargetApi(30)
        @Suppress("DEPRECATION")
        fun display(info: TelephonyDisplayInfo) {
            val hint = when (info.overrideNetworkType) {
                TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NONE -> DisplayHint.NONE
                TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_LTE_CA -> DisplayHint.LTE_CA
                TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_LTE_ADVANCED_PRO -> DisplayHint.LTE_PRO
                TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_NSA -> DisplayHint.NR_NSA
                TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_NSA_MMWAVE -> DisplayHint.NR_NSA_MMWAVE
                TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_ADVANCED -> DisplayHint.NR_ADVANCED
                else -> DisplayHint.UNKNOWN
            }
            value = value.copy(displayBase = cellularType(info.networkType), display = hint)
        }

        fun service(state: ServiceState?) {
            val widths = if (state?.state == ServiceState.STATE_IN_SERVICE)
                servingBandwidths(state.cellBandwidths ?: intArrayOf()) else emptyList()
            value = if (state?.state == ServiceState.STATE_IN_SERVICE)
                value.copy(bandwidthsKhz = widths) else RadioEvidence()
        }
    }

    @Volatile private var binding: Binding? = null

    fun read(id: Int?): RadioEvidence =
        binding?.takeIf { it.id == id }?.value ?: RadioEvidence()

    fun bind(id: Int?) {
        if (binding?.id == id) return
        close()
        if (id == null || Build.VERSION.SDK_INT < 30) return
        try {
            val phone = app.getSystemService(TelephonyManager::class.java)?.createForSubscriptionId(id) ?: return
            val target = Binding(id)
            if (Build.VERSION.SDK_INT >= 31) modern(phone, target) else legacy(phone, target)
            binding = target
        } catch (_: RuntimeException) {
            // Firmware may restrict registration. Polling still supplies the data type.
        }
    }

    @TargetApi(31)
    private fun modern(phone: TelephonyManager, target: Binding) {
        val listener = object : TelephonyCallback(), TelephonyCallback.DisplayInfoListener,
            TelephonyCallback.ServiceStateListener {
            override fun onDisplayInfoChanged(info: TelephonyDisplayInfo) = target.display(info)
            override fun onServiceStateChanged(state: ServiceState) = target.service(state)
        }
        phone.registerTelephonyCallback(app.mainExecutor, listener)
        target.cancel = { phone.unregisterTelephonyCallback(listener) }
    }

    @TargetApi(30)
    @Suppress("DEPRECATION")
    private fun legacy(phone: TelephonyManager, target: Binding) {
        val listener = object : PhoneStateListener(app.mainExecutor) {
            override fun onDisplayInfoChanged(info: TelephonyDisplayInfo) = target.display(info)
            override fun onServiceStateChanged(state: ServiceState?) = target.service(state)
        }
        phone.listen(listener, PhoneStateListener.LISTEN_DISPLAY_INFO_CHANGED or PhoneStateListener.LISTEN_SERVICE_STATE)
        target.cancel = { phone.listen(listener, PhoneStateListener.LISTEN_NONE) }
    }

    override fun close() {
        val old = binding
        binding = null
        try { old?.cancel?.invoke() } catch (_: RuntimeException) { /* Service or permission lost. */ }
    }
}
