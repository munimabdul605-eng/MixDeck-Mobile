package id.mixdeck.app.viewmodel

import android.app.Application
import android.media.AudioDeviceCallback
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import id.mixdeck.app.BuildConfig
import id.mixdeck.app.audio.AppCaptureStateHolder
import id.mixdeck.app.audio.AudioDecoder
import id.mixdeck.app.audio.AudioDeviceHelper
import id.mixdeck.app.audio.AudioEngineGateway
import id.mixdeck.app.audio.DecodeResult
import id.mixdeck.app.audio.ExternalMusicApp
import id.mixdeck.app.audio.ExternalPlayerBridge
import id.mixdeck.app.audio.MixerForegroundService
import id.mixdeck.app.audio.NativeAudioEngineGateway
import id.mixdeck.app.data.KitRepository
import id.mixdeck.app.data.KitSnapshot
import id.mixdeck.app.model.BufferProfile
import id.mixdeck.app.model.ChannelId
import id.mixdeck.app.model.ChannelMeterData
import id.mixdeck.app.model.ChannelState
import id.mixdeck.app.model.DockTab
import id.mixdeck.app.model.EngineTelemetry
import id.mixdeck.app.model.FxTab
import id.mixdeck.app.model.ImportStatus
import id.mixdeck.app.model.MixerPreset
import id.mixdeck.app.model.MixerUiState
import id.mixdeck.app.model.PadColorPreset
import id.mixdeck.app.model.PadPlayMode
import id.mixdeck.app.model.PadState
import id.mixdeck.app.model.UpdateStatus
import id.mixdeck.app.model.UpdateState
import id.mixdeck.app.model.WebBookmark
import id.mixdeck.app.model.defaultBookmarks
import id.mixdeck.app.model.defaultChannels
import id.mixdeck.app.model.defaultControlKeys
import id.mixdeck.app.model.defaultPads
import id.mixdeck.app.update.AppReleaseInfo
import id.mixdeck.app.update.AppUpdateClient
import id.mixdeck.app.update.AppUpdateHelper
import id.mixdeck.app.update.GitHubAppUpdateClient
import id.mixdeck.app.update.UpdateCheckResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class MixerViewModel internal constructor(
    app: Application,
    private val engine: AudioEngineGateway,
    autoInit: Boolean,
    private val updateClient: AppUpdateClient = GitHubAppUpdateClient()
) : AndroidViewModel(app) {

    constructor(app: Application) : this(app, NativeAudioEngineGateway, true, GitHubAppUpdateClient())

    private val repo = KitRepository(app.filesDir)
    private val _uiState = MutableStateFlow(MixerUiState())
    val uiState: StateFlow<MixerUiState> = _uiState.asStateFlow()

    private var telemetryJob: Job? = null
    private var updateJob: Job? = null
    private var persistJob: Job? = null
    private var deviceCallback: AudioDeviceCallback? = null
    private val telemetryBuffer = FloatArray(70)

    init {
        observeAppCaptureState()
        if (autoInit) {
            restoreSessionAndDevices()
        }
    }

    private fun observeAppCaptureState() {
        viewModelScope.launch {
            AppCaptureStateHolder.state.collect { cap ->
                _uiState.update {
                    it.copy(
                        appCaptureRunning = cap.isCapturing,
                        appCaptureError = cap.errorMessage
                    )
                }
            }
        }
    }

    private fun restoreSessionAndDevices() {
        val ctx = getApplication<Application>()
        val saved = repo.loadLastSession()
        val kits = repo.listKits()
        val presets = repo.listMixerPresets()
        _uiState.update { state ->
            state.copy(
                channels = saved?.channels ?: defaultChannels(),
                pads = saved?.pads ?: defaultPads(),
                controlKeys = saved?.controlKeys ?: defaultControlKeys(),
                bookmarks = saved?.bookmarks ?: defaultBookmarks(),
                activeKitName = saved?.kitName ?: "Starter Kit",
                activePresetName = saved?.activePresetName ?: "Default",
                bufferProfile = saved?.bufferProfile ?: BufferProfile.AUTO,
                savedKits = kits,
                customPresets = presets
            )
        }
        val (nativeSr, nativeBurst) = AudioDeviceHelper.readNativeAudioProperties(ctx)
        engine.setDefaultAudioValues(nativeSr, nativeBurst)
        refreshAudioDevices()
        refreshInstalledMusicApps()
        deviceCallback = AudioDeviceHelper.registerCallback(ctx) { refreshAudioDevices() }
        syncAllToNative()
        reloadPersistedPadSamples()
        checkAppUpdate(userInitiated = false)
    }

    fun refreshAudioDevices() {
        val ctx = getApplication<Application>()
        val selectedOut = _uiState.value.selectedOutputDeviceId
        _uiState.update {
            it.copy(
                inputDevices = AudioDeviceHelper.listInputDevices(ctx),
                outputDevices = AudioDeviceHelper.listOutputDevices(ctx)
            )
        }
        engine.setOutputBluetoothMode(AudioDeviceHelper.isBluetoothOutputActive(ctx, selectedOut))
    }

    fun refreshInstalledMusicApps() {
        val ctx = getApplication<Application>()
        _uiState.update {
            it.copy(installedMusicAppIds = ExternalPlayerBridge.detectInstalledAppIds(ctx))
        }
    }

    fun setMicPermissionGranted(granted: Boolean) {
        engine.setMicPermissionGranted(granted)
        _uiState.update { it.copy(micPermissionGranted = granted) }
    }

    fun toggleEngine() {
        if (_uiState.value.telemetry.isRunning) {
            stopEngine()
        } else {
            startEngine()
        }
    }

    fun startEngine() {
        val ctx = getApplication<Application>()
        val (nativeSr, nativeBurst) = AudioDeviceHelper.readNativeAudioProperties(ctx)
        engine.setDefaultAudioValues(nativeSr, nativeBurst)
        syncAllToNative()
        val started = engine.startEngine()
        if (started) {
            MixerForegroundService.start(ctx)
            startTelemetryLoop()
            _uiState.update {
                it.copy(
                    telemetry = it.telemetry.copy(isRunning = true),
                    statusNotice = null
                )
            }
        } else {
            _uiState.update {
                it.copy(statusNotice = "Could not open Android audio stream. Check audio device.")
            }
        }
    }

    fun stopEngine() {
        val ctx = getApplication<Application>()
        engine.stopEngine()
        MixerForegroundService.stop(ctx)
        AppCaptureStateHolder.setCapturing(false)
        telemetryJob?.cancel()
        _uiState.update {
            it.copy(
                telemetry = EngineTelemetry(isRunning = false),
                bgm = it.bgm.copy(isPlaying = false)
            )
        }
    }

    private fun ensureEngineRunning() {
        if (!engine.isRunning()) {
            startEngine()
        }
    }

    private fun startTelemetryLoop() {
        telemetryJob?.cancel()
        telemetryJob = viewModelScope.launch {
            while (isActive) {
                engine.getTelemetry(telemetryBuffer)
                val mask = engine.getActivePadsMask()
                val channels = List(ChannelId.entries.size) { idx ->
                    val base = idx * 9
                    ChannelMeterData(
                        peakL = telemetryBuffer[base + 0],
                        peakR = telemetryBuffer[base + 1],
                        rmsL = telemetryBuffer[base + 2],
                        rmsR = telemetryBuffer[base + 3],
                        holdL = telemetryBuffer[base + 4],
                        holdR = telemetryBuffer[base + 5],
                        clipped = telemetryBuffer[base + 6] > 0.5f,
                        compGrDb = telemetryBuffer[base + 7],
                        denoiseLearnProgress = telemetryBuffer[base + 8]
                    )
                }
                val running = telemetryBuffer[54] > 0.5f
                val sr = telemetryBuffer[55].toInt().coerceAtLeast(8000)
                val burst = telemetryBuffer[56].toInt().coerceAtLeast(32)
                val latMs = telemetryBuffer[57]
                val xruns = telemetryBuffer[58].toInt()
                val bgmPos = telemetryBuffer[59]
                val bgmDur = telemetryBuffer[60]
                val bgmPlaying = telemetryBuffer[61] > 0.5f
                val capActive = telemetryBuffer[62] > 0.5f
                val bufFrames = telemetryBuffer[63].toInt().coerceAtLeast(0)
                val bufCap = telemetryBuffer[64].toInt().coerceAtLeast(0)
                val inLatMs = telemetryBuffer[65].coerceAtLeast(0f)
                val apiCode = telemetryBuffer[66].toInt()
                val perfCode = telemetryBuffer[67].toInt()
                val sharingCode = telemetryBuffer[68].toInt()
                val inBufFrames = telemetryBuffer[69].toInt().coerceAtLeast(0)

                _uiState.update { st ->
                    st.copy(
                        telemetry = EngineTelemetry(
                            isRunning = running,
                            sampleRate = sr,
                            framesPerBurst = burst,
                            estimatedLatencyMs = latMs,
                            xrunCount = xruns,
                            channels = if (running) channels else List(ChannelId.entries.size) { ChannelMeterData() },
                            activePadsMask = if (running) mask else 0L,
                            appCaptureActive = capActive,
                            bufferSizeFrames = bufFrames,
                            bufferCapacityFrames = bufCap,
                            inputLatencyMs = inLatMs,
                            inputBufferFrames = inBufFrames,
                            audioApiCode = apiCode,
                            performanceModeCode = perfCode,
                            sharingModeCode = sharingCode
                        ),
                        bgm = st.bgm.copy(
                            positionSec = bgmPos,
                            durationSec = if (bgmDur > 0f) bgmDur else st.bgm.durationSec,
                            isPlaying = running && bgmPlaying
                        )
                    )
                }
                if (!running) {
                    break
                }
                delay(33L)
            }
        }
    }

    fun selectTab(tab: DockTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun selectPadBank(bank: Int) {
        _uiState.update { it.copy(selectedPadBank = bank.coerceIn(0, 3)) }
    }

    fun togglePadEditMode() {
        _uiState.update { it.copy(padEditMode = !it.padEditMode) }
    }

    fun openChannelFx(channelId: ChannelId, fxTab: FxTab = FxTab.INPUT) {
        _uiState.update { it.copy(editingChannelFx = channelId to fxTab) }
    }

    fun closeChannelFx() {
        _uiState.update { it.copy(editingChannelFx = null) }
    }

    fun openPadEditor(padIndex: Int) {
        _uiState.update { it.copy(editingPadIndex = padIndex) }
    }

    fun closePadEditor() {
        _uiState.update { it.copy(editingPadIndex = null) }
    }

    fun setShowKitManager(show: Boolean) {
        _uiState.update { it.copy(showKitManager = show, savedKits = repo.listKits()) }
    }

    fun setShowPresetSheet(show: Boolean) {
        _uiState.update { it.copy(showPresetSheet = show, customPresets = repo.listMixerPresets()) }
    }

    fun applyMixerPreset(preset: MixerPreset) {
        val mapped = preset.channels.associateBy { it.id }
        val normalized = ChannelId.entries.map { id ->
            mapped[id] ?: ChannelState(id)
        }
        _uiState.update { st ->
            st.copy(
                channels = normalized,
                activePresetName = preset.name,
                showPresetSheet = false,
                bgm = st.bgm.copy(ducked = false),
                statusNotice = "Preset aktif: ${preset.name}"
            )
        }
        syncAllToNative()
        persistCurrentSession()
    }

    fun saveCurrentAsPreset(name: String) {
        val st = _uiState.value
        val mic = st.channels[ChannelId.MIC.index]
        val fx = st.channels[ChannelId.FX_BUS.index]
        val summary = buildString {
            append("MIC ")
            if (mic.denoiseEnabled) append("Denoise ")
            if (mic.compEnabled) append("Comp ")
            if (fx.reverbEnabled || mic.reverbEnabled) append("Reverb ")
            if (fx.delayEnabled || mic.delayEnabled) append("Delay")
            if (length <= 4) append("Custom Mix")
        }.trim()
        val saved = repo.saveMixerPreset(name, summary, st.channels)
        _uiState.update {
            it.copy(
                activePresetName = saved.name,
                customPresets = repo.listMixerPresets(),
                statusNotice = "Preset disimpan: ${saved.name}"
            )
        }
        persistCurrentSession()
    }

    fun deleteCustomPreset(fileName: String) {
        repo.deleteMixerPreset(fileName)
        _uiState.update {
            it.copy(customPresets = repo.listMixerPresets())
        }
    }

    fun clearStatusNotice() {
        _uiState.update { it.copy(statusNotice = null) }
    }

    fun clearImportError() {
        _uiState.update { it.copy(importStatus = ImportStatus.Idle) }
    }

    fun clearAppCaptureError() {
        AppCaptureStateHolder.clearError()
    }

    fun setMicMonitorEnabled(enabled: Boolean) {
        engine.setMicMonitorEnabled(enabled)
        _uiState.update { it.copy(micMonitorEnabled = enabled) }
    }

    fun selectInputDevice(deviceId: Int) {
        engine.setInputDevice(deviceId)
        _uiState.update { it.copy(selectedInputDeviceId = deviceId) }
    }

    fun selectOutputDevice(deviceId: Int) {
        val ctx = getApplication<Application>()
        engine.setOutputRoute(deviceId, AudioDeviceHelper.isBluetoothOutputActive(ctx, deviceId))
        _uiState.update { it.copy(selectedOutputDeviceId = deviceId) }
    }

    fun selectBufferProfile(profile: BufferProfile) {
        _uiState.update { it.copy(bufferProfile = profile) }
        engine.setBufferProfile(profile.code)
        persistCurrentSession(immediate = true)
    }

    fun resetAllClips() {
        engine.resetClips()
    }

    fun startDenoiseLearn(channelId: ChannelId) {
        ensureEngineRunning()
        engine.startChannelDenoiseLearn(channelId.index)
    }

    fun navigateWeb(rawInput: String) {
        val normalized = ExternalPlayerBridge.resolveSearchOrUrl(rawInput, _uiState.value.webUrl)
        if (normalized.isEmpty()) return
        _uiState.update { it.copy(webUrl = normalized, webNavSeq = it.webNavSeq + 1L) }
    }

    fun openExternalMusicApp(app: ExternalMusicApp) {
        val ctx = getApplication<Application>()
        val launched = ExternalPlayerBridge.launchInstalledApp(ctx, app)
        if (launched) {
            val msg = if (_uiState.value.appCaptureRunning) {
                "Opened ${app.label}. Audio is routing into Mixer APP channel."
            } else {
                "Opened ${app.label}. Enable CAP to route its audio into Mixer APP channel."
            }
            _uiState.update { it.copy(statusNotice = msg) }
        } else {
            val fallbackLabel = if (app == ExternalMusicApp.YOUTUBE) "YouTube" else "YT Music"
            _uiState.update { st ->
                st.copy(
                    activeTab = DockTab.WEB,
                    webUrl = app.webFallbackUrl,
                    webNavSeq = st.webNavSeq + 1L,
                    statusNotice = "${app.label} app not installed. Opened built-in $fallbackLabel Web player."
                )
            }
        }
    }

    fun sendExternalMediaKey(keyCode: Int) {
        ExternalPlayerBridge.sendMediaKey(getApplication(), keyCode)
    }

    fun toggleWebDesktopMode() {
        _uiState.update { it.copy(webDesktopMode = !it.webDesktopMode) }
    }

    fun toggleEasyWebPlayer() {
        _uiState.update { it.copy(easyShowWebPlayer = !it.easyShowWebPlayer) }
    }

    fun addBookmark(title: String, url: String) {
        val cleanUrl = url.trim()
        if (cleanUrl.isEmpty()) return
        val cleanTitle = title.trim().ifEmpty {
            Uri.parse(cleanUrl).host?.removePrefix("www.")?.removePrefix("m.") ?: "Bookmark"
        }
        _uiState.update { st ->
            if (st.bookmarks.any { it.url == cleanUrl }) st
            else st.copy(bookmarks = st.bookmarks + WebBookmark(cleanTitle, cleanUrl))
        }
        persistCurrentSession()
    }

    fun removeBookmark(url: String) {
        _uiState.update { st ->
            st.copy(bookmarks = st.bookmarks.filterNot { it.url == url })
        }
        persistCurrentSession()
    }

    fun updateChannel(channelId: ChannelId, transform: (ChannelState) -> ChannelState) {
        updateChannelInternal(channelId, clearDuckOnManualFader = true, transform = transform)
    }

    private fun updateChannelInternal(
        channelId: ChannelId,
        clearDuckOnManualFader: Boolean,
        transform: (ChannelState) -> ChannelState
    ) {
        var previous: ChannelState? = null
        var updated: ChannelState? = null
        _uiState.update { st ->
            val oldCh = st.channels.getOrNull(channelId.index)
            previous = oldCh
            val oldFader = oldCh?.faderDb ?: 0f
            val list = st.channels.map { ch ->
                if (ch.id == channelId) {
                    transform(ch).also { updated = it }
                } else ch
            }
            val newFader = updated?.faderDb ?: oldFader
            val clearDuck = clearDuckOnManualFader &&
                channelId == ChannelId.BGM &&
                st.bgm.ducked &&
                kotlin.math.abs(newFader - oldFader) > 0.05f
            st.copy(
                channels = list,
                bgm = if (clearDuck) st.bgm.copy(ducked = false) else st.bgm
            )
        }
        updated?.let {
            pushChannelDiffToNative(previous, it)
            persistCurrentSession(immediate = false)
        }
    }

    fun triggerPadDown(padIndex: Int) {
        val pad = _uiState.value.pads.getOrNull(padIndex) ?: return
        if (_uiState.value.padEditMode) {
            openPadEditor(padIndex)
            return
        }
        if (!pad.hasAudio) {
            openPadEditor(padIndex)
            return
        }
        ensureEngineRunning()
        engine.triggerPad(padIndex)
    }

    fun releasePadUp(padIndex: Int) {
        val pad = _uiState.value.pads.getOrNull(padIndex) ?: return
        if (pad.mode == PadPlayMode.HOLD && !_uiState.value.padEditMode) {
            engine.releasePad(padIndex)
        }
    }

    fun stopAllPads() {
        engine.stopAllPads()
    }

    fun updatePadMeta(
        padIndex: Int,
        label: String? = null,
        colorId: String? = null,
        volume: Float? = null,
        mode: PadPlayMode? = null,
        chokeGroup: Int? = null
    ) {
        var updatedPad: PadState? = null
        _uiState.update { st ->
            val next = st.pads.map { p ->
                if (p.index == padIndex) {
                    p.copy(
                        label = label ?: p.label,
                        colorId = colorId ?: p.colorId,
                        volume = (volume ?: p.volume).coerceIn(0f, 1.5f),
                        mode = mode ?: p.mode,
                        chokeGroup = (chokeGroup ?: p.chokeGroup).coerceIn(0, 4)
                    ).also { updatedPad = it }
                } else p
            }
            st.copy(pads = next)
        }
        updatedPad?.let {
            engine.setPadParams(it.index, it.volume, it.mode.code, it.chokeGroup)
            persistCurrentSession()
        }
    }

    fun clearPad(padIndex: Int) {
        val oldFile = _uiState.value.pads.getOrNull(padIndex)?.localFileName
        if (!oldFile.isNullOrBlank()) {
            runCatching { File(repo.samplesDir, oldFile).delete() }
        }
        engine.clearPad(padIndex)
        _uiState.update { st ->
            st.copy(
                pads = st.pads.map {
                    if (it.index == padIndex) PadState(index = padIndex) else it
                }
            )
        }
        persistCurrentSession()
    }

    fun importPadAudio(padIndex: Int, uri: Uri) {
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            val name = withContext(Dispatchers.IO) { AudioDecoder.resolveDisplayName(ctx, uri) }
            _uiState.update { it.copy(importStatus = ImportStatus.Loading("Decoding $name...")) }

            val fileName = "pad_${padIndex}_${System.currentTimeMillis()}.aud"
            val destFile = File(repo.samplesDir, fileName)
            val sr = _uiState.value.telemetry.sampleRate.coerceAtLeast(44100)

            val result = withContext(Dispatchers.IO) {
                if (!AudioDecoder.copyUriToInternalFile(ctx, uri, destFile)) {
                    DecodeResult.Error("Cannot read selected audio file.")
                } else {
                    AudioDecoder.decodeFile(destFile, sr, maxSeconds = 30, displayName = name)
                }
            }

            when (result) {
                is DecodeResult.Success -> {
                    val prevFile = _uiState.value.pads.getOrNull(padIndex)?.localFileName
                    if (!prevFile.isNullOrBlank() && prevFile != fileName) {
                        runCatching { File(repo.samplesDir, prevFile).delete() }
                    }
                    engine.loadPadPcm(padIndex, result.interleavedStereo)
                    val current = _uiState.value.pads.getOrNull(padIndex) ?: PadState(padIndex)
                    val nextPad = current.copy(
                        label = current.label.ifBlank { result.displayName.take(16) },
                        hasAudio = true,
                        isBuiltInStarter = false,
                        localFileName = fileName,
                        durationSec = result.durationSec
                    )
                    engine.setPadParams(padIndex, nextPad.volume, nextPad.mode.code, nextPad.chokeGroup)
                    _uiState.update { st ->
                        st.copy(
                            pads = st.pads.map { if (it.index == padIndex) nextPad else it },
                            importStatus = ImportStatus.Idle
                        )
                    }
                    persistCurrentSession()
                }
                is DecodeResult.Error -> {
                    runCatching { destFile.delete() }
                    _uiState.update { it.copy(importStatus = ImportStatus.Error(result.message)) }
                }
            }
        }
    }

    fun importBgmAudio(uri: Uri) {
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            val name = withContext(Dispatchers.IO) { AudioDecoder.resolveDisplayName(ctx, uri) }
            _uiState.update { it.copy(importStatus = ImportStatus.Loading("Loading BGM $name...")) }

            val fileName = "bgm_track_${System.currentTimeMillis()}.aud"
            val destFile = File(repo.samplesDir, fileName)
            val sr = _uiState.value.telemetry.sampleRate.coerceAtLeast(44100)

            val result = withContext(Dispatchers.IO) {
                if (!AudioDecoder.copyUriToInternalFile(ctx, uri, destFile)) {
                    DecodeResult.Error("Cannot read selected BGM file.")
                } else {
                    AudioDecoder.decodeFile(destFile, sr, maxSeconds = 180, displayName = name)
                }
            }

            when (result) {
                is DecodeResult.Success -> {
                    val prevFile = _uiState.value.bgm.localFileName
                    if (!prevFile.isNullOrBlank() && prevFile != fileName) {
                        runCatching { File(repo.samplesDir, prevFile).delete() }
                    }
                    engine.loadBgmPcm(result.interleavedStereo)
                    _uiState.update { st ->
                        st.copy(
                            bgm = st.bgm.copy(
                                trackName = result.displayName,
                                localFileName = fileName,
                                hasTrack = true,
                                isPlaying = false,
                                positionSec = 0f,
                                durationSec = result.durationSec
                            ),
                            importStatus = ImportStatus.Idle
                        )
                    }
                }
                is DecodeResult.Error -> {
                    runCatching { destFile.delete() }
                    _uiState.update { it.copy(importStatus = ImportStatus.Error(result.message)) }
                }
            }
        }
    }

    fun toggleBgmPlay() {
        val bgm = _uiState.value.bgm
        if (!bgm.hasTrack) return
        ensureEngineRunning()
        val next = !bgm.isPlaying
        engine.setBgmPlaying(next)
        _uiState.update { it.copy(bgm = it.bgm.copy(isPlaying = next)) }
    }

    fun toggleBgmLoop() {
        val next = !_uiState.value.bgm.isLooping
        engine.setBgmLoop(next)
        _uiState.update { it.copy(bgm = it.bgm.copy(isLooping = next)) }
    }

    fun seekBgm(norm: Float) {
        val clamped = norm.coerceIn(0f, 1f)
        engine.seekBgm(clamped)
        _uiState.update { st ->
            st.copy(bgm = st.bgm.copy(positionSec = clamped * st.bgm.durationSec))
        }
    }

    fun triggerControlKey(keyId: String) {
        when (keyId) {
            "mic_reverb" -> {
                val mic = _uiState.value.channels[ChannelId.MIC.index]
                updateChannelInternal(ChannelId.MIC, clearDuckOnManualFader = false) {
                    it.copy(reverbEnabled = !mic.reverbEnabled)
                }
            }
            "mic_gate" -> {
                val mic = _uiState.value.channels[ChannelId.MIC.index]
                updateChannelInternal(ChannelId.MIC, clearDuckOnManualFader = false) {
                    it.copy(gateEnabled = !mic.gateEnabled)
                }
            }
            "duck_bgm" -> {
                val bgm = _uiState.value.bgm
                val chBgm = _uiState.value.channels[ChannelId.BGM.index]
                if (!bgm.ducked) {
                    val pre = chBgm.faderDb
                    _uiState.update { it.copy(bgm = it.bgm.copy(ducked = true, preDuckFaderDb = pre)) }
                    updateChannelInternal(ChannelId.BGM, clearDuckOnManualFader = false) {
                        it.copy(faderDb = (pre - 12f).coerceAtLeast(-60f))
                    }
                } else {
                    val restore = bgm.preDuckFaderDb
                    _uiState.update { it.copy(bgm = it.bgm.copy(ducked = false)) }
                    updateChannelInternal(ChannelId.BGM, clearDuckOnManualFader = false) {
                        it.copy(faderDb = restore)
                    }
                }
            }
            "mute_mic" -> {
                val mic = _uiState.value.channels[ChannelId.MIC.index]
                updateChannelInternal(ChannelId.MIC, clearDuckOnManualFader = false) {
                    it.copy(mute = !mic.mute)
                }
            }
        }
    }

    fun cycleControlKeyColor(keyId: String) {
        val presets = PadColorPreset.entries
        _uiState.update { st ->
            val next = st.controlKeys.map { k ->
                if (k.id == keyId) {
                    val idx = presets.indexOfFirst { it.id == k.colorId }
                    val nextColor = presets[(idx + 1) % presets.size].id
                    k.copy(colorId = nextColor)
                } else k
            }
            st.copy(controlKeys = next)
        }
        persistCurrentSession()
    }

    fun saveCurrentKit(name: String) {
        val st = _uiState.value
        val snapshot = KitSnapshot(name, st.channels, st.pads, st.controlKeys, st.bookmarks, st.activePresetName)
        repo.saveKit(name, snapshot)
        _uiState.update {
            it.copy(
                activeKitName = name.trim().ifEmpty { "Custom Kit" },
                savedKits = repo.listKits()
            )
        }
    }

    fun loadKit(fileName: String) {
        val snap = repo.loadKit(fileName) ?: return
        _uiState.update {
            it.copy(
                channels = snap.channels,
                pads = snap.pads,
                controlKeys = snap.controlKeys,
                bookmarks = snap.bookmarks,
                activeKitName = snap.kitName,
                showKitManager = false
            )
        }
        syncAllToNative()
        reloadPersistedPadSamples()
        persistCurrentSession()
    }

    fun deleteKit(fileName: String) {
        repo.deleteKit(fileName)
        _uiState.update { it.copy(savedKits = repo.listKits()) }
    }

    fun restoreFactoryStarterKit() {
        engine.restoreStarterKit()
        _uiState.update {
            it.copy(
                channels = defaultChannels(),
                pads = defaultPads(),
                controlKeys = defaultControlKeys(),
                bookmarks = defaultBookmarks(),
                activeKitName = "Starter Kit",
                activePresetName = "Default",
                showKitManager = false
            )
        }
        syncAllToNative()
        persistCurrentSession()
    }

    private fun reloadPersistedPadSamples() {
        val pads = _uiState.value.pads
        val sr = _uiState.value.telemetry.sampleRate.coerceAtLeast(48000)
        viewModelScope.launch(Dispatchers.IO) {
            pads.forEach { p ->
                val fileName = p.localFileName
                if (p.hasAudio && !p.isBuiltInStarter && !fileName.isNullOrBlank()) {
                    val file = File(repo.samplesDir, fileName)
                    if (file.exists()) {
                        val res = AudioDecoder.decodeFile(file, sr, 30, p.label)
                        if (res is DecodeResult.Success) {
                            engine.loadPadPcm(p.index, res.interleavedStereo)
                        }
                    }
                }
                engine.setPadParams(p.index, p.volume, p.mode.code, p.chokeGroup)
            }
        }
    }

    private fun syncAllToNative() {
        val ctx = getApplication<Application>()
        _uiState.value.channels.forEach { pushChannelDiffToNative(null, it) }
        _uiState.value.pads.forEach {
            engine.setPadParams(it.index, it.volume, it.mode.code, it.chokeGroup)
        }
        engine.setMicMonitorEnabled(_uiState.value.micMonitorEnabled)
        engine.setBufferProfile(_uiState.value.bufferProfile.code)
        engine.setOutputBluetoothMode(
            AudioDeviceHelper.isBluetoothOutputActive(ctx, _uiState.value.selectedOutputDeviceId)
        )
    }

    private fun pushChannelDiffToNative(prev: ChannelState?, ch: ChannelState) {
        val i = ch.id.index
        if (prev == null || prev.gainDb != ch.gainDb) engine.setChannelGain(i, ch.gainDb)
        if (prev == null || prev.faderDb != ch.faderDb) engine.setChannelFader(i, ch.faderDb)
        if (prev == null || prev.pan != ch.pan) engine.setChannelPan(i, ch.pan)
        if (prev == null || prev.mute != ch.mute) engine.setChannelMute(i, ch.mute)
        if (prev == null || prev.solo != ch.solo) engine.setChannelSolo(i, ch.solo)
        if (prev == null || prev.phaseInvert != ch.phaseInvert) engine.setChannelPhase(i, ch.phaseInvert)
        if (prev == null || prev.sendLevel != ch.sendLevel || prev.sendPreFader != ch.sendPreFader || prev.sendMute != ch.sendMute) {
            engine.setChannelSend(i, ch.sendLevel, ch.sendPreFader, ch.sendMute)
        }
        if (prev == null || prev.hpfEnabled != ch.hpfEnabled || prev.hpfFreqHz != ch.hpfFreqHz ||
            prev.lpfEnabled != ch.lpfEnabled || prev.lpfFreqHz != ch.lpfFreqHz
        ) {
            engine.setChannelFilter(i, ch.hpfEnabled, ch.hpfFreqHz, ch.lpfEnabled, ch.lpfFreqHz)
        }
        if (prev == null || prev.eqEnabled != ch.eqEnabled || prev.eqLowDb != ch.eqLowDb ||
            prev.eqMidDb != ch.eqMidDb || prev.eqHighDb != ch.eqHighDb
        ) {
            engine.setChannelEq(i, ch.eqEnabled, ch.eqLowDb, ch.eqMidDb, ch.eqHighDb)
        }
        if (prev == null || prev.denoiseEnabled != ch.denoiseEnabled ||
            prev.denoiseAmount != ch.denoiseAmount || prev.denoiseRangeDb != ch.denoiseRangeDb
        ) {
            engine.setChannelDenoise(i, ch.denoiseEnabled, ch.denoiseAmount, ch.denoiseRangeDb)
        }
        if (prev == null || prev.gateEnabled != ch.gateEnabled || prev.gateThresholdDb != ch.gateThresholdDb) {
            engine.setChannelGate(i, ch.gateEnabled, ch.gateThresholdDb)
        }
        if (prev == null || prev.compEnabled != ch.compEnabled || prev.compThresholdDb != ch.compThresholdDb ||
            prev.compRatio != ch.compRatio || prev.compMakeupDb != ch.compMakeupDb
        ) {
            engine.setChannelCompressor(i, ch.compEnabled, ch.compThresholdDb, ch.compRatio, ch.compMakeupDb)
        }
        if (prev == null || prev.reverbEnabled != ch.reverbEnabled || prev.reverbType != ch.reverbType ||
            prev.reverbRoom != ch.reverbRoom || prev.reverbDamp != ch.reverbDamp || prev.reverbWet != ch.reverbWet
        ) {
            engine.setChannelReverb(i, ch.reverbEnabled, ch.reverbType.code, ch.reverbRoom, ch.reverbDamp, ch.reverbWet)
        }
        if (prev == null || prev.delayEnabled != ch.delayEnabled || prev.delayTimeMs != ch.delayTimeMs ||
            prev.delayFeedback != ch.delayFeedback || prev.delayPingPong != ch.delayPingPong || prev.delayWet != ch.delayWet
        ) {
            engine.setChannelDelay(i, ch.delayEnabled, ch.delayTimeMs, ch.delayFeedback, ch.delayPingPong, ch.delayWet)
        }
    }

    fun showStatusNotice(message: String) {
        _uiState.update { it.copy(statusNotice = message) }
    }

    fun checkAppUpdate(userInitiated: Boolean = true) {
        val currentStatus = _uiState.value.appUpdate.status
        if (currentStatus == UpdateStatus.CHECKING || currentStatus == UpdateStatus.DOWNLOADING) {
            return
        }
        updateJob?.cancel()
        if (userInitiated) {
            _uiState.update {
                it.copy(
                    appUpdate = it.appUpdate.copy(
                        status = UpdateStatus.CHECKING,
                        errorMessage = null
                    )
                )
            }
        }
        updateJob = viewModelScope.launch {
            when (val res = updateClient.checkLatest(BuildConfig.VERSION_NAME)) {
                is UpdateCheckResult.UpdateAvailable -> {
                    val rel = res.release
                    val existingFile = File(updatesDir(), "MixDeck-v${rel.versionName}.apk")
                    val cachedReady = existingFile.exists() && existingFile.length() > 0L &&
                        (rel.expectedSha256.isNullOrBlank() ||
                            AppUpdateHelper.computeSha256(existingFile).equals(rel.expectedSha256, ignoreCase = true))
                    _uiState.update {
                        it.copy(
                            appUpdate = UpdateState(
                                status = if (cachedReady) UpdateStatus.READY_TO_INSTALL else UpdateStatus.AVAILABLE,
                                availableVersion = rel.versionName,
                                downloadUrl = rel.downloadUrl,
                                apkSizeBytes = rel.apkSizeBytes,
                                expectedSha256 = rel.expectedSha256,
                                releaseNotes = rel.releaseNotes,
                                downloadProgress = if (cachedReady) 100 else 0,
                                downloadedApkPath = if (cachedReady) existingFile.absolutePath else null
                            )
                        )
                    }
                }
                is UpdateCheckResult.UpToDate -> {
                    if (userInitiated) {
                        _uiState.update {
                            it.copy(appUpdate = UpdateState(status = UpdateStatus.UP_TO_DATE))
                        }
                    }
                }
                is UpdateCheckResult.Error -> {
                    if (userInitiated) {
                        _uiState.update {
                            it.copy(
                                appUpdate = UpdateState(
                                    status = UpdateStatus.ERROR,
                                    errorMessage = res.message
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    fun downloadAppUpdate() {
        val upd = _uiState.value.appUpdate
        val ver = upd.availableVersion ?: return
        val url = upd.downloadUrl ?: return
        if (upd.status == UpdateStatus.DOWNLOADING) return

        val release = AppReleaseInfo(
            versionName = ver,
            tagName = "v$ver",
            downloadUrl = url,
            apkSizeBytes = upd.apkSizeBytes,
            expectedSha256 = upd.expectedSha256,
            releaseNotes = upd.releaseNotes,
            htmlUrl = ""
        )
        val targetFile = File(updatesDir(), "MixDeck-v$ver.apk")
        updateJob?.cancel()
        _uiState.update {
            it.copy(
                appUpdate = it.appUpdate.copy(
                    status = UpdateStatus.DOWNLOADING,
                    downloadProgress = 0,
                    errorMessage = null
                )
            )
        }
        updateJob = viewModelScope.launch {
            val result = updateClient.downloadApk(release, targetFile) { pct ->
                _uiState.update {
                    it.copy(appUpdate = it.appUpdate.copy(downloadProgress = pct))
                }
            }
            result.fold(
                onSuccess = { downloaded ->
                    _uiState.update {
                        it.copy(
                            appUpdate = it.appUpdate.copy(
                                status = UpdateStatus.READY_TO_INSTALL,
                                downloadProgress = 100,
                                downloadedApkPath = downloaded.absolutePath,
                                errorMessage = null
                            )
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            appUpdate = it.appUpdate.copy(
                                status = UpdateStatus.ERROR,
                                errorMessage = err.message ?: "Download APK gagal."
                            )
                        )
                    }
                }
            )
        }
    }

    fun dismissAppUpdateError() {
        _uiState.update {
            val prev = it.appUpdate
            it.copy(
                appUpdate = prev.copy(
                    status = if (prev.downloadUrl != null) UpdateStatus.AVAILABLE else UpdateStatus.IDLE,
                    errorMessage = null
                )
            )
        }
    }

    private fun updatesDir(): File = File(getApplication<Application>().cacheDir, "updates")

    private fun persistCurrentSession(immediate: Boolean = true) {
        val st = _uiState.value
        val snapshot = KitSnapshot(
            st.activeKitName,
            st.channels,
            st.pads,
            st.controlKeys,
            st.bookmarks,
            st.activePresetName,
            st.bufferProfile
        )
        persistJob?.cancel()
        persistJob = viewModelScope.launch(Dispatchers.IO) {
            if (!immediate) {
                delay(350L)
            }
            repo.saveLastSession(snapshot)
        }
    }

    override fun onCleared() {
        super.onCleared()
        AudioDeviceHelper.unregisterCallback(getApplication(), deviceCallback)
    }
}
