package space.arwndoprtma.ibooth.dash.platform

import kotlinx.coroutines.suspendCancellableCoroutine
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ExecutionException

/**
 * One-shot loopback receiver for the Turnstile token produced by the dashboard's
 * /auth/desktop-verify page. Only a response carrying this listener's random state is accepted.
 */
class CaptchaListener(private val dashUrl: String, private val doneMessage: String) : AutoCloseable {
    private val server = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
    val port get() = server.localPort
    val state: String = ByteArray(24).also(SecureRandom()::nextBytes).joinToString("") { "%02x".format(it) }

    fun pageUrl(lang: String, theme: String) = "$dashUrl$PATH?port=$port&state=$state&lang=${enc(lang)}&theme=${enc(theme)}"

    suspend fun await(): String = suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation { close() }
        Thread({ cont.resumeWith(runCatching { accept() }) }, "idash-captcha").apply { isDaemon = true }.start()
    }

    private fun accept(): String {
        val result = CompletableFuture<String>()
        try {
            server.use {
                val acceptor = Thread({
                    try {
                        // Each connection gets its own thread because browsers open idle speculative sockets.
                        while (true) {
                            val socket = server.accept()
                            Thread({ handle(socket, result) }, "idash-captcha-conn").apply { isDaemon = true }.start()
                        }
                    } catch (e: Exception) {
                        result.completeExceptionally(e)
                    }
                }, "idash-captcha-accept").apply { isDaemon = true }
                acceptor.start()
                return result.get()
            }
        } catch (e: ExecutionException) {
            throw e.cause ?: e
        }
    }

    private fun handle(socket: Socket, result: CompletableFuture<String>) {
        var token: String? = null
        runCatching {
            socket.use {
                socket.soTimeout = 30_000
                val input = socket.getInputStream().bufferedReader(Charsets.ISO_8859_1)
                val line = input.readLine() ?: return
                // Drain the headers so closing the socket doesn't reset the connection on Windows.
                while (!input.readLine().isNullOrEmpty()) Unit
                val parsed = parse(line)
                val bytes = (if (parsed != null) page(doneMessage) else "Invalid request").encodeToByteArray()
                val status = if (parsed != null) "200 OK" else "400 Bad Request"
                val head = "HTTP/1.1 $status\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${bytes.size}\r\n" +
                    "Cache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nConnection: close\r\n\r\n"
                token = parsed
                socket.getOutputStream().apply { write(head.encodeToByteArray()); write(bytes); flush() }
                socket.shutdownOutput()
            }
        }
        token?.let(result::complete)
    }

    internal fun parse(requestLine: String): String? {
        val parts = requestLine.split(' ')
        if (parts.size < 2 || parts[0] != "GET" || !parts[1].startsWith("/callback?")) return null
        val params = runCatching {
            parts[1].substringAfter('?').split('&').associate { p ->
                val k = p.substringBefore('=')
                k to URLDecoder.decode(p.substringAfter('=', ""), "UTF-8")
            }
        }.getOrNull() ?: return null
        val given = params["state"] ?: return null
        if (!MessageDigest.isEqual(given.encodeToByteArray(), state.encodeToByteArray())) return null
        return params["token"]?.takeIf { it.isNotBlank() && it.length < 4096 }
    }

    private fun page(message: String) = """<!doctype html><html><head><meta charset="utf-8"><title>iBooth Dash</title>
<style>body{font-family:system-ui,sans-serif;display:grid;place-items:center;height:90vh;color-scheme:light dark}</style>
<script>history.replaceState(null,'','/done');setTimeout(function(){window.close()},1200)</script></head>
<body><p>$message</p></body></html>"""

    private fun enc(v: String) = URLEncoder.encode(v, "UTF-8")

    override fun close() { runCatching { server.close() } }

    companion object { const val PATH = "/auth/desktop-verify" }
}
