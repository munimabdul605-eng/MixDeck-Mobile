package id.mixdeck.app

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import id.mixdeck.app.audio.AppCaptureStateHolder
import id.mixdeck.app.audio.ExternalMusicApp
import id.mixdeck.app.audio.MixerForegroundService
import id.mixdeck.app.model.BufferProfile
import id.mixdeck.app.model.ChannelId
import id.mixdeck.app.model.ChannelMeterData
import id.mixdeck.app.model.ChannelState
import id.mixdeck.app.model.DockTab
import id.mixdeck.app.model.FxTab
import id.mixdeck.app.model.MixerPreset
import id.mixdeck.app.model.MixerUiState
import id.mixdeck.app.model.PadPlayMode
import id.mixdeck.app.ui.components.PersistentBottomDock
import id.mixdeck.app.ui.components.TopConsoleBar
import id.mixdeck.app.ui.screens.AudioRoutingScreen
import id.mixdeck.app.ui.screens.ChannelFxSheet
import id.mixdeck.app.ui.screens.EasyModeScreen
import id.mixdeck.app.ui.screens.KitManagerDialog
import id.mixdeck.app.ui.screens.MeterSuiteScreen
import id.mixdeck.app.ui.screens.MixerPresetSheet
import id.mixdeck.app.ui.screens.MixerScreen
import id.mixdeck.app.ui.screens.PadEditorSheet
import id.mixdeck.app.ui.screens.SamplePadsScreen
import id.mixdeck.app.ui.screens.WebPlayerScreen
import id.mixdeck.app.ui.screens.WebViewHolder
import id.mixdeck.app.ui.theme.MixDeckColors
import id.mixdeck.app.ui.theme.MixDeckTheme
import id.mixdeck.app.update.AppUpdateHelper
import id.mixdeck.app.viewmodel.MixerViewModel
import java.io.File

class MainActivity : ComponentActivity() {

    private val viewModel: MixerViewModel by viewModels()
    private val webViewHolder = WebViewHolder()
    private var pendingPadImportIdx: Int? = null
    private var pendingInstallApkPath: String? = null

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

    private val projectionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            if (!viewModel.uiState.value.telemetry.isRunning) {
                viewModel.startEngine()
            }
            val sr = viewModel.uiState.value.telemetry.sampleRate.coerceAtLeast(48000)
            MixerForegroundService.startProjection(this, result.resultCode, data, sr)
        } else {
            AppCaptureStateHolder.setError("App Capture permission was cancelled.")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        checkAndRequestPermissions()

        setContent {
            val state by viewModel.uiState.collectAsState()
            MixDeckAppContent(
                state = state,
                webViewHolder = webViewHolder,
                enableWebView = true,
                onSelectTab = viewModel::selectTab,
                onToggleEngine = viewModel::toggleEngine,
                onStartEngine = viewModel::startEngine,
                onStopAllPads = viewModel::stopAllPads,
                onUpdateChannel = viewModel::updateChannel,
                onOpenChannelFx = viewModel::openChannelFx,
                onCloseChannelFx = viewModel::closeChannelFx,
                onStartDenoiseLearn = viewModel::startDenoiseLearn,
                onToggleMicMonitor = { viewModel.setMicMonitorEnabled(!state.micMonitorEnabled) },
                onSetMicMonitor = viewModel::setMicMonitorEnabled,
                onToggleAppCapture = { toggleAppCapture(state) },
                onDismissCaptureError = viewModel::clearAppCaptureError,
                onResetClips = viewModel::resetAllClips,
                onPickBgmFile = { bgmFilePicker.launch(arrayOf("audio/*")) },
                onToggleBgmPlay = viewModel::toggleBgmPlay,
                onToggleBgmLoop = viewModel::toggleBgmLoop,
                onSeekBgm = viewModel::seekBgm,
                onSelectPadBank = viewModel::selectPadBank,
                onTogglePadEditMode = viewModel::togglePadEditMode,
                onSetShowKitManager = viewModel::setShowKitManager,
                onSetShowPresetSheet = viewModel::setShowPresetSheet,
                onApplyPreset = viewModel::applyMixerPreset,
                onSavePreset = viewModel::saveCurrentAsPreset,
                onDeletePreset = viewModel::deleteCustomPreset,
                onPadDown = viewModel::triggerPadDown,
                onPadUp = viewModel::releasePadUp,
                onOpenPadEditor = viewModel::openPadEditor,
                onClosePadEditor = viewModel::closePadEditor,
                onPickPadFile = { idx ->
                    pendingPadImportIdx = idx
                    padFilePicker.launch(arrayOf("audio/*"))
                },
                onUpdatePadMeta = viewModel::updatePadMeta,
                onClearPad = viewModel::clearPad,
                onDismissImportError = viewModel::clearImportError,
                onSaveKit = viewModel::saveCurrentKit,
                onLoadKit = viewModel::loadKit,
                onDeleteKit = viewModel::deleteKit,
                onRestoreStarterKit = viewModel::restoreFactoryStarterKit,
                onToggleEasyWebPlayer = viewModel::toggleEasyWebPlayer,
                onTriggerControlKey = viewModel::triggerControlKey,
                onCycleControlKeyColor = viewModel::cycleControlKeyColor,
                onNavigateWeb = viewModel::navigateWeb,
                onToggleWebDesktopMode = viewModel::toggleWebDesktopMode,
                onAddBookmark = viewModel::addBookmark,
                onRemoveBookmark = viewModel::removeBookmark,
                onRequestMicPermission = { checkAndRequestPermissions(forcePrompt = true) },
                onOpenExternalMusicApp = viewModel::openExternalMusicApp,
                onSendMediaKey = viewModel::sendExternalMediaKey,
                onRefreshDevices = viewModel::refreshAudioDevices,
                onSelectInput = viewModel::selectInputDevice,
                onSelectOutput = viewModel::selectOutputDevice,
                onSelectBufferProfile = viewModel::selectBufferProfile,
                onClearStatusNotice = viewModel::clearStatusNotice,
                onCheckAppUpdate = { viewModel.checkAppUpdate(userInitiated = true) },
                onDownloadAppUpdate = viewModel::downloadAppUpdate,
                onInstallAppUpdate = { path -> installDownloadedApk(path) },
                onDismissUpdateError = viewModel::dismissAppUpdateError
            )
        }
    }

    private fun installDownloadedApk(apkPath: String) {
        val apkFile = File(apkPath)
        if (!apkFile.exists()) {
            viewModel.showStatusNotice("File APK update tidak ditemukan. Silakan unduh ulang.")
            return
        }
        if (!AppUpdateHelper.canInstallPackages(this)) {
            pendingInstallApkPath = apkPath
            viewModel.showStatusNotice("Aktifkan izin pasang aplikasi untuk MixDeck, lalu kembali ke aplikasi.")
            startActivity(AppUpdateHelper.buildUnknownSourcesIntent(this))
            return
        }
        pendingInstallApkPath = null
        startActivity(AppUpdateHelper.buildInstallApkIntent(this, apkFile))
    }

    private fun toggleAppCapture(state: MixerUiState) {
        if (state.appCaptureRunning) {
            MixerForegroundService.stopProjection(this)
            return
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            AppCaptureStateHolder.setError("App Capture requires Android 10 or newer. Use the built-in Web tab.")
            return
        }
        if (!state.micPermissionGranted) {
            checkAndRequestPermissions(forcePrompt = true)
            AppCaptureStateHolder.setError("Allow Microphone permission first, then tap CAP again.")
            return
        }
        val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        projectionLauncher.launch(mpm.createScreenCaptureIntent())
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

    override fun onResume() {
        super.onResume()
        viewModel.refreshInstalledMusicApps()
        val pendingPath = pendingInstallApkPath
        if (pendingPath != null && AppUpdateHelper.canInstallPackages(this)) {
            pendingInstallApkPath = null
            val apkFile = File(pendingPath)
            if (apkFile.exists()) {
                startActivity(AppUpdateHelper.buildInstallApkIntent(this, apkFile))
            }
        }
    }

    override fun onDestroy() {
        webViewHolder.destroy()
        super.onDestroy()
    }
}

@Composable
fun MixDeckAppContent(
    state: MixerUiState,
    webViewHolder: WebViewHolder = remember { WebViewHolder() },
    enableWebView: Boolean = true,
    onSelectTab: (DockTab) -> Unit,
    onToggleEngine: () -> Unit,
    onStartEngine: () -> Unit,
    onStopAllPads: () -> Unit,
    onUpdateChannel: (ChannelId, (ChannelState) -> ChannelState) -> Unit,
    onOpenChannelFx: (ChannelId, FxTab) -> Unit,
    onCloseChannelFx: () -> Unit,
    onStartDenoiseLearn: (ChannelId) -> Unit,
    onToggleMicMonitor: () -> Unit,
    onSetMicMonitor: (Boolean) -> Unit,
    onToggleAppCapture: () -> Unit,
    onDismissCaptureError: () -> Unit,
    onResetClips: () -> Unit,
    onPickBgmFile: () -> Unit,
    onToggleBgmPlay: () -> Unit,
    onToggleBgmLoop: () -> Unit,
    onSeekBgm: (Float) -> Unit,
    onSelectPadBank: (Int) -> Unit,
    onTogglePadEditMode: () -> Unit,
    onSetShowKitManager: (Boolean) -> Unit,
    onSetShowPresetSheet: (Boolean) -> Unit,
    onApplyPreset: (MixerPreset) -> Unit,
    onSavePreset: (String) -> Unit,
    onDeletePreset: (String) -> Unit,
    onPadDown: (Int) -> Unit,
    onPadUp: (Int) -> Unit,
    onOpenPadEditor: (Int) -> Unit,
    onClosePadEditor: () -> Unit,
    onPickPadFile: (Int) -> Unit,
    onUpdatePadMeta: (Int, String?, String?, Float?, PadPlayMode?, Int?) -> Unit,
    onClearPad: (Int) -> Unit,
    onDismissImportError: () -> Unit,
    onSaveKit: (String) -> Unit,
    onLoadKit: (String) -> Unit,
    onDeleteKit: (String) -> Unit,
    onRestoreStarterKit: () -> Unit,
    onToggleEasyWebPlayer: () -> Unit,
    onTriggerControlKey: (String) -> Unit,
    onCycleControlKeyColor: (String) -> Unit,
    onNavigateWeb: (String) -> Unit,
    onToggleWebDesktopMode: () -> Unit,
    onAddBookmark: (String, String) -> Unit,
    onRemoveBookmark: (String) -> Unit,
    onOpenExternalMusicApp: (ExternalMusicApp) -> Unit,
    onSendMediaKey: (Int) -> Unit,
    onRequestMicPermission: () -> Unit,
    onRefreshDevices: () -> Unit,
    onSelectInput: (Int) -> Unit,
    onSelectOutput: (Int) -> Unit,
    onSelectBufferProfile: (BufferProfile) -> Unit = {},
    onClearStatusNotice: () -> Unit,
    onCheckAppUpdate: () -> Unit = {},
    onDownloadAppUpdate: () -> Unit = {},
    onInstallAppUpdate: (String) -> Unit = {},
    onDismissUpdateError: () -> Unit = {}
) {
    MixDeckTheme {
        Box(modifier = Modifier.fillMaxSize()) {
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
                        onToggleEngine = onToggleEngine,
                        onStopAll = onStopAllPads,
                        updateState = state.appUpdate,
                        onOpenUpdates = { onSelectTab(DockTab.AUDIO) }
                    )
                }
            },
            bottomBar = {
                PersistentBottomDock(
                    activeTab = state.activeTab,
                    onSelectTab = onSelectTab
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
                        onUpdateChannel = onUpdateChannel,
                        onOpenChannelFx = onOpenChannelFx,
                        onOpenPresets = { onSetShowPresetSheet(true) },
                        onToggleMicMonitor = onToggleMicMonitor,
                        onToggleAppCapture = onToggleAppCapture,
                        onResetClips = onResetClips,
                        onPickBgmFile = onPickBgmFile,
                        onToggleBgmPlay = onToggleBgmPlay,
                        onToggleBgmLoop = onToggleBgmLoop,
                        onSeekBgm = onSeekBgm
                    )
                    DockTab.PADS -> SamplePadsScreen(
                        state = state,
                        onSelectBank = onSelectPadBank,
                        onToggleEditMode = onTogglePadEditMode,
                        onOpenKitManager = { onSetShowKitManager(true) },
                        onStopAll = onStopAllPads,
                        onPadDown = onPadDown,
                        onPadUp = onPadUp,
                        onOpenPadEditor = onOpenPadEditor,
                        onDismissImportError = onDismissImportError
                    )
                    DockTab.EASY -> EasyModeScreen(
                        state = state,
                        webViewHolder = webViewHolder,
                        enableWebView = enableWebView,
                        onUpdateChannel = onUpdateChannel,
                        onOpenChannelFx = onOpenChannelFx,
                        onToggleMicMonitor = onToggleMicMonitor,
                        onToggleAppCapture = onToggleAppCapture,
                        onToggleEasyWebPlayer = onToggleEasyWebPlayer,
                        onNavigateWeb = onNavigateWeb,
                        onTriggerControlKey = onTriggerControlKey,
                        onCycleControlKeyColor = onCycleControlKeyColor,
                        onPickBgmFile = onPickBgmFile,
                        onToggleBgmPlay = onToggleBgmPlay,
                        onPadDown = onPadDown,
                        onPadUp = onPadUp,
                        onResetClips = onResetClips
                    )
                    DockTab.WEB -> WebPlayerScreen(
                        state = state,
                        webViewHolder = webViewHolder,
                        enableWebView = enableWebView,
                        onNavigate = onNavigateWeb,
                        onToggleDesktopMode = onToggleWebDesktopMode,
                        onAddBookmark = onAddBookmark,
                        onRemoveBookmark = onRemoveBookmark,
                        onToggleAppCapture = onToggleAppCapture,
                        onDismissCaptureError = onDismissCaptureError,
                        onOpenExternalMusicApp = onOpenExternalMusicApp,
                        onSendMediaKey = onSendMediaKey
                    )
                    DockTab.METER -> MeterSuiteScreen(
                        state = state,
                        onResetClips = onResetClips,
                        onStartEngine = onStartEngine
                    )
                    DockTab.AUDIO -> AudioRoutingScreen(
                        state = state,
                        onRequestMicPermission = onRequestMicPermission,
                        onToggleEngine = onToggleEngine,
                        onToggleMicMonitor = onSetMicMonitor,
                        onToggleAppCapture = onToggleAppCapture,
                        onDismissCaptureError = onDismissCaptureError,
                        onOpenExternalMusicApp = onOpenExternalMusicApp,
                        onSendMediaKey = onSendMediaKey,
                        onRefreshDevices = onRefreshDevices,
                        onSelectInput = onSelectInput,
                        onSelectOutput = onSelectOutput,
                        onSelectBufferProfile = onSelectBufferProfile,
                        onOpenKitManager = { onSetShowKitManager(true) },
                        onOpenPresets = { onSetShowPresetSheet(true) },
                        onCheckAppUpdate = onCheckAppUpdate,
                        onDownloadAppUpdate = onDownloadAppUpdate,
                        onInstallAppUpdate = onInstallAppUpdate,
                        onDismissUpdateError = onDismissUpdateError
                    )
                }

                val bannerNotice = state.statusNotice
                    ?: if (state.activeTab != DockTab.WEB && state.activeTab != DockTab.AUDIO) state.appCaptureError else null
                bannerNotice?.let { msg ->
                    Snackbar(
                        modifier = Modifier.padding(12.dp),
                        containerColor = MixDeckColors.StripSurface,
                        contentColor = MixDeckColors.TextPrimary,
                        action = {
                            TextButton(
                                onClick = {
                                    onClearStatusNotice()
                                    if (state.statusNotice == null) onDismissCaptureError()
                                }
                            ) {
                                Text("OK", color = MixDeckColors.AccentAmber)
                            }
                        }
                    ) {
                        Text(msg)
                    }
                }
            }
            }

            state.editingChannelFx?.let { (chId, initialTab) ->
                val ch = state.channels[chId.index]
                val meter = state.telemetry.channels.getOrElse(chId.index) { ChannelMeterData() }
                ChannelFxSheet(
                    channel = ch,
                    meter = meter,
                    initialTab = initialTab,
                    onOpenPresets = {
                        onCloseChannelFx()
                        onSetShowPresetSheet(true)
                    },
                    onDismiss = onCloseChannelFx,
                    onStartDenoiseLearn = { onStartDenoiseLearn(chId) },
                    onUpdate = { fn -> onUpdateChannel(chId, fn) }
                )
            }

            state.editingPadIndex?.let { padIdx ->
                val pad = state.pads[padIdx]
                PadEditorSheet(
                    pad = pad,
                    onDismiss = onClosePadEditor,
                    onPickFile = onPickPadFile,
                    onUpdateMeta = { lbl, clr, vol, mode, choke ->
                        onUpdatePadMeta(padIdx, lbl, clr, vol, mode, choke)
                    },
                    onClearPad = { onClearPad(padIdx) }
                )
            }

            if (state.showPresetSheet) {
                MixerPresetSheet(
                    activePresetName = state.activePresetName,
                    customPresets = state.customPresets,
                    onDismiss = { onSetShowPresetSheet(false) },
                    onApplyPreset = onApplyPreset,
                    onSavePreset = onSavePreset,
                    onDeletePreset = onDeletePreset
                )
            }

            if (state.showKitManager) {
                KitManagerDialog(
                    activeKitName = state.activeKitName,
                    savedKits = state.savedKits,
                    onDismiss = { onSetShowKitManager(false) },
                    onSaveKit = onSaveKit,
                    onLoadKit = onLoadKit,
                    onDeleteKit = onDeleteKit,
                    onRestoreStarter = onRestoreStarterKit
                )
            }
        }
    }
}
