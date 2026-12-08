package app.airlink.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.airlink.data.Peer
import app.airlink.data.Screen
import app.airlink.data.TransferStatus
import app.airlink.ui.screens.HomeScreen
import app.airlink.ui.screens.StageScreen
import app.airlink.ui.screens.TransferScreen
import app.airlink.ui.sheets.IncomingSheet
import app.airlink.ui.sheets.SettingsSheet
import app.airlink.vm.MainViewModel

@Composable
fun AirLinkRoot(vm: MainViewModel) {
    val screen by vm.screen.collectAsStateWithLifecycle()
    val incoming by vm.incoming.collectAsStateWithLifecycle()
    val displayName by vm.displayName.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var pendingPeer by remember { mutableStateOf<Peer?>(null) }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        val target = pendingPeer
        pendingPeer = null
        if (uris.isNotEmpty()) {
            vm.stageUris(uris, sendToPeer = target)
        }
    }

    val openPicker: (Peer?) -> Unit = { peer ->
        pendingPeer = peer
        runCatching { picker.launch(arrayOf("*/*")) }
    }

    LaunchedEffect(vm) {
        vm.messages.collect { snackbarHostState.showSnackbar(it) }
    }

    BackHandler(enabled = screen != Screen.Home || incoming != null) {
        when {
            incoming != null -> vm.declineIncoming()
            screen == Screen.Staging -> vm.goHome()
            screen == Screen.Transfer -> {
                val current = vm.transfer.value
                if (current != null &&
                    (current.status == TransferStatus.WAITING || current.status == TransferStatus.TRANSFERRING)
                ) {
                    vm.cancelTransfer()
                } else {
                    vm.finishTransfer()
                }
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        AuroraBackground(Modifier.fillMaxSize())

        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .navigationBarsPadding()
                        .padding(16.dp)
                ) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = Air.SurfaceHigh,
                        contentColor = Air.TextPrimary,
                        actionColor = Air.Cyan,
                        shape = Air.RowShape
                    )
                }
            }
        ) { innerPadding ->
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                AnimatedContent(
                    targetState = screen,
                    transitionSpec = {
                        val order = { state: Screen ->
                            when (state) {
                                Screen.Home -> 0
                                Screen.Staging -> 1
                                Screen.Transfer -> 2
                            }
                        }
                        val forward = order(targetState) >= order(initialState)
                        if (forward) {
                            (slideInHorizontally { it / 5 } + fadeIn()) togetherWith
                                (slideOutHorizontally { -it / 8 } + fadeOut())
                        } else {
                            (slideInHorizontally { -it / 5 } + fadeIn()) togetherWith
                                (slideOutHorizontally { it / 8 } + fadeOut())
                        }
                    },
                    label = "airlink-screen"
                ) { target ->
                    when (target) {
                        Screen.Home -> HomeScreen(
                            vm = vm,
                            onPickFiles = { openPicker(null) },
                            onPeerClick = { peer -> openPicker(peer) },
                            onOpenSettings = { showSettings = true }
                        )
                        Screen.Staging -> StageScreen(
                            vm = vm,
                            onPickMore = { openPicker(null) },
                            onBack = { vm.goHome() }
                        )
                        Screen.Transfer -> TransferScreen(
                            vm = vm,
                            onDone = { vm.finishTransfer() }
                        )
                    }
                }
            }
        }

        incoming?.let { request ->
            IncomingSheet(
                incoming = request,
                onAccept = vm::acceptIncoming,
                onDecline = vm::declineIncoming
            )
        }

        if (showSettings) {
            SettingsSheet(
                displayName = displayName,
                deviceModel = vm.selfModel,
                onSave = vm::setDisplayName,
                onDismiss = { showSettings = false }
            )
        }
    }
}
