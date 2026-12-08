package app.airlink.vm

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.airlink.data.Direction
import app.airlink.data.FileMeta
import app.airlink.data.IncomingUi
import app.airlink.data.Peer
import app.airlink.data.Screen
import app.airlink.data.StagedFile
import app.airlink.data.TransferStatus
import app.airlink.data.TransferUi
import app.airlink.net.FileReceiverServer
import app.airlink.net.FileSender
import app.airlink.net.PeerDiscovery
import app.airlink.net.ReceiveProgress
import app.airlink.net.SendResult
import app.airlink.net.TransferOffer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val prefs = app.getSharedPreferences("airlink_prefs", Context.MODE_PRIVATE)

    val selfId: String = prefs.getString("device_id", null)
        ?: UUID.randomUUID().toString().also { prefs.edit().putString("device_id", it).apply() }

    val selfModel: String = (Build.MODEL ?: "Android").replace('_', ' ').trim()

    private val _displayName = MutableStateFlow(
        prefs.getString("display_name", null)?.takeIf { it.isNotBlank() } ?: friendlyModelName()
    )
    val displayName: StateFlow<String> = _displayName.asStateFlow()

    private val _peers = MutableStateFlow<List<Peer>>(emptyList())
    val peers: StateFlow<List<Peer>> = _peers.asStateFlow()

    private val connectivity: ConnectivityManager? =
        app.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private val _onWifi = MutableStateFlow(false)
    val onWifi: StateFlow<Boolean> = _onWifi.asStateFlow()
    private val wifiCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = refreshWifi()
        override fun onLost(network: Network) = refreshWifi()
        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) = refreshWifi()
    }

    private val _screen = MutableStateFlow<Screen>(Screen.Home)
    val screen: StateFlow<Screen> = _screen.asStateFlow()

    private val _staged = MutableStateFlow<List<StagedFile>>(emptyList())
    val staged: StateFlow<List<StagedFile>> = _staged.asStateFlow()

    private val _stagedFromShare = MutableStateFlow(false)
    val stagedFromShare: StateFlow<Boolean> = _stagedFromShare.asStateFlow()

    private val _transfer = MutableStateFlow<TransferUi?>(null)
    val transfer: StateFlow<TransferUi?> = _transfer.asStateFlow()

    private val _incoming = MutableStateFlow<IncomingUi?>(null)
    val incoming: StateFlow<IncomingUi?> = _incoming.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private val server = FileReceiverServer(app)
    private var serverPort = 0
    private val discovery: PeerDiscovery

    private var pendingDecision: CompletableDeferred<Boolean>? = null
    private var pendingOfferId: String? = null
    private var incomingTimeoutJob: Job? = null

    private var sender: FileSender? = null
    private var sendJob: Job? = null
    private var speedSampleTime = 0L
    private var speedSampleBytes = 0L
    private var userCancelledReceive = false

    init {
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .build()
        runCatching { connectivity?.registerNetworkCallback(request, wifiCallback) }
        refreshWifi()

        server.onOffer = ::handleIncomingOffer
        server.onProgress = ::handleReceiveProgress
        server.onComplete = ::handleReceiveComplete
        server.onFailed = ::handleReceiveFailure

        serverPort = server.start()
        discovery = PeerDiscovery(
            context = app,
            selfId = selfId,
            selfName = { _displayName.value },
            selfModel = selfModel,
            selfPort = { serverPort }
        )
        discovery.start()

        viewModelScope.launch {
            discovery.peers.collect { _peers.value = it }
        }
    }

    // ---------------------------------------------------------------- intents

    fun handleIntent(intent: Intent?) {
        intent ?: return
        when (intent.action) {
            Intent.ACTION_SEND, Intent.ACTION_SEND_MULTIPLE -> {
                val uris = extractStreamUris(intent)
                if (uris.isNotEmpty()) {
                    stageUris(uris, fromShare = true)
                } else {
                    val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
                        ?: intent.getStringExtra(Intent.EXTRA_TEXT)
                    if (!text.isNullOrBlank()) {
                        stageText(text)
                    } else {
                        message("Nothing to share")
                    }
                }
            }
        }
    }

    private fun extractStreamUris(intent: Intent): List<Uri> {
        val uris = LinkedHashSet<Uri>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)?.let { uris += it }
            intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)?.forEach { uris += it }
        } else {
            @Suppress("DEPRECATION")
            (intent.getParcelableExtra(Intent.EXTRA_STREAM) as? Uri)?.let { uris += it }
            @Suppress("DEPRECATION")
            intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)?.forEach { uris += it }
        }
        intent.clipData?.let { clip ->
            for (i in 0 until clip.itemCount) {
                clip.getItemAt(i)?.uri?.let { uris += it }
            }
        }
        return uris.toList()
    }

    // ---------------------------------------------------------------- staging

    fun stageUris(uris: List<Uri>, fromShare: Boolean = false, sendToPeer: Peer? = null) {
        val unique = uris.distinctBy { it.toString() }
        if (unique.isEmpty()) {
            message("Choose at least one file")
            return
        }
        if (isTransferActive()) {
            message("Finish the current transfer first")
            return
        }

        viewModelScope.launch {
            val built = withContext(Dispatchers.IO) {
                unique.mapNotNull { runCatching { buildStagedFile(it) }.getOrNull() }
            }
            if (built.isEmpty()) {
                message("Couldn't read those files")
                return@launch
            }
            _staged.value = _staged.value + built
            _stagedFromShare.value = fromShare
            _screen.value = Screen.Staging
            if (sendToPeer != null) sendTo(sendToPeer)
        }
    }

    private fun buildStagedFile(uri: Uri): StagedFile? {
        val resolver = getApplication<Application>().contentResolver
        var name: String? = null
        var size = -1L
        runCatching {
            resolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null, null, null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIndex >= 0 && !cursor.isNull(nameIndex)) name = cursor.getString(nameIndex)
                    if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) size = cursor.getLong(sizeIndex)
                }
            }
        }

        val mime = runCatching { resolver.getType(uri) }.getOrNull() ?: guessMime(name)
        val displayName = sanitizeName(name?.takeIf { it.isNotBlank() } ?: "shared-file")

        if (size < 0L) {
            // Some providers don't report a size. Buffer the file locally once so the
            // transfer has a precise length, then send from the cached copy.
            val cache = File(stagingDir(), "${UUID.randomUUID()}-$displayName")
            val copied = runCatching {
                resolver.openInputStream(uri)?.use { input ->
                    cache.outputStream().use { output -> input.copyTo(output, 128 * 1024) }
                } ?: return null
            }.isSuccess
            if (!copied) {
                cache.delete()
                return null
            }
            if (cache.length() == 0L) {
                // A zero-byte provider stream is still a valid, empty file.
            }
            return StagedFile(
                id = UUID.randomUUID().toString(),
                meta = FileMeta(displayName, cache.length(), mime),
                file = cache,
                temporary = true
            )
        }

        return StagedFile(
            id = UUID.randomUUID().toString(),
            meta = FileMeta(displayName, size, mime),
            uri = uri
        )
    }

    private fun stageText(text: String) {
        if (isTransferActive()) {
            message("Finish the current transfer first")
            return
        }
        val trimmed = text.trim()
        if (trimmed.isEmpty()) {
            message("Nothing to share")
            return
        }
        val name = "Shared text.txt"
        val file = File(stagingDir(), "${UUID.randomUUID()}-$name")
        val written = runCatching { file.writeText(trimmed) }.isSuccess
        if (!written) {
            message("Couldn't prepare that text")
            return
        }
        _staged.value = listOf(
            StagedFile(
                id = UUID.randomUUID().toString(),
                meta = FileMeta(name, file.length(), "text/plain"),
                file = file,
                temporary = true
            )
        )
        _stagedFromShare.value = true
        _screen.value = Screen.Staging
    }

    fun removeStaged(id: String) {
        val item = _staged.value.firstOrNull { it.id == id } ?: return
        deleteTemporary(item)
        val remaining = _staged.value.filterNot { it.id == id }
        _staged.value = remaining
        if (remaining.isEmpty()) {
            _stagedFromShare.value = false
            _screen.value = Screen.Home
        }
    }

    fun clearStaged() {
        _staged.value.forEach { deleteTemporary(it) }
        _staged.value = emptyList()
        _stagedFromShare.value = false
        if (!isTransferActive()) _screen.value = Screen.Home
    }

    // ---------------------------------------------------------------- sending

    fun sendTo(peer: Peer) {
        val files = _staged.value
        if (files.isEmpty()) {
            message("Choose some files first")
            return
        }
        if (isTransferActive()) {
            message("A transfer is already in progress")
            return
        }

        val total = files.sumOf { it.meta.size }
        _transfer.value = TransferUi(
            direction = Direction.SENDING,
            peerName = peer.name,
            files = files.map { it.meta },
            totalBytes = total,
            status = TransferStatus.WAITING
        )
        _screen.value = Screen.Transfer

        speedSampleTime = 0L
        speedSampleBytes = 0L
        val fileSender = FileSender()
        sender = fileSender

        sendJob = viewModelScope.launch {
            val result = fileSender.send(
                context = getApplication(),
                selfId = selfId,
                selfName = _displayName.value,
                selfModel = selfModel,
                peer = peer,
                files = files,
                onAccepted = {
                    val current = _transfer.value ?: return@send
                    if (current.status == TransferStatus.WAITING) {
                        _transfer.value = current.copy(status = TransferStatus.TRANSFERRING)
                    }
                },
                onProgress = { done, currentFile -> updateSendProgress(done, currentFile) }
            )

            when (result) {
                is SendResult.Delivered -> {
                    _transfer.value = _transfer.value?.copy(
                        status = TransferStatus.COMPLETE,
                        bytesDone = total,
                        bytesPerSecond = 0L,
                        currentFile = files.lastOrNull()?.meta?.name
                    )
                    cleanupStagedAfterSend()
                }
                is SendResult.Declined -> {
                    _transfer.value = _transfer.value?.copy(
                        status = TransferStatus.DECLINED,
                        bytesPerSecond = 0L,
                        error = result.reason
                    )
                    cleanupStagedAfterSend()
                }
                is SendResult.Failed -> {
                    _transfer.value = _transfer.value?.copy(
                        status = TransferStatus.FAILED,
                        bytesPerSecond = 0L,
                        error = result.message
                    )
                    cleanupStagedAfterSend()
                }
                is SendResult.Cancelled -> {
                    if (_transfer.value?.status != TransferStatus.CANCELLED) {
                        _transfer.value = _transfer.value?.copy(
                            status = TransferStatus.CANCELLED,
                            bytesPerSecond = 0L
                        )
                    }
                    cleanupStagedAfterSend()
                }
            }
        }
    }

    private fun updateSendProgress(done: Long, currentFile: String) {
        val current = _transfer.value ?: return
        if (current.direction != Direction.SENDING) return
        val speed = sampleSpeed(done)
        _transfer.value = current.copy(
            bytesDone = done,
            currentFile = currentFile,
            bytesPerSecond = speed,
            status = TransferStatus.TRANSFERRING
        )
    }

    private fun cleanupStagedAfterSend() {
        _staged.value.forEach { deleteTemporary(it) }
        _staged.value = emptyList()
        _stagedFromShare.value = false
    }

    // ---------------------------------------------------------------- receiving

    private fun handleIncomingOffer(offer: TransferOffer, decision: CompletableDeferred<Boolean>) {
        if (isTransferActive()) {
            decision.complete(false)
            return
        }
        pendingDecision = decision
        pendingOfferId = offer.id

        viewModelScope.launch {
            incomingTimeoutJob?.cancel()
            _incoming.value = IncomingUi(
                id = offer.id,
                fromName = offer.fromName,
                fromModel = offer.fromModel,
                files = offer.files,
                totalBytes = offer.totalBytes
            )
            incomingTimeoutJob = launch {
                delay(55_000)
                if (pendingOfferId == offer.id) {
                    dismissIncoming("Request timed out")
                }
            }
        }
    }

    fun acceptIncoming() {
        val current = _incoming.value ?: return
        val decision = pendingDecision
        pendingDecision = null
        pendingOfferId = null
        incomingTimeoutJob?.cancel()
        userCancelledReceive = false

        _incoming.value = null
        _transfer.value = TransferUi(
            direction = Direction.RECEIVING,
            peerName = current.fromName,
            files = current.files,
            totalBytes = current.totalBytes,
            status = TransferStatus.WAITING
        )
        _screen.value = Screen.Transfer
        speedSampleTime = 0L
        speedSampleBytes = 0L
        decision?.complete(true)
    }

    fun declineIncoming() {
        dismissIncoming("Request declined")
    }

    private fun dismissIncoming(messageText: String?) {
        if (_incoming.value == null) return
        pendingDecision?.complete(false)
        pendingDecision = null
        pendingOfferId = null
        incomingTimeoutJob?.cancel()
        _incoming.value = null
        if (messageText != null) message(messageText)
    }

    private fun handleReceiveProgress(progress: ReceiveProgress) {
        val current = _transfer.value ?: return
        if (current.direction != Direction.RECEIVING) return
        if (current.status == TransferStatus.CANCELLED) return
        val speed = sampleSpeed(progress.bytesDone)
        _transfer.value = current.copy(
            bytesDone = progress.bytesDone,
            currentFile = progress.currentFile,
            bytesPerSecond = speed,
            status = TransferStatus.TRANSFERRING
        )
    }

    private fun handleReceiveComplete(count: Int) {
        val current = _transfer.value ?: return
        if (current.direction != Direction.RECEIVING) return
        if (current.status == TransferStatus.CANCELLED) return
        _transfer.value = current.copy(
            status = TransferStatus.COMPLETE,
            bytesDone = current.totalBytes,
            bytesPerSecond = 0L,
            savedLocation = "Downloads/AirLink"
        )
        message(if (count == 1) "Saved to Downloads/AirLink" else "$count files saved to Downloads/AirLink")
    }

    private fun handleReceiveFailure(rawMessage: String) {
        val current = _transfer.value ?: return
        if (current.direction != Direction.RECEIVING) return
        if (userCancelledReceive || current.status == TransferStatus.CANCELLED) {
            userCancelledReceive = false
            return
        }
        if (current.status == TransferStatus.COMPLETE) return
        _transfer.value = current.copy(
            status = TransferStatus.FAILED,
            bytesPerSecond = 0L,
            error = rawMessage
        )
    }

    // ---------------------------------------------------------------- transfer control

    fun cancelTransfer() {
        val current = _transfer.value ?: return
        when (current.direction) {
            Direction.SENDING -> {
                sender?.cancel()
                sendJob?.cancel()
                _transfer.value = current.copy(status = TransferStatus.CANCELLED, bytesPerSecond = 0L)
                cleanupStagedAfterSend()
            }
            Direction.RECEIVING -> {
                userCancelledReceive = true
                server.cancelCurrent()
                _transfer.value = current.copy(status = TransferStatus.CANCELLED, bytesPerSecond = 0L)
            }
        }
    }

    fun finishTransfer() {
        _transfer.value = null
        _staged.value.forEach { deleteTemporary(it) }
        _staged.value = emptyList()
        _stagedFromShare.value = false
        _screen.value = Screen.Home
    }

    fun goHome() {
        if (isTransferActive()) {
            message("Finish the transfer first")
            return
        }
        clearStaged()
        _screen.value = Screen.Home
    }

    // ---------------------------------------------------------------- profile

    fun setDisplayName(raw: String) {
        val clean = raw.trim().replace(Regex("\\s+"), " ").take(32)
        if (clean.isEmpty()) {
            message("Enter a name first")
            return
        }
        _displayName.value = clean
        prefs.edit().putString("display_name", clean).apply()
        discovery.announceNow()
        message("You'll appear as $clean")
    }

    // ---------------------------------------------------------------- helpers

    private fun isTransferActive(): Boolean {
        val status = _transfer.value?.status
        return status == TransferStatus.WAITING || status == TransferStatus.TRANSFERRING
    }

    private fun refreshWifi() {
        val manager = connectivity ?: return
        _onWifi.value = runCatching {
            manager.allNetworks.any { network ->
                manager.getNetworkCapabilities(network)
                    ?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
            }
        }.getOrDefault(false)
    }

    private fun sampleSpeed(done: Long): Long {
        val now = System.currentTimeMillis()
        if (speedSampleTime == 0L) {
            speedSampleTime = now
            speedSampleBytes = done
            return 0L
        }
        val elapsed = now - speedSampleTime
        if (elapsed < 350L) return _transfer.value?.bytesPerSecond ?: 0L
        val speed = ((done - speedSampleBytes) * 1000L / elapsed).coerceAtLeast(0L)
        speedSampleTime = now
        speedSampleBytes = done
        return speed
    }

    private fun deleteTemporary(file: StagedFile) {
        if (file.temporary) {
            runCatching { file.file?.delete() }
        }
    }

    private fun stagingDir(): File =
        File(getApplication<Application>().cacheDir, "staged").apply { mkdirs() }

    private fun friendlyModelName(): String {
        val model = selfModel.ifBlank { "Android" }
        return model.take(32)
    }

    private fun guessMime(name: String?): String {
        val extension = name?.substringAfterLast('.', "")?.lowercase().orEmpty()
        val guess = if (extension.isNotBlank()) {
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
        } else {
            null
        }
        return guess ?: "application/octet-stream"
    }

    private fun sanitizeName(raw: String): String {
        val cleaned = raw
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .replace(Regex("[\\u0000-\\u001F<>:\"/\\\\|?*]"), "_")
            .trim()
            .ifBlank { "shared-file" }
        return if (cleaned.length <= 120) cleaned else cleaned.take(116) + cleaned.takeLast(4)
    }

    private fun message(text: String) {
        _messages.tryEmit(text)
    }

    override fun onCleared() {
        runCatching { sender?.cancel() }
        sendJob?.cancel()
        pendingDecision?.complete(false)
        runCatching { connectivity?.unregisterNetworkCallback(wifiCallback) }
        server.stop()
        discovery.stop()
        _staged.value.forEach { deleteTemporary(it) }
        runCatching { stagingDir().deleteRecursively() }
        super.onCleared()
    }
}
