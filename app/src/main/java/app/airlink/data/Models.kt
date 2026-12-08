package app.airlink.data

import android.net.Uri
import java.io.File

/** A device that is broadcasting its presence on the local network. */
data class Peer(
    val id: String,
    val name: String,
    val model: String,
    val ip: String,
    val port: Int,
    val lastSeen: Long
)

/** Metadata for one file in a transfer. */
data class FileMeta(
    val name: String,
    val size: Long,
    val mime: String
)

/**
 * A file the user has picked (or that was shared into AirLink) and is ready to send.
 * Exactly one of [uri] / [file] is set.
 */
data class StagedFile(
    val id: String,
    val meta: FileMeta,
    val uri: Uri? = null,
    val file: File? = null,
    val temporary: Boolean = false
)

data class IncomingUi(
    val id: String,
    val fromName: String,
    val fromModel: String,
    val files: List<FileMeta>,
    val totalBytes: Long
)

enum class Direction { SENDING, RECEIVING }

enum class TransferStatus { WAITING, TRANSFERRING, COMPLETE, DECLINED, FAILED, CANCELLED }

data class TransferUi(
    val direction: Direction,
    val peerName: String,
    val files: List<FileMeta>,
    val totalBytes: Long,
    val bytesDone: Long = 0L,
    val bytesPerSecond: Long = 0L,
    val currentFile: String? = null,
    val status: TransferStatus = TransferStatus.WAITING,
    val savedLocation: String? = null,
    val error: String? = null
) {
    val progress: Float
        get() = if (totalBytes <= 0L) 0f else (bytesDone.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
}

sealed interface Screen {
    data object Home : Screen
    data object Staging : Screen
    data object Transfer : Screen
}
