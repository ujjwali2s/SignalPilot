package org.signalpilot

import android.app.*
import android.content.Intent
import android.graphics.BitmapFactory
import android.os.Bundle
import androidx.lifecycle.ViewModelProvider
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.signalpilot.core.*
import java.io.ByteArrayOutputStream
import java.net.Socket

/** Explicitly run with am instrument on a debug installation. No phone permissions or external traffic. */
class DeviceSmoke : Instrumentation() {
    override fun onCreate(arguments: Bundle?) { super.onCreate(arguments); start() }

    private fun fetch(token: String): String = Socket("127.0.0.1", 8765).use {
        it.soTimeout = 6000
        val header = if (token.isEmpty()) "" else "Authorization: Bearer $token\r\n"
        it.getOutputStream().write("GET /v1/export.json HTTP/1.1\r\nHost: 127.0.0.1\r\n${header}Connection: close\r\n\r\n".toByteArray())
        it.getInputStream().bufferedReader().readText()
    }

    override fun onStart() {
        val result = Bundle()
        var step = "launch"
        try {
            val app = startActivitySync(Intent(targetContext, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as MainActivity
            waitForIdleSync()
            step = "survey"
            val plan = Floor("Trial", 3, 5, setOf(1)).mark(2, Reading(Radio.NR, -98))
                .mark(3, Reading(Radio.WIFI, -68)).mark(4, Reading(Radio.LTE, -100))
            val cache = java.io.File.createTempFile("survey", ".json", targetContext.cacheDir)
            try {
                cache.writeText(plan.encode())
                check(decode(cache.readText()) == plan)
            } finally { cache.delete() }
            step = "PNG"
            val bytes = ByteArrayOutputStream().also { plan.png(Radio.NR, it) }.toByteArray()
            val image = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            check(image.width == 1080 && image.height == 1035)
            image.recycle()
            runBlocking {
                val dev = withContext(Dispatchers.Main) { ViewModelProvider(app)[Developer::class.java] }
                try {
                    step = "foreground monitor"
                    withContext(Dispatchers.Main) { dev.toggle(true) }
                    withTimeout(20000) { dev.data.first { it.window.samples.size >= 2 } }
                    step = "API startup"
                    withContext(Dispatchers.Main) { dev.api.start() }
                    withTimeout(12000) { dev.api.state.first { it == ApiState.LIVE } }
                    step = "authentication"
                    check(fetch("").startsWith("HTTP/1.1 401"))
                    val reply = fetch(dev.api.token.value)
                    check(reply.startsWith("HTTP/1.1 200") && reply.contains("radioMode"))
                    step = "lifecycle shutdown"
                    withContext(Dispatchers.Main) { app.finish() }
                    withTimeout(12000) { dev.api.state.first { it == ApiState.OFF } }
                    check(dev.api.token.value.isEmpty())
                } finally {
                    withContext(Dispatchers.Main) { dev.toggle(false) }
                }
            }
            result.putString("stream", "PASS survey storage, PNG, live samples, REST authorization and lifecycle shutdown")
            finish(Activity.RESULT_OK, result)
        } catch (e: Throwable) {
            result.putString("stream", "FAIL $step ${e.javaClass.simpleName}")
            finish(Activity.RESULT_CANCELED, result)
        }
    }
}
