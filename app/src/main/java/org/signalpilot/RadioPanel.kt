package org.signalpilot

import android.os.Build
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.signalpilot.core.*

@Composable internal fun RadioPanel(sample: Snapshot, access: SimAccess, openSims: () -> Unit) {
    val e = sample.evidence
    Panel {
        Heading("5G mode & aggregation")
        when {
            Build.VERSION.SDK_INT < 30 -> Text("Active SIM reporting requires Android 11 or later. Raw readings are still shown.", color = muted)
            access == SimAccess.UNSUPPORTED -> Text("This device has no cellular service support.", color = muted)
            access == SimAccess.PERMISSION -> {
                Text("Optional Phone access lets SignalPilot check Android’s data type and carrier indicators.", color = muted)
                TextButton(openSims) { Text("Manage access in SIMs") }
            }
            else -> {
                Text(e.mode.label, color = if (e.mode == RadioMode.CONFLICT) amber else mint)
                Text(e.explanation(sample.route), color = muted)
                if (e.dataType == null) Text("No LTE or NR data type available for the active SIM.", color = amber)
            }
        }
        EvidenceRows(e)
    }
}

@Composable internal fun EvidenceRows(e: RadioEvidence) {
    @Composable fun field(label: String, value: String) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(label, Modifier.weight(1f), color = muted)
            Text(value, Modifier.weight(1f))
        }
    }
    field("Data type", e.dataType?.label ?: "—")
    field("Display base", e.displayBase?.label ?: "—")
    field("Display indicator", e.display.label)
    field("Aggregation", e.aggregation.label)
    if (e.bandwidthsKhz.isNotEmpty()) {
        Text("Serving bandwidths · MHz", color = muted)
        Text(e.bandwidthsKhz.joinToString(" + ") { (it / 1000.0).toString() }, color = mint)
    } else Text("No serving bandwidths reported.", color = muted)
    Text(when (e.aggregation) {
        Aggregation.LTE_CA -> "Android indicates LTE carrier aggregation. The indicator can outlast traffic."
        Aggregation.MULTIPLE -> "Multiple bandwidths can reflect aggregation or dual connectivity. Their sum cannot predict throughput."
        Aggregation.UNKNOWN -> "Missing indicators or a single bandwidth cannot rule out aggregation."
    }, color = muted)
}
