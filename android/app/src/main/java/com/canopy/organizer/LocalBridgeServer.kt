package com.canopy.organizer

import android.util.Log
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Loopback-only HTTP bridge (127.0.0.1:19742) so Android browser extensions
 * (Firefox for Android, Kiwi, Lemur, Quetta) can forward completed downloads
 * to the Canopy Rust engine without desktop Native Messaging.
 */
class LocalBridgeServer(
    private val port: Int,
    private val store: ConfigStore,
    private val onOrganized: (String) -> Unit
) {
    private val running = AtomicBoolean(false)
    private var serverSocket: ServerSocket? = null
    private var thread: Thread? = null

    fun start() {
        if (!running.compareAndSet(false, true)) return
        thread = Thread({
            try {
                val socket = ServerSocket(port, 16, InetAddress.getByName("127.0.0.1"))
                serverSocket = socket
                Log.i(TAG, "Bridge listening on http://127.0.0.1:$port")
                while (running.get()) {
                    val client = try {
                        socket.accept()
                    } catch (_: Exception) {
                        break
                    }
                    handleClient(client)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Bridge failed on port $port", e)
            } finally {
                running.set(false)
            }
        }, "canopy-http-bridge")
        thread?.start()
    }

    fun stop() {
        running.set(false)
        try {
            serverSocket?.close()
        } catch (_: Exception) {
        }
        serverSocket = null
    }

    private fun handleClient(socket: Socket) {
        socket.use { client ->
            client.soTimeout = 4000
            val reader = BufferedReader(InputStreamReader(client.getInputStream(), StandardCharsets.UTF_8))
            val requestLine = reader.readLine() ?: return
            val parts = requestLine.split(" ")
            if (parts.size < 2) return
            val method = parts[0]
            val path = parts[1]

            var contentLength = 0
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isEmpty()) break
                if (line.lowercase().startsWith("content-length:")) {
                    contentLength = line.substringAfter(":").trim().toIntOrNull() ?: 0
                }
            }

            val out = client.getOutputStream()
            if (method == "OPTIONS") {
                writeResponse(out, "204 No Content", "text/plain", "")
                return
            }

            if (method == "GET" && path == "/status") {
                val json = JSONObject()
                    .put("ok", true)
                    .put("service", "canopy-android")
                    .put("native_loaded", NativeBridge.isLoaded)
                    .put("version", NativeBridge.version())
                    .toString()
                writeResponse(out, "200 OK", "application/json", json)
                return
            }

            if (method == "POST" && path == "/organize") {
                val bodyChars = CharArray(contentLength.coerceIn(0, 65536))
                var read = 0
                while (read < bodyChars.size) {
                    val r = reader.read(bodyChars, read, bodyChars.size - read)
                    if (r <= 0) break
                    read += r
                }
                val body = String(bodyChars, 0, read)
                try {
                    val req = JSONObject(body)
                    val filePath = req.optString("file_path", "")
                    val domain = req.optString("domain", "").ifBlank { null }
                    val sourceUrl = req.optString("source_url", "").ifBlank { null }
                    val cfg = store.ensureConfig()
                    val resultJson = NativeBridge.organizeSingleFile(
                        filePath = filePath,
                        domain = domain,
                        sourceUrl = sourceUrl,
                        configToml = cfg,
                        journalPath = store.journalFile.absolutePath
                    )
                    val resObj = JSONObject(resultJson)
                    if (resObj.optBoolean("moved", false)) {
                        val dest = resObj.optString("dest", "")
                        if (dest.isNotEmpty()) {
                            onOrganized(dest.substringAfterLast('/'))
                        }
                    }
                    writeResponse(out, "200 OK", "application/json", resultJson)
                } catch (e: Exception) {
                    val err = JSONObject()
                        .put("ok", false)
                        .put("message", e.message ?: "invalid request")
                        .toString()
                    writeResponse(out, "400 Bad Request", "application/json", err)
                }
                return
            }

            writeResponse(out, "404 Not Found", "application/json", """{"ok":false,"message":"not found"}""")
        }
    }

    private fun writeResponse(out: OutputStream, status: String, contentType: String, body: String) {
        val bytes = body.toByteArray(StandardCharsets.UTF_8)
        val headers = (
            "HTTP/1.1 $status\r\n" +
                "Content-Type: $contentType\r\n" +
                "Content-Length: ${bytes.size}\r\n" +
                "Access-Control-Allow-Origin: *\r\n" +
                "Access-Control-Allow-Methods: GET, POST, OPTIONS\r\n" +
                "Access-Control-Allow-Headers: Content-Type\r\n" +
                "Connection: close\r\n\r\n"
            ).toByteArray(StandardCharsets.UTF_8)
        out.write(headers)
        out.write(bytes)
        out.flush()
    }

    companion object {
        private const val TAG = "CanopyBridge"
    }
}
