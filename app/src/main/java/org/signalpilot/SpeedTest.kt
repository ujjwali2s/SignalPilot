package org.signalpilot

import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants.*
import android.system.StructTimeval
import java.io.IOException
import java.net.*
import javax.net.ssl.HttpsURLConnection
import kotlin.random.Random
import kotlinx.coroutines.*
import org.signalpilot.core.*

private const val HOST = "speed.cloudflare.com"
private const val COUNT = 8

private fun elapsed(start: Long) = (System.nanoTime() - start) / 1e6

private suspend fun probes(checkRoute: () -> Unit, probe: (Int) -> Double?): Timing {
    val samples = mutableListOf<Double?>()
    repeat(COUNT) {
        currentCoroutineContext().ensureActive()
        checkRoute()
        samples.add(probe(it))
        if (it < COUNT - 1) delay(300)
    }
    return summarize(samples)
}

// Linux ping sockets supply the identifier and checksum. Accept only this sequence's reply.
private suspend fun echo(network: Network, ip: Inet4Address, checkRoute: () -> Unit): Timing {
    val fd = Os.socket(AF_INET, SOCK_DGRAM, IPPROTO_ICMP)
    try {
        network.bindSocket(fd)
        Os.connect(fd, ip, 0)
        Os.setsockoptTimeval(fd, SOL_SOCKET, SO_RCVTIMEO, StructTimeval.fromMillis(1000))
        return probes(checkRoute) { seq ->
            val request = byteArrayOf(8, 0, 0, 0, 0, 0, 0, seq.toByte())
            val reply = ByteArray(64)
            val start = System.nanoTime()
            Os.write(fd, request, 0, request.size)
            try {
                val size = Os.read(fd, reply, 0, reply.size)
                if (size >= 8 && reply[0].toInt() == 0 && reply[7] == seq.toByte()) elapsed(start) else null
            } catch (e: ErrnoException) {
                if (e.errno != EAGAIN) throw e
                null
            }
        }
    } finally {
        Os.close(fd)
    }
}

private suspend fun transfer(network: Network, upload: Boolean, checkRoute: () -> Unit): Double? {
    val size = if (upload) 500_000 else 2_000_000
    val path = if (upload) "__up" else "__down?bytes=$size"
    val buffer = if (upload) Random.nextBytes(16384) else ByteArray(16384)
    val conn = network.openConnection(URL("https://$HOST/$path")) as HttpsURLConnection
    conn.instanceFollowRedirects = false
    conn.useCaches = false
    conn.connectTimeout = 5000
    conn.readTimeout = 5000
    conn.setRequestProperty("Accept-Encoding", "identity")
    if (upload) {
        conn.doOutput = true
        conn.requestMethod = "POST"
        conn.setFixedLengthStreamingMode(size)
        conn.setRequestProperty("Content-Type", "application/octet-stream")
    }
    val context = currentCoroutineContext()
    val start = System.nanoTime()
    fun check() {
        context.ensureActive()
        if (elapsed(start) > 20000) throw IOException("Slow transfer")
    }
    return try {
        checkRoute()
        var bytes = 0
        if (upload) conn.outputStream.use { stream ->
            while (bytes < size) {
                check()
                val chunk = minOf(size - bytes, buffer.size)
                stream.write(buffer, 0, chunk)
                bytes += chunk
            }
        }
        if (conn.responseCode !in 200..299) return null
        if (!upload) conn.inputStream.use { stream ->
            while (bytes < size) {
                check()
                val n = stream.read(buffer, 0, minOf(size - bytes, buffer.size))
                if (n < 0) break
                bytes += n
            }
        }
        throughputMbps(size, bytes, System.nanoTime() - start)
    } catch (_: IOException) {
        null
    } finally {
        conn.disconnect()
    }
}

internal suspend fun measure(
    manager: ConnectivityManager,
    owner: SimKey?,
    monitor: org.signalpilot.radio.NetworkMonitor,
    expectedRoute: Route,
    progress: (String) -> Unit
): Checkup {
    val network = manager.activeNetwork ?: error("No network")
    val initialId = if (expectedRoute == Route.MOBILE) monitor.activeDataId() else null
    fun checkedSample(): Snapshot {
        val sample = monitor.sample()
        check(sample.route == expectedRoute && sample.validated && !sample.portal)
        return sample
    }
    checkedSample()
    fun checkRoute() {
        if (network != manager.activeNetwork) error("Connection changed")
        if (expectedRoute == Route.MOBILE) check(initialId == monitor.activeDataId())
        if (owner != null) {
            val caps = manager.getNetworkCapabilities(network) ?: error("Network lost")
            check(caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) &&
                !caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) &&
                !caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
                initialId == owner.subscription)
        }
    }
    suspend fun stage(label: String) {
        currentCoroutineContext().ensureActive()
        checkRoute()
        progress(label)
    }
    stage("Resolving server")
    val start = System.nanoTime()
    val addresses = network.getAllByName(HOST)
    val dns = elapsed(start)
    val ipv4 = addresses.filterIsInstance<Inet4Address>().firstOrNull()
    stage("Checking echo replies")
    val echoes = try {
        ipv4?.let { echo(network, it, ::checkRoute) }
    } catch (_: ErrnoException) {
        null
    } catch (_: IOException) {
        null
    } catch (_: SecurityException) {
        null
    }
    val tcp = if (echoes?.medianMs == null) {
        stage("Checking TCP delay")
        probes(::checkRoute) {
            try {
                network.socketFactory.createSocket().use { socket ->
                    val then = System.nanoTime()
                    socket.connect(InetSocketAddress(addresses.first(), 443), 1500)
                    elapsed(then)
                }
            } catch (_: IOException) { null }
        }
    } else null
    stage("Measuring download")
    val down = transfer(network, false, ::checkRoute)
    stage("Measuring upload")
    val up = transfer(network, true, ::checkRoute)
    val end = checkedSample()
    checkRoute()
    return Checkup.capture(System.currentTimeMillis(), end, Performance(dns, echoes, tcp, down, up))
}
