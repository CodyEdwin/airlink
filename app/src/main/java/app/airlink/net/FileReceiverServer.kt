package app.airlink.net

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import app.airlink.data.FileMeta
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.min

data class TransferOffer(
    val id: String,
    val fromId: String,
    val fromName: String,
    val fromModel: String,
    val files: List<FileMeta>
) {
    val totalBytes: Long get() = files.sumOf { it.size }
}

data class ReceiveProgress(
    val bytesDone: Long,
    val totalBytes: Long,
    val currentFile: String
)

/**
 * TCP listener that receives incoming file offers.
 *
 * Protocol (UTF-8 JSON lines for control, raw bytes for payload):
 *   sender -> {"type":"offer", ...}
 *   receiver -> {"type":"accept"} | {"type":"decline","reason":...}
 *   sender -> file1 bytes, file2 bytes, ...
 *   receiver -> {"type":"complete"}
 */
class FileReceiverServer(private val context: Context) {

    var onOffer: ((TransferOffer, CompletableDeferred<Boolean>) -> Unit)? = null
    var onProgress: ((ReceiveProgress) -> Unit)? = null
    var onComplete: ((receivedCount: Int) -> Unit)? = null
    var onFailed: ((String) -> Unit)? = null

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var serverSocket: ServerSocket? = null
    private var activeSocket: Socket? = null
    private val serving = AtomicBoolean(false)
    private val resolver = context.applicationContext.contentResolver

    fun start(): Int {
        val socket = ServerSocket(0)
        serverSocket = socket
        scope.launch {
            while (true) {
                val client = try {
                    socket.accept()
                } catch (_: Throwable) {
                    break
                }
                scope.launch { handle(client) }
            }
        }
        return socket.localPort
    }

    fun stop() {
        runCatching { activeSocket?.close() }
        runCatching { serverSocket?.close() }
        serverSocket = null
        scope.cancel()
    }

    fun cancelCurrent() {
        runCatching { activeSocket?.close() }
    }

    private suspend fun handle(socket: Socket) {
        if (!serving.compareAndSet(false, true)) {
            runCatching {
                socket.use {
                    it.getOutputStream().write(decline("Receiver is busy").toByteArray())
                    it.getOutputStream().flush()
                }
            }
            return
        }

        activeSocket = socket
        try {
            socket.soTimeout = OFFER_TIMEOUT_MS
            val input = socket.getInputStream()

            val line = readLineLimited(input, MAX_OFFER_LINE) ?: return
            val json = try {
                JSONObject(String(line, Charsets.UTF_8))
            } catch (_: Throwable) {
                return
            }
            if (json.optString("type") != "offer") return

            val files = parseFiles(json.optJSONArray("files")) ?: run {
                writeLine(socket, decline("Invalid file list"))
                return
            }
            val offer = TransferOffer(
                id = json.optString("id").ifBlank { "offer" },
                fromId = json.optString("fromId"),
                fromName = json.optString("fromName").ifBlank { "Nearby device" }.take(48),
                fromModel = json.optString("fromModel").ifBlank { "Android" }.take(48),
                files = files
            )

            val decision = CompletableDeferred<Boolean>()
            onOffer?.invoke(offer, decision)
            val accepted = withTimeoutOrNull(ACCEPT_TIMEOUT_MS) { decision.await() } ?: false

            if (!accepted) {
                writeLine(socket, decline("Declined"))
                return
            }

            socket.soTimeout = READ_TIMEOUT_MS
            writeLine(socket, JSONObject().put("type", "accept").toString())

            val total = offer.totalBytes
            var done = 0L
            var lastEmit = 0L
            val buffered = BufferedInputStream(input, BUFFER_SIZE)
            val usedNames = existingNames()

            for (meta in files) {
                val uri = createPendingEntry(uniqueName(meta.name, usedNames), meta.mime)
                    ?: throw IOException("Could not create the destination file")
                var ok = false
                try {
                    resolver.openOutputStream(uri)?.use { output ->
                        var remaining = meta.size
                        val buffer = ByteArray(BUFFER_SIZE)
                        while (remaining > 0L) {
                            val want = min(buffer.size.toLong(), remaining).toInt()
                            val read = buffered.read(buffer, 0, want)
                            if (read < 0) throw EOFException("Sender stopped early")
                            output.write(buffer, 0, read)
                            remaining -= read
                            done += read
                            val now = System.currentTimeMillis()
                            if (now - lastEmit > 90L || remaining == 0L) {
                                lastEmit = now
                                onProgress?.invoke(ReceiveProgress(done, total, meta.name))
                            }
                        }
                        output.flush()
                    } ?: throw IOException("Could not open the destination stream")
                    ok = true
                } finally {
                    if (ok) {
                        finishPendingEntry(uri)
                    } else {
                        runCatching { resolver.delete(uri, null, null) }
                    }
                }
            }

            onProgress?.invoke(ReceiveProgress(total, total, files.lastOrNull()?.name ?: ""))
            writeLine(socket, JSONObject().put("type", "complete").put("count", files.size).toString())
            onComplete?.invoke(files.size)
        } catch (t: Throwable) {
            val message = when (t) {
                is EOFException -> "The sender disconnected before finishing"
                is SocketException -> "The connection was closed"
                is java.net.SocketTimeoutException -> "The transfer timed out"
                else -> t.message ?: "Transfer failed"
            }
            onFailed?.invoke(message)
        } finally {
            activeSocket = null
            runCatching { socket.close() }
            serving.set(false)
        }
    }

    private fun parseFiles(array: JSONArray?): List<FileMeta>? {
        if (array == null || array.length() == 0 || array.length() > MAX_FILES) return null
        val result = ArrayList<FileMeta>(array.length())
        var total = 0L
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: return null
            val name = sanitizeName(item.optString("name"))
            val size = item.optLong("size", -1L)
            if (size < 0L || size > MAX_FILE_BYTES) return null
            total += size
            if (total > MAX_TOTAL_BYTES) return null
            val mime = item.optString("mime").ifBlank { "application/octet-stream" }.take(160)
            result += FileMeta(name, size, mime)
        }
        return result
    }

    private fun uniqueName(rawName: String, used: MutableSet<String>): String {
        val name = sanitizeName(rawName)
        if (!used.contains(name)) {
            used += name
            return name
        }
        val dot = name.lastIndexOf('.')
        val base = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        var index = 2
        while (true) {
            val candidate = "$base ($index)$ext"
            if (!used.contains(candidate)) {
                used += candidate
                return candidate
            }
            index++
        }
    }

    private fun existingNames(): MutableSet<String> {
        val names = HashSet<String>()
        try {
            val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
            val projection = arrayOf(MediaStore.Downloads.DISPLAY_NAME)
            val selection = "${MediaStore.Downloads.RELATIVE_PATH}=?"
            val args = arrayOf("${Environment.DIRECTORY_DOWNLOADS}/AirLink/")
            resolver.query(collection, projection, selection, args, null)?.use { cursor ->
                val column = cursor.getColumnIndexOrThrow(MediaStore.Downloads.DISPLAY_NAME)
                while (cursor.moveToNext()) {
                    cursor.getString(column)?.let { names += it }
                }
            }
        } catch (_: Throwable) {
        }
        return names
    }

    private fun createPendingEntry(name: String, mime: String): Uri? {
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, mime)
            put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/AirLink")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        return try {
            resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
        } catch (_: Throwable) {
            null
        }
    }

    private fun finishPendingEntry(uri: Uri) {
        val values = ContentValues().apply {
            put(MediaStore.Downloads.IS_PENDING, 0)
        }
        runCatching { resolver.update(uri, values, null, null) }
    }

    private fun decline(reason: String): String =
        JSONObject().put("type", "decline").put("reason", reason).toString() + "\n"

    private fun writeLine(socket: Socket, line: String) {
        runCatching {
            socket.getOutputStream().write((line + "\n").toByteArray(Charsets.UTF_8))
            socket.getOutputStream().flush()
        }
    }

    /** Reads one newline-terminated line without buffering past the delimiter. */
    private fun readLineLimited(input: InputStream, max: Int): ByteArray? {
        val out = java.io.ByteArrayOutputStream()
        var byte = input.read()
        if (byte < 0) return null
        while (byte >= 0 && byte != '\n'.code) {
            if (byte != '\r'.code) {
                out.write(byte)
                if (out.size() > max) throw IOException("Offer too large")
            }
            byte = input.read()
        }
        return out.toByteArray()
    }

    private fun sanitizeName(raw: String): String {
        val cleaned = raw
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .replace(Regex("[\\u0000-\\u001F<>:\"/\\\\|?*]"), "_")
            .trim()
            .ifBlank { "file" }
        return if (cleaned.length <= 120) cleaned else cleaned.take(116) + cleaned.takeLast(4)
    }

    companion object {
        private const val OFFER_TIMEOUT_MS = 20_000
        private const val READ_TIMEOUT_MS = 60_000
        private const val ACCEPT_TIMEOUT_MS = 60_000L
        private const val MAX_OFFER_LINE = 256 * 1024
        private const val MAX_FILES = 100
        private const val MAX_FILE_BYTES = 50L * 1024 * 1024 * 1024
        private const val MAX_TOTAL_BYTES = 100L * 1024 * 1024 * 1024
        private const val BUFFER_SIZE = 128 * 1024
    }
}
