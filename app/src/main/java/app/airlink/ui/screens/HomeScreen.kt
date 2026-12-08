package app.airlink.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.airlink.ui.Air
import app.airlink.ui.CardSurface
import app.airlink.ui.GradientButton
import app.airlink.ui.PeerRow
import app.airlink.ui.Radar
import app.airlink.ui.StatusPill
import app.airlink.ui.TopBar
import app.airlink.vm.MainViewModel

@Composable
fun HomeScreen(
    vm: MainViewModel,
    onPickFiles: () -> Unit,
    onPeerClick: (app.airlink.data.Peer) -> Unit,
    onOpenSettings: () -> Unit
) {
    val peers by vm.peers.collectAsStateWithLifecycle()
    val name by vm.displayName.collectAsStateWithLifecycle()
    val onWifi by vm.onWifi.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 22.dp)
    ) {
        Spacer(Modifier.height(12.dp))
        TopBar(
            title = "AirLink",
            onSettings = onOpenSettings
        )

        if (!onWifi) {
            Spacer(Modifier.height(12.dp))
            CardSurface(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusPill(text = "Wi-Fi off", color = Air.Amber)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "Connect to the same Wi-Fi as the person you're sharing with.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Air.TextSecondary,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        Spacer(Modifier.height(18.dp))

        CardSurface(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Radar(
                    displayName = name,
                    seed = vm.selfId,
                    peersCount = peers.size
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    text = "You're visible nearby",
                    style = MaterialTheme.typography.headlineSmall,
                    color = Air.TextPrimary
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Everyone using AirLink on this Wi-Fi can see you. Files stay on your network.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Air.TextSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
            }
        }

        Spacer(Modifier.height(22.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Nearby",
                style = MaterialTheme.typography.titleLarge,
                color = Air.TextPrimary
            )
            Spacer(Modifier.width(9.dp))
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Air.SurfaceHigh)
                    .padding(horizontal = 9.dp, vertical = 3.dp)
            ) {
                Text(
                    text = peers.size.toString(),
                    fontSize = 11.5.sp,
                    color = Air.TextSecondary
                )
            }
            Spacer(Modifier.weight(1f))
            StatusPill(
                text = if (peers.isEmpty()) "Scanning" else "Live",
                color = if (peers.isEmpty()) Air.Cyan else Air.Good
            )
        }

        Spacer(Modifier.height(12.dp))

        if (peers.isEmpty()) {
            CardSurface(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "No one nearby yet",
                        style = MaterialTheme.typography.titleMedium,
                        color = Air.TextPrimary
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Ask the other person to open AirLink and keep it on screen. You both need to be connected to the same Wi-Fi.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Air.TextSecondary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Still nothing? Some Wi-Fi networks block device-to-device traffic. Try connecting both phones to one phone's hotspot.",
                        style = MaterialTheme.typography.labelMedium,
                        color = Air.TextMuted,
                        textAlign = TextAlign.Center
                    )
                }
            }
            Spacer(Modifier.weight(1f))
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(peers, key = { it.id }) { peer ->
                    PeerRow(peer = peer, onClick = { onPeerClick(peer) })
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        GradientButton(
            text = "Send files",
            modifier = Modifier.fillMaxWidth(),
            onClick = onPickFiles
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = "Direct device-to-device transfer · Nothing is uploaded",
            style = MaterialTheme.typography.labelMedium,
            color = Air.TextMuted,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
    }
}
