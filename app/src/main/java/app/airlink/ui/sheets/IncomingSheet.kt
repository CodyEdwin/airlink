package app.airlink.ui.sheets

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.airlink.data.IncomingUi
import app.airlink.ui.Air
import app.airlink.ui.Avatar
import app.airlink.ui.CardSurface
import app.airlink.ui.FileRow
import app.airlink.ui.GradientButton
import app.airlink.ui.formatBytes

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IncomingSheet(
    incoming: IncomingUi,
    onAccept: () -> Unit,
    onDecline: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDecline,
        sheetState = sheetState,
        containerColor = Air.Surface,
        contentColor = Air.TextPrimary,
        scrimColor = Color.Black.copy(alpha = 0.68f),
        dragHandle = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.Center
            ) {
                androidx.compose.foundation.layout.Box(
                    Modifier
                        .size(width = 38.dp, height = 4.dp)
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(100.dp))
                        .background(Air.Border)
                )
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 18.dp)
        ) {
            Text(
                text = "INCOMING FILES",
                style = MaterialTheme.typography.labelSmall,
                color = Air.Cyan,
                letterSpacing = 1.6.sp
            )
            Spacer(Modifier.height(14.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(name = incoming.fromName, seed = incoming.id, size = 54.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "${incoming.fromName} wants to share",
                        style = MaterialTheme.typography.titleLarge,
                        color = Air.TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = "${if (incoming.files.size == 1) "1 file" else "${incoming.files.size} files"} · ${formatBytes(incoming.totalBytes)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Air.TextSecondary
                    )
                }
            }

            Spacer(Modifier.height(18.dp))
            CardSurface(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp)) {
                    incoming.files.take(3).forEachIndexed { index, meta ->
                        if (index > 0) Spacer(Modifier.height(7.dp))
                        FileRow(meta = meta)
                    }
                    if (incoming.files.size > 3) {
                        Spacer(Modifier.height(9.dp))
                        Text(
                            text = "+ ${incoming.files.size - 3} more",
                            style = MaterialTheme.typography.labelMedium,
                            color = Air.TextMuted,
                            modifier = Modifier.padding(start = 4.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
            GradientButton(
                text = "Accept",
                icon = Icons.Default.Check,
                modifier = Modifier.fillMaxWidth(),
                onClick = onAccept
            )
            Spacer(Modifier.height(4.dp))
            TextButton(
                onClick = onDecline,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Decline",
                    color = Air.TextSecondary,
                    style = MaterialTheme.typography.labelLarge
                )
            }
            Text(
                text = "Only accept files you're expecting. Requests decline automatically after a minute.",
                style = MaterialTheme.typography.labelMedium,
                color = Air.TextMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
            )
        }
    }
}
