package org.signalpilot

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import org.signalpilot.core.*

@Entity(tableName = "tests")
data class SavedTest(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timeMs: Long, val route: String, val probe: String,
    val downMbps: Double?, val upMbps: Double?, val latencyMs: Double?,
    val jitterMs: Double?, val dnsMs: Double, val lossPercent: Double?
) {
    fun fields() = linkedMapOf(
        "kind" to "test", "timeMs" to timeMs, "route" to route, "probe" to probe,
        "downMbps" to downMbps, "upMbps" to upMbps, "latencyMs" to latencyMs,
        "jitterMs" to jitterMs, "dnsMs" to dnsMs, "lossPercent" to lossPercent
    )
}

@Dao
interface TestDao {
    @Query("SELECT * FROM tests ORDER BY id DESC LIMIT 100")
    suspend fun latest(): List<SavedTest>

    @Insert suspend fun add(test: SavedTest)
    @Query("DELETE FROM tests WHERE id NOT IN (SELECT id FROM tests ORDER BY id DESC LIMIT 100)")
    suspend fun prune()

    @Transaction suspend fun save(test: SavedTest) {
        add(test)
        prune()
    }

    @Query("DELETE FROM tests") suspend fun clear()
}

@Database(entities = [SavedTest::class], version = 1, exportSchema = false)
abstract class HistoryDb : RoomDatabase() {
    abstract fun tests(): TestDao
}

data class DevData(val window: LogWindow = LogWindow(), val tests: List<SavedTest> = emptyList()) {
    fun rows(): List<Map<String, Any?>> =
        window.samples.map { it.fields() } + window.events.map { it.fields() } + tests.map { it.fields() }
}

internal fun json(row: Map<String, Any?>) = JSONObject().apply {
    row.forEach { (key, value) -> put(key, value ?: JSONObject.NULL) }
}
internal fun jsonArray(rows: List<Map<String, Any?>>) = JSONArray().apply { rows.forEach { put(json(it)) } }

class Developer(application: Application) : AndroidViewModel(application) {
    private val database = lazy {
        Room.databaseBuilder(application, HistoryDb::class.java, "test-history.db").build()
    }
    private val dbLock = Mutex()
    private val mutableData = MutableStateFlow(DevData())
    val data = mutableData.asStateFlow()
    val enabled = MutableStateFlow(false)
    val notice = MutableStateFlow("")
    val api = LocalApi(data)

    fun toggle(on: Boolean) {
        enabled.value = on
        notice.value = ""
        if (on) refreshHistory()
        else {
            api.stop()
            mutableData.value = DevData()
        }
    }

    fun sample(sample: Snapshot) {
        if (enabled.value) mutableData.update {
            it.copy(window = it.window.append(Telemetry.capture(System.currentTimeMillis(), sample)))
        }
    }

    fun record(route: Route, test: Performance) {
        if (!enabled.value) return
        val row = SavedTest(timeMs = System.currentTimeMillis(), route = route.name,
            probe = if (test.tcp == null) "ICMP" else "TCP",
            downMbps = test.downMbps, upMbps = test.upMbps, latencyMs = test.timing?.medianMs,
            jitterMs = test.timing?.jitterMs, dnsMs = test.dnsMs,
            lossPercent = test.echo?.takeIf { it.medianMs != null }?.lossPercent)
        refreshHistory { it.save(row) }
    }

    fun clear() {
        mutableData.value = DevData()
        refreshHistory { it.clear() }
    }

    private fun refreshHistory(action: suspend (TestDao) -> Unit = {}) {
        viewModelScope.launch {
            try {
                dbLock.withLock {
                    val dao = database.value.tests()
                    action(dao)
                    val rows = dao.latest()
                    if (enabled.value) mutableData.update { it.copy(tests = rows) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                notice.value = "Could not access local test history."
            }
        }
    }

    fun export(uri: Uri, csv: Boolean) {
        val snapshot = data.value
        viewModelScope.launch {
            notice.value = "Saving…"
            try {
                withContext(Dispatchers.IO) {
                    val rows = snapshot.rows()
                    val text = if (csv) exportCsv(rows) else jsonArray(rows).toString(2)
                    val stream = getApplication<Application>().contentResolver.openOutputStream(uri, "wt")
                        ?: error("File unavailable")
                    stream.bufferedWriter().use { it.write(text) }
                }
                notice.value = "Export saved"
            } catch (_: Exception) {
                notice.value = "Export failed. Choose another destination."
            }
        }
    }

    override fun onCleared() {
        api.stop()
        if (database.isInitialized()) database.value.close()
    }
}
