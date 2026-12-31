package org.signalpilot

import android.app.Application
import android.net.Uri
import android.util.JsonReader
import android.util.JsonToken
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject
import org.signalpilot.core.*
import org.signalpilot.radio.deviceProfile
import java.io.InputStream

private val labelPattern = Regex("""[\p{L}\p{N}][\p{L}\p{N} ._()+/-]{0,79}""")

private fun DeviceProfile.report(): String = JSONObject().apply {
    put("schemaVersion", 1)
    put("manufacturer", manufacturer)
    put("model", model)
    put("androidVersion", androidVersion ?: JSONObject.NULL)
    put("apiLevel", apiLevel)
    put("features", JSONObject().apply {
        Capability.entries.forEach { put(it.key, evidence(it).name) }
    })
}.toString(2)

// Imported files cannot add source links or assert manufacturer specifications.
private fun readReport(input: InputStream): DeviceProfile {
    val buffer = ByteArray(8193)
    var count = 0
    while (count < buffer.size) {
        val n = input.read(buffer, count, buffer.size - count)
        if (n < 0) break
        require(n > 0)
        count += n
    }
    val bytes = buffer.copyOf(count)
    require(bytes.size <= 8192)
    val fields = mutableMapOf<String, String>()
    val features = mutableMapOf<Capability, Evidence>()
    JsonReader(bytes.inputStream().reader()).use { reader ->
        reader.beginObject()
        while (reader.hasNext()) {
            val key = reader.nextName()
            require(key !in fields)
            fields[key] = when (key) {
                "manufacturer", "model" -> {
                    require(reader.peek() == JsonToken.STRING)
                    reader.nextString().also { require(labelPattern.matches(it) && !Regex("""\d{12}""").containsMatchIn(it)) }
                }
                "schemaVersion", "androidVersion", "apiLevel" -> {
                    if (key == "androidVersion" && reader.peek() == JsonToken.NULL) {
                        reader.nextNull()
                        ""
                    } else {
                        require(reader.peek() == JsonToken.NUMBER)
                        reader.nextInt().toString()
                    }
                }
                "features" -> {
                    reader.beginObject()
                    while (reader.hasNext()) {
                        val name = reader.nextName()
                        val feature = Capability.entries.single { it.key == name }
                        require(feature !in features)
                        val status = Evidence.valueOf(reader.nextString())
                        require(status in feature.reportValues())
                        features[feature] = status
                    }
                    reader.endObject()
                    "ok"
                }
                else -> error("Unexpected field")
            }
        }
        reader.endObject()
        require(reader.peek() == JsonToken.END_DOCUMENT)
    }
    require(fields.size == 6 && fields["schemaVersion"] == "1" && features.size == Capability.entries.size)
    val api = fields.getValue("apiLevel").toInt()
    val android = fields.getValue("androidVersion").toIntOrNull()
    require(api in 29..99 && (android == null || android in 10..99))
    for ((radio, metrics) in mapOf(
        Capability.LTE to listOf(Capability.LTE_POWER, Capability.LTE_QUALITY, Capability.RSSNR),
        Capability.NR to listOf(Capability.NR_POWER, Capability.NR_QUALITY, Capability.SINR)
    )) {
        if (metrics.any { features[it] == Evidence.OBSERVED }) {
            require(features[radio] == Evidence.OBSERVED && features[Capability.TELEPHONY] == Evidence.OBSERVED)
        }
    }
    return DeviceProfile(fields.getValue("manufacturer"), fields.getValue("model"), features, android, api)
}

private fun loadCatalog(app: Application): List<DeviceProfile> {
    val specs = app.assets.open("specifications.json").bufferedReader().use { JSONArray(it.readText()) }
    val devices = List(specs.length()) { index ->
        val item = specs.getJSONObject(index)
        val listed = item.getJSONObject("features")
        DeviceProfile(item.getString("manufacturer"), item.getString("model"),
            Capability.entries.filter { listed.has(it.key) }.associateWith { Evidence.valueOf(listed.getString(it.key)) },
            region = item.getString("region"), source = item.getString("source"))
    }
    return devices + app.assets.list("reports").orEmpty().filter { it.endsWith(".json") }.map {
        app.assets.open("reports/$it").use(::readReport)
    }
}

class DeviceCatalog(app: Application) : AndroidViewModel(app) {
    val current = MutableStateFlow<DeviceProfile?>(null)
    val bundled = MutableStateFlow<List<DeviceProfile>>(emptyList())
    val imported = MutableStateFlow<List<DeviceProfile>>(emptyList())
    val notice = MutableStateFlow("")
    var pending: String? = null
        private set

    init {
        viewModelScope.launch {
            try {
                bundled.value = withContext(Dispatchers.IO) { loadCatalog(app) }
            } catch (_: Exception) {
                notice.value = "Bundled catalog unavailable."
            }
        }
    }

    suspend fun identify() {
        val profile = withContext(Dispatchers.IO) { deviceProfile(getApplication()) }
        current.value = profile.copy(features = profile.features +
            current.value?.features.orEmpty().filterValues { it == Evidence.OBSERVED })
    }

    fun observe(sample: Snapshot, sims: SimState) {
        current.value = current.value?.observe(sample, sims.lines)
    }

    fun preview(): String? {
        val report = current.value?.report() ?: return null
        return try {
            report.byteInputStream().use(::readReport)
            pending = report
            report
        } catch (_: Exception) {
            notice.value = "This device label cannot be exported safely."
            null
        }
    }

    fun save(uri: Uri?) {
        val report = pending ?: return
        pending = null
        if (uri == null) return
        viewModelScope.launch {
            notice.value = try {
                withContext(Dispatchers.IO) {
                    val stream = getApplication<Application>().contentResolver.openOutputStream(uri, "wt")
                        ?: error("File unavailable")
                    stream.bufferedWriter().use { it.write(report) }
                }
                "Report saved. Review before contributing to devices/reports/."
            } catch (_: Exception) { "Could not save report." }
        }
    }

    fun load(uri: Uri) {
        viewModelScope.launch {
            notice.value = try {
                val profile = withContext(Dispatchers.IO) {
                    getApplication<Application>().contentResolver.openInputStream(uri)?.use(::readReport)
                        ?: error("File unavailable")
                }
                imported.value = (listOf(profile) + imported.value).distinct().take(30)
                "Loaded ${profile.name} for this session."
            } catch (_: Exception) { "Invalid or unreadable SignalPilot device report." }
        }
    }
}
