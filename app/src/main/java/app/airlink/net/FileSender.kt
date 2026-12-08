package app.airlink.net

import android.content.Context
import app.airlink.data.Peer
import app.airlink.data.StagedFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedOutputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.net.ConnectException
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketException
import java.net.SocketTimeoutException
import java.util.UUID
import kotlin.math.min

sealed interface SendResult {
    data object Delivered : SendResult
    data class Declined(val reason: String) : SendResult
    data class Failed(val message: String) : SendResult
    data object Cancelled : SendResult
}

/**
 * Sends staged files to a peer using the AirLink transfer protocol.
 */
class FileSender {

    @Volatile private var socket: Socket? = null
    @Volatile private var cancelled = false

    fun cancel() {
        cancelled = true
        runCatching { socket?.close() }
    }

    suspend fun send(
        context: Context,
        selfId: String,
        selfName: String,
        selfModel: String,
        peer: Peer,
        files: List<StagedFile>,
        onAccepted: () -> Unit,
        onProgress: (done: Long, currentFile: String) -> Unit
    ): SendResult = withContext(Dispatchers.IO) {
        val total = files.sumOf { it.meta.size }
        var client: Socket? = null
        try {
            val offer = JSONObject()
                .put("type", "offer")
                .put("id", UUID.randomUUID().toString())
                .put("fromId", selfId)
                .put("fromName", selfName)
                .put("fromModel", selfModel)
                .put("files", JSONArray().apply {
                    files.forEach { staged ->
                        put(
                            JSONObject()
                                .put("name", staged.meta.name)
                                .put("size", staged.meta.size)
                                .put("mime", staged.meta.mime)
                        )
                    }
                })
                .toString()

            val s = Socket()
            client = s
            socket = s
            s.connect(InetSocketAddress(peer.ip, peer.port), CONNECT_TIMEOUT_MS)
            s.tcpNoDelay = true
            s.soTimeout = DECISION_TIMEOUT_MS

            s.getOutputStream().write((offer + "\n").toByteArray(Charsets.UTF_8))
            s.getOutputStream().flush()

            val response = readLineLimited(s.getInputStream(), MAX_LINE)
                ?: return@withContext SendResult.Failed("The other device didn't respond")
            val json = try {
                JSONObject(String(response, Charsets.UTF_8))
            } catch (_: Throwable) {
                return@withContext SendResult.Failed("Unexpected response from the other device")
            }

            when (json.optString("type")) {
                "decline" -> return@withContext SendResult.Declined(
                    json.optString("reason").ifBlank { "The receiver declined" }
                )
                "accept" -> onAccepted()
                else -> return@withContext SendResult.Failed("Unexpected response from the other device")
            }

            if (cancelled) return@withContext SendResult.Cancelled

            val output = BufferedOutputStream(s.getOutputStream(), BUFFER_SIZE)
            var done = 0L
            var lastEmit = 0L

            for (staged in files) {
                val input = openStream(context, staged)
                    ?: return@withContext SendResult.Failed("Couldn't read ${staged.meta.name}")
                input.use { stream ->
                    var remaining = staged.meta.size
                    val buffer = ByteArray(BUFFER_SIZE)
                    while (remaining > 0L) {
                        if (cancelled) return@withContext SendResult.Cancelled
                        val want = min(buffer.size.toLong(), remaining).toInt()
                        val read = stream.read(buffer, 0, want)
                        if (read < 0) throw EOFException("${staged.meta.name} changed while sending")
                        output.write(buffer, 0, read)
                        remaining -= read
                        done += read
                        val now = System.currentTimeMillis()
                        if (now - lastEmit > 90L || remaining == 0L) {
                            lastEmit = now
                            onProgress(done, staged.meta.name)
                        }
                    }
                }
            }

            output.flush()
            onProgress(total, files.lastOrNull()?.meta?.name ?: "")
            runCatching {
                s.soTimeout = ACK_TIMEOUT_MS
                readLineLimited(s.getInputStream(), MAX_LINE)
            }
            SendResult.Delivered
        } catch (e: CancellationException) {
            SendResult.Cancelled
        } catch (e: Throwable) {
            if (cancelled) {
                SendResult.Cancelled
            } else {
                val message = when (e) {
                    is ConnectException -> "Couldn't connect to ${peer.name}. Make sure AirLink is open on their device."
                    is SocketTimeoutException -> "${peer.name} didn't respond in time"
                    is SocketException -> "The connection was lost"
                    is EOFException -> e.message ?: "The file changed while sending"
                    else -> e.message ?: "Transfer failed"
                }
                SendResult.Failed(message)
            }
        } finally {
            runCatching { client?.close() }
            if (socket === client) socket = null
        }
    }

    private fun openStream(context: Context, staged: StagedFile): InputStream? = try {
        when {
            staged.file != null -> staged.file.inputStream()
            staged.uri != null -> context.contentResolver.openInputStream(staged.uri)
            else -> null
        }
    } catch (_: Throwable) {
        null
    }

    private fun readLineLimited(input: InputStream, max: Int): ByteArray? {
        val out = java.io.ByteArrayOutputStream()
        var byte = input.read()
        if (byte < 0) return null
        while (byte >= 0 && byte != '\n'.code) {
            if (byte != '\r'.code) {
                out.write(byte)
                if (out.size() > max) throw IOException("Response too large")
            }
            byte = input.read()
        }
        return out.toByteArray()
    }

    companion object {
        private const val CONNECT_TIMEOUT_MS = 6000
        private const val DECISION_TIMEOUT_MS = 90_000
        private const val ACK_TIMEOUT_MS = 30_000
        private const val MAX_LINE = 256 * 1024
        private const val BUFFER_SIZE = 128 * 1024
    }
}
