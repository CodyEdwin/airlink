package app.airlink.ui.screens

import android.app.DownloadManager
import android.content.Intent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.airlink.data.Direction
import app.airlink.data.FileMeta
import app.airlink.data.TransferStatus
import app.airlink.data.TransferUi
import app.airlink.ui.Air
import app.airlink.ui.CardSurface
import app.airlink.ui.FileRow
import app.airlink.ui.GradientButton
import app.airlink.ui.IconCircleButton
import app.airlink.ui.ProgressRing
import app.airlink.ui.StatusPill
import app.airlink.ui.formatBytes
import app.airlink.ui.formatSpeed
import app.airlink.vm.MainViewModel
import kotlin.math.roundToInt

@Composable
fun TransferScreen(
    vm: MainViewModel,
    onDone: () -> Unit
) {
    val transferState by vm.transfer.collectAsStateWithLifecycle()
    val transfer = transferState ?: return
    val context = LocalContext.current

    val animatedProgress by animateFloatAsState(
        targetValue = transfer.progress,
        label = "transfer-progress"
    )

    val isActive = transfer.status == TransferStatus.WAITING ||
        transfer.status == TransferStatus.TRANSFERRING

    val ringColor = when (transfer.status) {
        TransferStatus.COMPLETE -> Air.Good
        TransferStatus.FAILED, TransferStatus.DECLINED -> Air.Bad
        TransferStatus.CANCELLED -> Air.TextMuted
        else -> Air.Cyan
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 22.dp)
    ) {
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (transfer.direction == Direction.SENDING) "Sending" else "Receiving",
                style = MaterialTheme.typography.titleLarge,
                color = Air.TextPrimary,
                modifier = Modifier.weight(1f)
            )
            StatusPill(
                text = when (transfer.status) {
                    TransferStatus.WAITING -> "Waiting"
                    TransferStatus.TRANSFERRING -> "Transferring"
                    TransferStatus.COMPLETE -> "Complete"
                    TransferStatus.DECLINED -> "Declined"
                    TransferStatus.FAILED -> "Failed"
                    TransferStatus.CANCELLED -> "Cancelled"
                },
                color = when (transfer.status) {
                    TransferStatus.COMPLETE -> Air.Good
                    TransferStatus.FAILED, TransferStatus.DECLINED -> Air.Bad
                    TransferStatus.CANCELLED -> Air.TextMuted
                    else -> Air.Cyan
                }
            )
            Spacer(Modifier.width(10.dp))
            IconCircleButton(
                icon = Icons.Default.Close,
                contentDescription = "Close",
                onClick = {
                    if (isActive) vm.cancelTransfer() else onDone()
                }
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(30.dp))
            ProgressRing(
                progress = animatedProgress,
                color = ringColor
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    when (transfer.status) {
                        TransferStatus.COMPLETE -> Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            tint = Air.Good,
                            modifier = Modifier.size(52.dp)
                        )
                        TransferStatus.FAILED, TransferStatus.DECLINED -> Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = null,
                            tint = Air.Bad,
                            modifier = Modifier.size(46.dp)
                        )
                        TransferStatus.CANCELLED -> Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = null,
                            tint = Air.TextMuted,
                            modifier = Modifier.size(42.dp)
                        )
                        else -> {
                            Text(
                                text = "${(animatedProgress * 100f).roundToInt()}%",
                                style = MaterialTheme.typography.displaySmall,
                                color = Air.TextPrimary
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = if (transfer.direction == Direction.SENDING) "SENT" else "RECEIVED",
                                style = MaterialTheme.typography.labelSmall,
                                color = Air.TextMuted
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(26.dp))
            Text(
                text = titleFor(transfer),
                style = MaterialTheme.typography.headlineSmall,
                color = Air.TextPrimary,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(7.dp))
            Text(
                text = subtitleFor(transfer),
                style = MaterialTheme.typography.bodyMedium,
                color = Air.TextSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 16.dp)
            )

            if (isActive) {
                Spacer(Modifier.height(22.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TransferStat(
                        label = "Transferred",
                        value = formatBytes(transfer.bytesDone),
                        detail = "of ${formatBytes(transfer.totalBytes)}"
                    )
                    TransferStat(
                        label = "Speed",
                        value = formatSpeed(transfer.bytesPerSecond).ifBlank { "—" },
                        detail = "direct Wi-Fi",
                        alignEnd = true
                    )
                }
            }

            Spacer(Modifier.height(24.dp))
            FilesSummary(files = transfer.files, totalBytes = transfer.totalBytes)
            Spacer(Modifier.height(20.dp))
        }

        if (isActive) {
            OutlinedButton(
                onClick = { vm.cancelTransfer() },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = Air.ButtonShape
            ) {
                Text(
                    text = "Cancel transfer",
                    color = Air.TextSecondary,
                    fontWeight = FontWeight.Medium
                )
            }
        } else {
            if (transfer.status == TransferStatus.COMPLETE &&
                transfer.direction == Direction.RECEIVING
            ) {
                OutlinedButton(
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(DownloadManager.ACTION_VIEW_DOWNLOADS)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = Air.ButtonShape
                ) {
                    Text("Open Downloads", color = Air.TextSecondary)
                }
                Spacer(Modifier.height(10.dp))
            }
            GradientButton(
                text = "Done",
                icon = Icons.Default.Check,
                modifier = Modifier.fillMaxWidth(),
                onClick = onDone
            )
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun TransferStat(
    label: String,
    value: String,
    detail: String,
    alignEnd: Boolean = false
) {
    Column(horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start) {
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = Air.TextMuted
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = Air.TextPrimary
        )
        Text(
            text = detail,
            style = MaterialTheme.typography.labelMedium,
            color = Air.TextMuted
        )
    }
}

@Composable
private fun FilesSummary(files: List<FileMeta>, totalBytes: Long) {
    CardSurface(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (files.size == 1) "1 file" else "${files.size} files",
                    style = MaterialTheme.typography.titleMedium,
                    color = Air.TextPrimary,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = formatBytes(totalBytes),
                    style = MaterialTheme.typography.labelMedium,
                    color = Air.TextMuted
                )
            }
            Spacer(Modifier.height(10.dp))
            files.take(4).forEachIndexed { index, meta ->
                if (index > 0) Spacer(Modifier.height(7.dp))
                FileRow(meta = meta)
            }
            if (files.size > 4) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "+ ${files.size - 4} more",
                    style = MaterialTheme.typography.labelMedium,
                    color = Air.TextMuted,
                    modifier = Modifier.padding(start = 4.dp)
                )
            }
        }
    }
}

private fun titleFor(transfer: TransferUi): String = when (transfer.status) {
    TransferStatus.WAITING -> if (transfer.direction == Direction.SENDING) {
        "Waiting for ${transfer.peerName}"
    } else {
        "Connecting to ${transfer.peerName}"
    }
    TransferStatus.TRANSFERRING -> if (transfer.direction == Direction.SENDING) {
        "Sending to ${transfer.peerName}"
    } else {
        "Receiving from ${transfer.peerName}"
    }
    TransferStatus.COMPLETE -> if (transfer.direction == Direction.SENDING) {
        "Delivered to ${transfer.peerName}"
    } else {
        "Files saved"
    }
    TransferStatus.DECLINED -> "Request declined"
    TransferStatus.FAILED -> "Transfer failed"
    TransferStatus.CANCELLED -> "Transfer cancelled"
}

private fun subtitleFor(transfer: TransferUi): String = when (transfer.status) {
    TransferStatus.WAITING -> if (transfer.direction == Direction.SENDING) {
        "Ask ${transfer.peerName} to accept on their device."
    } else {
        "Preparing the transfer…"
    }
    TransferStatus.TRANSFERRING -> transfer.currentFile ?: "Transferring…"
    TransferStatus.COMPLETE -> if (transfer.direction == Direction.SENDING) {
        "${transfer.files.size} file${if (transfer.files.size == 1) "" else "s"} delivered directly over Wi-Fi."
    } else {
        "Saved to ${transfer.savedLocation ?: "Downloads/AirLink"}"
    }
    TransferStatus.DECLINED -> transfer.error ?: "The other device declined the request."
    TransferStatus.FAILED -> transfer.error ?: "Something went wrong during the transfer."
    TransferStatus.CANCELLED -> "No files were changed."
}
