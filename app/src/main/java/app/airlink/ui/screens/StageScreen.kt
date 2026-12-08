package app.airlink.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.airlink.ui.Air
import app.airlink.ui.CardSurface
import app.airlink.ui.FileRow
import app.airlink.ui.PeerRow
import app.airlink.ui.StatusPill
import app.airlink.ui.TopBar
import app.airlink.ui.formatBytes
import app.airlink.vm.MainViewModel

@Composable
fun StageScreen(
    vm: MainViewModel,
    onPickMore: () -> Unit,
    onBack: () -> Unit
) {
    val staged by vm.staged.collectAsStateWithLifecycle()
    val peers by vm.peers.collectAsStateWithLifecycle()
    val fromShare by vm.stagedFromShare.collectAsStateWithLifecycle()

    val total = staged.sumOf { it.meta.size }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 22.dp)
    ) {
        Spacer(Modifier.height(12.dp))
        TopBar(
            title = if (fromShare) "Share files" else "Send files",
            onBack = onBack
        )
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusPill(
                text = if (staged.size == 1) "1 file" else "${staged.size} files",
                color = Air.Cyan
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = formatBytes(total),
                style = MaterialTheme.typography.bodyMedium,
                color = Air.TextMuted
            )
        }
        Spacer(Modifier.height(14.dp))

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(staged, key = { it.id }) { file ->
                FileRow(
                    meta = file.meta,
                    onRemove = { vm.removeStaged(file.id) }
                )
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(Air.RowShape)
                        .clickable(onClick = onPickMore)
                        .padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        tint = Air.Cyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Add more files",
                        style = MaterialTheme.typography.labelLarge,
                        color = Air.Cyan
                    )
                }
            }

            item {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Send to",
                        style = MaterialTheme.typography.titleLarge,
                        color = Air.TextPrimary
                    )
                    Spacer(Modifier.width(9.dp))
                    Text(
                        text = peers.size.toString(),
                        style = MaterialTheme.typography.labelMedium,
                        color = Air.TextMuted
                    )
                }
                Spacer(Modifier.height(10.dp))
            }

            if (peers.isEmpty()) {
                item {
                    CardSurface(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "No devices nearby",
                                style = MaterialTheme.typography.titleMedium,
                                color = Air.TextPrimary
                            )
                            Spacer(Modifier.height(5.dp))
                            Text(
                                text = "Open AirLink on the other device. You both need to be on the same Wi-Fi network.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Air.TextSecondary,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(7.dp))
                            Text(
                                text = "If the network blocks device-to-device traffic, try a phone hotspot instead.",
                                style = MaterialTheme.typography.labelMedium,
                                color = Air.TextMuted,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                items(peers, key = { it.id }) { peer ->
                    PeerRow(peer = peer, onClick = { vm.sendTo(peer) })
                }
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp, bottom = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        tint = Air.TextMuted,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Recipients must accept before files transfer",
                        style = MaterialTheme.typography.labelMedium,
                        color = Air.TextMuted,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}
