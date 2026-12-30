package id.mixdeck.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import id.mixdeck.app.model.ChannelMeterData
import id.mixdeck.app.model.DockTab
import id.mixdeck.app.ui.components.PersistentBottomDock
import id.mixdeck.app.ui.components.TopConsoleBar
import id.mixdeck.app.ui.screens.AudioRoutingScreen
import id.mixdeck.app.ui.screens.ChannelFxSheet
import id.mixdeck.app.ui.screens.EasyModeScreen
import id.mixdeck.app.ui.screens.KitManagerDialog
import id.mixdeck.app.ui.screens.MeterSuiteScreen
import id.mixdeck.app.ui.screens.MixerScreen
import id.mixdeck.app.ui.screens.PadEditorSheet
import id.mixdeck.app.ui.screens.SamplePadsScreen
import id.mixdeck.app.ui.theme.MixDeckColors
import id.mixdeck.app.ui.theme.MixDeckTheme
import id.mixdeck.app.viewmodel.MixerViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: MixerViewModel by viewModels()
    private var pendingPadImportIdx: Int? = null

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        viewModel.setMicPermissionGranted(granted)
    }

    private val padFilePicker = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        val idx = pendingPadImportIdx
        pendingPadImportIdx = null
        if (uri != null && idx != null) {
            viewModel.importPadAudio(idx, uri)
        }
    }

    private val bgmFilePicker = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importBgmAudio(uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        checkAndRequestPermissions()

        setContent {
            MixDeckTheme {
                val state by viewModel.uiState.collectAsState()

                Scaffold(
                    containerColor = MixDeckColors.ConsoleGround,
                    topBar = {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MixDeckColors.ChassisSurface)
                                .statusBarsPadding()
                        ) {
                            TopConsoleBar(
                                telemetry = state.telemetry,
                                onToggleEngine = { viewModel.toggleEngine() },
                                onStopAll = { viewModel.stopAllPads() }
                            )
                        }
                    },
                    bottomBar = {
                        PersistentBottomDock(
                            activeTab = state.activeTab,
                            onSelectTab = { viewModel.selectTab(it) }
                        )
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        when (state.activeTab) {
                            DockTab.MIXER -> MixerScreen(
                                state = state,
                                onUpdateChannel = viewModel::updateChannel,
                                onOpenChannelFx = viewModel::openChannelFx,
                                onResetClips = viewModel::resetAllClips,
                                onPickBgmFile = { bgmFilePicker.launch(arrayOf("audio/*")) },
                                onToggleBgmPlay = viewModel::toggleBgmPlay,
                                onToggleBgmLoop = viewModel::toggleBgmLoop,
                                onSeekBgm = viewModel::seekBgm
                            )
                            DockTab.PADS -> SamplePadsScreen(
                                state = state,
                                onSelectBank = viewModel::selectPadBank,
                                onToggleEditMode = viewModel::togglePadEditMode,
                                onOpenKitManager = { viewModel.setShowKitManager(true) },
                                onStopAll = viewModel::stopAllPads,
                                onPadDown = viewModel::triggerPadDown,
                                onPadUp = viewModel::releasePadUp,
                                onOpenPadEditor = viewModel::openPadEditor,
                                onDismissImportError = viewModel::clearImportError
                            )
                            DockTab.EASY -> EasyModeScreen(
                                state = state,
                                onUpdateChannel = viewModel::updateChannel,
                                onOpenChannelFx = viewModel::openChannelFx,
                                onToggleMicMonitor = {
                                    viewModel.setMicMonitorEnabled(!state.micMonitorEnabled)
                                },
                                onTriggerControlKey = viewModel::triggerControlKey,
                                onCycleControlKeyColor = viewModel::cycleControlKeyColor,
                                onPickBgmFile = { bgmFilePicker.launch(arrayOf("audio/*")) },
                                onToggleBgmPlay = viewModel::toggleBgmPlay,
                                onPadDown = viewModel::triggerPadDown,
                                onPadUp = viewModel::releasePadUp,
                                onResetClips = viewModel::resetAllClips
                            )
                            DockTab.METER -> MeterSuiteScreen(
                                state = state,
                                onResetClips = viewModel::resetAllClips,
                                onStartEngine = viewModel::startEngine
                            )
                            DockTab.AUDIO -> AudioRoutingScreen(
                                state = state,
                                onRequestMicPermission = { checkAndRequestPermissions(forcePrompt = true) },
                                onToggleEngine = viewModel::toggleEngine,
                                onToggleMicMonitor = viewModel::setMicMonitorEnabled,
                                onRefreshDevices = viewModel::refreshAudioDevices,
                                onSelectInput = viewModel::selectInputDevice,
                                onSelectOutput = viewModel::selectOutputDevice,
                                onOpenKitManager = { viewModel.setShowKitManager(true) }
                            )
                        }

                        state.statusNotice?.let { msg ->
                            Snackbar(
                                modifier = Modifier.padding(12.dp),
                                containerColor = MixDeckColors.StripSurface,
                                contentColor = MixDeckColors.TextPrimary,
                                action = {
                                    TextButton(onClick = viewModel::clearStatusNotice) {
                                        Text("OK", color = MixDeckColors.AccentAmber)
                                    }
                                }
                            ) {
                                Text(msg)
                            }
                        }
                    }

                    // Channel FX Bottom Sheet
                    state.editingChannelFx?.let { (chId, initialTab) ->
                        val ch = state.channels[chId.index]
                        val meter = state.telemetry.channels.getOrElse(chId.index) { ChannelMeterData() }
                        ChannelFxSheet(
                            channel = ch,
                            meter = meter,
                            initialTab = initialTab,
                            onDismiss = viewModel::closeChannelFx,
                            onUpdate = { fn -> viewModel.updateChannel(chId, fn) }
                        )
                    }

                    // Pad Editor Bottom Sheet
                    state.editingPadIndex?.let { padIdx ->
                        val pad = state.pads[padIdx]
                        PadEditorSheet(
                            pad = pad,
                            onDismiss = viewModel::closePadEditor,
                            onPickFile = { idx ->
                                pendingPadImportIdx = idx
                                padFilePicker.launch(arrayOf("audio/*"))
                            },
                            onUpdateMeta = { lbl, clr, vol, mode, choke ->
                                viewModel.updatePadMeta(padIdx, lbl, clr, vol, mode, choke)
                            },
                            onClearPad = { viewModel.clearPad(padIdx) }
                        )
                    }

                    // Kit Manager Dialog
                    if (state.showKitManager) {
                        KitManagerDialog(
                            activeKitName = state.activeKitName,
                            savedKits = state.savedKits,
                            onDismiss = { viewModel.setShowKitManager(false) },
                            onSaveKit = viewModel::saveCurrentKit,
                            onLoadKit = viewModel::loadKit,
                            onDeleteKit = viewModel::deleteKit,
                            onRestoreStarter = viewModel::restoreFactoryStarterKit
                        )
                    }
                }
            }
        }
    }

    private fun checkAndRequestPermissions(forcePrompt: Boolean = false) {
        val micGranted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        viewModel.setMicPermissionGranted(micGranted)

        val needed = mutableListOf<String>()
        if (!micGranted) needed.add(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val notifGranted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!notifGranted) needed.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (needed.isNotEmpty() && (forcePrompt || !micGranted)) {
            permissionLauncher.launch(needed.toTypedArray())
        }
    }
}
