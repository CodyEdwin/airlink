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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.airlink.ui.Air
import app.airlink.ui.Avatar
import app.airlink.ui.CardSurface
import app.airlink.ui.GradientButton

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    displayName: String,
    deviceModel: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by rememberSaveable(displayName) { mutableStateOf(displayName) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Air.Surface,
        contentColor = Air.TextPrimary,
        scrimColor = Color.Black.copy(alpha = 0.68f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 20.dp)
        ) {
            Text(
                text = "PROFILE",
                style = MaterialTheme.typography.labelSmall,
                color = Air.Cyan,
                letterSpacing = 1.6.sp
            )
            Spacer(Modifier.height(16.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(name = name.ifBlank { displayName }, seed = displayName, size = 62.dp)
                Spacer(Modifier.width(15.dp))
                Column {
                    Text(
                        text = name.ifBlank { displayName },
                        style = MaterialTheme.typography.titleLarge,
                        color = Air.TextPrimary
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "This is how you appear nearby",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Air.TextSecondary
                    )
                }
            }

            Spacer(Modifier.height(22.dp))
            OutlinedTextField(
                value = name,
                onValueChange = { if (it.length <= 32) name = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Display name") },
                textStyle = TextStyle(fontSize = 16.sp, color = Air.TextPrimary),
                shape = Air.ButtonShape,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Air.Cyan,
                    unfocusedBorderColor = Air.Border,
                    focusedLabelColor = Air.Cyan,
                    unfocusedLabelColor = Air.TextMuted,
                    cursorColor = Air.Cyan,
                    focusedContainerColor = Air.SurfaceHigh.copy(alpha = 0.5f),
                    unfocusedContainerColor = Air.SurfaceHigh.copy(alpha = 0.5f)
                )
            )

            Spacer(Modifier.height(20.dp))
            CardSurface(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            tint = Air.Cyan,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Private by design",
                            style = MaterialTheme.typography.titleMedium,
                            color = Air.TextPrimary
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Files are sent directly between devices on your Wi-Fi. AirLink never uploads them to a server.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Air.TextSecondary
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        androidx.compose.foundation.layout.Box(
                            Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(Air.TextMuted)
                        )
                        Text(
                            text = "$deviceModel · AirLink 1.0",
                            style = MaterialTheme.typography.labelMedium,
                            color = Air.TextMuted
                        )
                    }
                }
            }

            Spacer(Modifier.height(22.dp))
            GradientButton(
                text = "Save",
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    onSave(name)
                    onDismiss()
                }
            )
        }
    }
}
