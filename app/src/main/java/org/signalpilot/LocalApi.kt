package org.signalpilot

import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.ktor.server.websocket.*
import io.ktor.websocket.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.signalpilot.core.exportCsv
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

internal const val PORT = 8765
enum class ApiState { OFF, STARTING, LIVE, STOPPING, FAILED }

class LocalApi(private val data: StateFlow<DevData>) {
    val state = MutableStateFlow(ApiState.OFF)
    val token = MutableStateFlow("")
    private var lifetime: CompletableDeferred<Unit>? = null

    // Start/stop are called from the main thread. Shutdown survives Activity destruction.
    fun start() {
        if (lifetime != null) return
        val done = CompletableDeferred<Unit>()
        lifetime = done
        state.value = ApiState.STARTING
        CoroutineScope(Dispatchers.IO).launch {
            var failed = false
            try {
                val secret = Base64.getUrlEncoder().withoutPadding().encodeToString(
                    ByteArray(32).also { SecureRandom().nextBytes(it) })
                val expected = "Bearer $secret".toByteArray()
                val server = embeddedServer(CIO, host = "127.0.0.1", port = PORT) {
                    install(WebSockets) { maxFrameSize = 4096 }
                    intercept(ApplicationCallPipeline.Plugins) {
                        call.response.headers.append(HttpHeaders.CacheControl, "no-store")
                        val auth = call.request.headers.getAll(HttpHeaders.Authorization)?.singleOrNull()
                        if (done.isCompleted || auth == null ||
                            !MessageDigest.isEqual(expected, auth.toByteArray())) {
                            call.respond(HttpStatusCode.Unauthorized)
                            finish()
                        }
                    }
                    routing {
                        get("/v1/live") {
                            val sample = data.value.window.samples.lastOrNull()
                            if (sample == null) call.respond(HttpStatusCode.NoContent)
                            else call.respondText(json(sample.fields()).toString(), ContentType.Application.Json)
                        }
                        get("/v1/events") {
                            call.respondText(jsonArray(data.value.window.events.map { it.fields() }).toString(), ContentType.Application.Json)
                        }
                        get("/v1/tests") {
                            call.respondText(jsonArray(data.value.tests.map { it.fields() }).toString(), ContentType.Application.Json)
                        }
                        get("/v1/export.json") {
                            call.respondText(jsonArray(data.value.rows()).toString(), ContentType.Application.Json)
                        }
                        get("/v1/export.csv") {
                            call.respondText(exportCsv(data.value.rows()), ContentType.Text.CSV)
                        }
                        webSocket("/v1/stream") {
                            val writer = launch {
                                data.map { it.window.samples.lastOrNull() }.distinctUntilChanged()
                                    .filterNotNull().collect { row ->
                                        if (!done.isCompleted) send(Frame.Text(json(row.fields()).toString()))
                                    }
                            }
                            try {
                                for (message in incoming) {
                                    close(CloseReason(CloseReason.Codes.VIOLATED_POLICY, "Read only"))
                                    break
                                }
                            } finally { writer.cancel() }
                        }
                    }
                }
                try {
                    server.start(wait = false)
                    withContext(Dispatchers.Main) {
                        if (!done.isCompleted) {
                            token.value = secret
                            state.value = ApiState.LIVE
                        }
                    }
                    done.await()
                } finally {
                    done.complete(Unit)
                    server.stop(0, 500)
                }
            } catch (_: Exception) {
                failed = true
            } catch (_: LinkageError) {
                failed = true
            } finally {
                withContext(Dispatchers.Main) {
                    token.value = ""
                    state.value = if (failed) ApiState.FAILED else ApiState.OFF
                    lifetime = null
                }
            }
        }
    }

    fun stop() {
        lifetime?.let {
            token.value = ""
            state.value = ApiState.STOPPING
            it.complete(Unit)
        }
    }
}
