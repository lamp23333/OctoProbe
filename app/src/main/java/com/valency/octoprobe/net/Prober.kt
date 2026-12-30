package com.valency.octoprobe.net

import java.net.ConnectException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class Status { UNKNOWN, CHECKING, OK, SLOW, ERROR, DOWN }

enum class Stage { DNS, TCP, TLS, HTTP }
/** 出结果前的失败原因：只给代码，文案由界面按当前语言取。 */
enum class ProbeError { DNS, TIMEOUT, TLS, REFUSED }

data class Probe(
    val host: String,
    val status: Status = Status.UNKNOWN,
    val dnsMs: Long? = null,
    val tcpMs: Long? = null,
    val tlsMs: Long? = null,
    val httpMs: Long? = null,
    val totalMs: Long? = null,
    val code: Int? = null,
    val ip: String? = null,
    val error: String? = null,
    val errorKind: ProbeError? = null,
    val at: Long = 0L,
    val history: List<Long> = emptyList(),
)

object Prober {

    private const val CONNECT_TIMEOUT = 6000

    suspend fun check(host: String, path: String = "/", timeoutMs: Int = CONNECT_TIMEOUT): Probe = withContext(Dispatchers.IO) {
        val startedAt = System.currentTimeMillis()

        var dnsMs: Long? = null
        var tcpMs: Long? = null
        var tlsMs: Long? = null
        var httpMs: Long? = null
        var code: Int? = null
        var ip: String? = null
        var socket: Socket? = null

        fun mark(): Long = System.nanoTime()
        fun since(t: Long): Long = (System.nanoTime() - t) / 1_000_000

        try {
            var t = mark()
            val address = InetAddress.getByName(host)
            dnsMs = since(t)
            ip = address.hostAddress

            t = mark()
            socket = Socket().apply { connect(InetSocketAddress(address, 443), timeoutMs) }
            tcpMs = since(t)

            t = mark()
            val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
            val ssl = factory.createSocket(socket, host, 443, true) as SSLSocket
            ssl.soTimeout = timeoutMs
            ssl.startHandshake()
            tlsMs = since(t)

            t = mark()
            val request = buildString {
                append("HEAD ").append(path).append(" HTTP/1.1\r\n")
                append("Host: ").append(host).append("\r\n")
                append("User-Agent: OctoProbe/1.1 (Android)\r\n")
                append("Accept: */*\r\n")
                append("Connection: close\r\n\r\n")
            }
            ssl.outputStream.write(request.toByteArray(Charsets.US_ASCII))
            ssl.outputStream.flush()
            val statusLine = ssl.inputStream.bufferedReader().readLine()
            httpMs = since(t)
            code = statusLine?.let {
                Regex("HTTP/\\d(?:\\.\\d)? (\\d{3})").find(it)?.groupValues?.get(1)?.toIntOrNull()
            }
            try {
                ssl.close()
            } catch (_: Exception) {
            }
        } catch (e: Exception) {
            val kind = when (e) {
                is UnknownHostException -> ProbeError.DNS
                is SocketTimeoutException -> ProbeError.TIMEOUT
                is SSLException -> ProbeError.TLS
                is ConnectException -> ProbeError.REFUSED
                else -> null
            }
            return@withContext Probe(
                host = host,
                status = Status.DOWN,
                dnsMs = dnsMs,
                tcpMs = tcpMs,
                tlsMs = tlsMs,
                httpMs = httpMs,
                ip = ip,
                error = if (kind == null) humanize(e) else null,
                errorKind = kind,
                at = startedAt,
            )
        } finally {
            try {
                socket?.close()
            } catch (_: Exception) {
            }
        }

        val total = listOfNotNull(dnsMs, tcpMs, tlsMs, httpMs).sum()
        val status = when {
            code == null -> Status.ERROR
            code in 200..499 -> if (total > 1500L) Status.SLOW else Status.OK
            else -> Status.DOWN
        }
        Probe(
            host = host,
            status = status,
            dnsMs = dnsMs,
            tcpMs = tcpMs,
            tlsMs = tlsMs,
            httpMs = httpMs,
            totalMs = total,
            code = code,
            ip = ip,
            at = startedAt,
        )
    }

    /** 没有对应错误码的异常：保留类名与消息原样输出（不翻译）。 */
private fun humanize(e: Exception): String =
        e.javaClass.simpleName + (e.message?.let { ": $it" } ?: "")
}
