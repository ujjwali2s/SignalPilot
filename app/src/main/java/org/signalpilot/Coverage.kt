package org.signalpilot

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import androidx.core.content.edit
import androidx.core.graphics.createBitmap
import org.json.JSONObject
import org.signalpilot.core.*
import java.io.OutputStream
import java.text.DateFormat
import java.util.Date

internal fun Floor.encode() = JSONObject().apply {
    put("name", this@encode.name)
    put("columns", columns)
    put("rows", rows)
    put("walls", org.json.JSONArray(walls.toList()))
    Radio.entries.forEach { radio ->
        put(radio.name, JSONObject().apply { layer(radio).forEach { (i, v) -> put(i.toString(), v) } })
    }
}.toString()

internal fun decode(data: String): Floor {
    val obj = JSONObject(data)
    val walls = obj.getJSONArray("walls")
    return Floor(obj.getString("name"), obj.getInt("columns"), obj.getInt("rows"),
        (0 until walls.length()).map { walls.getInt(it) }.toSet(),
        Radio.entries.associateWith { radio ->
            val layer = obj.getJSONObject(radio.name)
            layer.keys().asSequence().associate { it.toInt() to layer.getInt(it) }
        })
}

private fun Floor.tint(i: Int, radio: Radio): Color {
    if (i in walls) return Color(0xff071013)
    val link = Reading(radio, layer(radio)[i])
    return when {
        link.weakSignal -> Color(0xffff937f)
        link.strongSignal -> mint
        link.strength != null -> amber
        else -> Color(0xff26444c)
    }
}

internal fun Floor.png(radio: Radio, stream: OutputStream) {
    val bitmap = createBitmap(1080, 260 + rows * 155)
    val canvas = Canvas(bitmap)
    canvas.drawColor(0xff091519.toInt())
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = mint.toArgb(); textSize = 36f }
    canvas.drawText("SignalPilot   /   ${radio.label}   /   dBm", 48f, 68f, paint)
    paint.color = android.graphics.Color.WHITE
    canvas.drawText(name, 48f, 126f, paint)
    val width = 984f / columns
    cells.forEach { i ->
        val x = 48 + i % columns * width
        val y = 160f + i / columns * 155
        paint.color = tint(i, radio).toArgb()
        canvas.drawRoundRect(x, y, x + width - 8, y + 147, 18f, 18f, paint)
        paint.color = if (i in layer(radio)) android.graphics.Color.BLACK else android.graphics.Color.WHITE
        canvas.drawText(label(i), x + 18, y + 52, paint)
        canvas.drawText(if (i in walls) "×" else layer(radio)[i]?.toString() ?: "—", x + 18, y + 110, paint)
    }
    paint.color = muted.toArgb()
    paint.textSize = 29f
    canvas.drawText("Green strong   /   Amber fair   /   Red weak   /   — unknown   /   × excluded", 48f, bitmap.height - 40f, paint)
    check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream))
    bitmap.recycle()
}

@Composable internal fun Coverage(sample: Snapshot, session: PilotSession) {
    var floor by session::floor
    var radio by session::layer
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("surveys", 0) }
    var saved by remember { mutableStateOf(prefs.all.keys.sortedDescending()) }
    var editing by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val export = rememberLauncherForActivityResult(CreateDocument("image/png")) { uri ->
        if (uri != null) {
            val capture = floor
            val band = radio
            scope.launch {
                message = withContext(Dispatchers.IO) {
                    runCatching {
                        requireNotNull(context.contentResolver.openOutputStream(uri)).use { capture.png(band, it) }
                        "PNG saved"
                    }.getOrDefault("Could not write PNG")
                }
            }
        }
    }
    val reading = (sample.cellular + listOfNotNull(sample.wifi)).firstOrNull { it.radio == radio && it.strength != null }
    val data = floor.layer(radio)
    val empty = floor.layers.values.all { it.isEmpty() }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(floor.name.ifBlank { "Indoor survey" }, Modifier.weight(1f), fontSize = 21.sp)
        TextButton({ editing = !editing }) { Text(if (editing) "Done" else "Edit plan") }
    }
    if (editing) {
        OutlinedTextField(floor.name, { floor = floor.copy(name = it.take(32)) }, singleLine = true, label = { Text("Plan name") })
        if (empty) {
            listOf("Columns" to floor.columns, "Rows" to floor.rows).forEach { (title, n) ->
                fun resize(v: Int) {
                    floor = if (title == "Rows") floor.copy(rows = v, walls = emptySet())
                        else floor.copy(columns = v, walls = emptySet())
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("$title   $n", Modifier.weight(1f))
                    TextButton({ resize(n - 1) }, enabled = n > 2) { Text("−") }
                    TextButton({ resize(n + 1) }, enabled = n < if (title == "Rows") 8 else 6) { Text("+") }
                }
            }
            Text("Resize first, then tap to exclude walls or unused areas. Resizing resets exclusions.", color = muted)
        } else Text("Start a fresh survey to change the layout.", color = muted)
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Radio.entries.forEach { r -> FilterChip(r == radio, { radio = r }, { Text(r.label) }) }
        }
        Text(reading?.let { "${it.strength} dBm  ·  Tap a spot to record or replace" }
            ?: "No ${radio.label} reading. Wait for Android to report a value.", color = mint)
    }
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        floor.cells.chunked(floor.columns).forEach { line ->
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                line.forEach { i ->
                    Column(Modifier.weight(1f).background(floor.tint(i, radio), RoundedCornerShape(10.dp))
                        .clickable(enabled = if (editing) empty else i !in floor.walls && reading != null) {
                            floor = if (editing) floor.copy(walls = if (i in floor.walls) floor.walls - i else floor.walls + i)
                                else floor.mark(i, requireNotNull(reading))
                            message = ""
                        }.heightIn(min = 58.dp).padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        val color = if (i in data) Color.Black else Color.White
                        Text(floor.label(i), color = color, fontSize = 12.sp)
                        Text(if (i in floor.walls) "×" else data[i]?.toString() ?: "—", color = color, fontSize = 14.sp)
                    }
                }
            }
        }
    }
    Text("Green strong  ·  Amber fair  ·  Red weak\n— unmeasured  ·  × excluded", color = muted, fontSize = 13.sp)
    floor.best(radio)?.let { best ->
        Text("Best signal   ${floor.label(best)}  ·  ${data[best]} dBm   /   ${data.size} spots")
        val weak = floor.weak(radio)
        if (weak.isNotEmpty()) Text("Possible dead zones   ${weak.joinToString { floor.label(it) }}. Retest here.", color = amber)
        if (radio == Radio.WIFI) floor.routerTrial()?.let {
            Text("Try the router near ${floor.label(it)} and repeat the survey. This estimate assumes equal spacing and ignores wall material.")
        }
    }
    session.baseline?.let { prev ->
        val delta = floor.change(prev, radio)
        Text(delta?.let { "vs ${prev.name}   %+.1f dB on matching spots".format(it) }
            ?: "Comparison needs the same plan name, layout and shared measured spots.", color = mint)
        TextButton({ session.baseline = null }) { Text("End comparison") }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button({
            val key = System.currentTimeMillis().toString()
            prefs.edit { putString(key, floor.encode()) }
            saved = prefs.all.keys.sortedDescending()
            message = "Saved on this phone"
        }, enabled = !empty && floor.name.isNotBlank()) { Text("Save map") }
        OutlinedButton({ export.launch("SignalPilot-$radio.png") }, enabled = data.isNotEmpty()) { Text("Export PNG") }
    }
    if (message.isNotEmpty()) Text(message, color = mint)
    var confirm by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
    TextButton({ confirm = "Clear all unsaved readings and keep this layout?" to { floor = floor.copy(layers = emptyMap()); message = "" } }) { Text("Fresh survey") }
    if (saved.isNotEmpty()) Heading("Saved surveys")
    saved.forEach { key ->
        val past = remember(key) { runCatching { decode(prefs.getString(key, null)!!) }.getOrNull() }
        Panel {
            Text("${past?.name ?: "Unreadable"}   ·   ${DateFormat.getDateTimeInstance().format(Date(key.toLong()))}")
            Row {
                if (past != null) {
                    TextButton({ confirm = "Replace current survey with saved readings?" to { floor = past; editing = false; message = "" } }) { Text("Open") }
                    TextButton({ session.baseline = past; message = "Comparison shown above" }) { Text("Compare") }
                }
                TextButton({ confirm = "Delete this saved survey?" to {
                    prefs.edit { remove(key) }
                    saved = saved - key
                    if (session.baseline == past) session.baseline = null
                    message = ""
                } }) { Text("Delete") }
            }
        }
    }
    confirm?.let { (title, action) ->
        AlertDialog(onDismissRequest = { confirm = null }, title = { Text(title) },
            confirmButton = { TextButton({ action(); confirm = null }) { Text("Continue") } },
            dismissButton = { TextButton({ confirm = null }) { Text("Cancel") } })
    }
}
