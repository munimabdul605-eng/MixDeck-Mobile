package id.mixdeck.app.viewmodel

import android.app.Application
import android.media.AudioDeviceCallback
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import id.mixdeck.app.audio.AudioDecoder
import id.mixdeck.app.audio.AudioDeviceHelper
import id.mixdeck.app.audio.DecodeResult
import id.mixdeck.app.audio.MixerForegroundService
import id.mixdeck.app.audio.NativeAudioBridge
import id.mixdeck.app.data.KitRepository
import id.mixdeck.app.data.KitSnapshot
import id.mixdeck.app.model.ChannelId
import id.mixdeck.app.model.ChannelMeterData
import id.mixdeck.app.model.ChannelState
import id.mixdeck.app.model.DockTab
import id.mixdeck.app.model.EngineTelemetry
import id.mixdeck.app.model.FxTab
import id.mixdeck.app.model.ImportStatus
import id.mixdeck.app.model.MixerUiState
import id.mixdeck.app.model.PadColorPreset
import id.mixdeck.app.model.PadPlayMode
import id.mixdeck.app.model.PadState
import id.mixdeck.app.model.defaultChannels
import id.mixdeck.app.model.defaultControlKeys
import id.mixdeck.app.model.defaultPads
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

class MixerViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = KitRepository(app.filesDir)
    private val _uiState = MutableStateFlow(MixerUiState())
    val uiState: StateFlow<MixerUiState> = _uiState.asStateFlow()

    private var telemetryJob: Job? = null
    private var deviceCallback: AudioDeviceCallback? = null
    private val telemetryBuffer = FloatArray(47)

    init {
        restoreSessionAndDevices()
    }

    private fun restoreSessionAndDevices() {
        val ctx = getApplication<Application>()
        val saved = repo.loadLastSession()
        val kits = repo.listKits()
        _uiState.update { state ->
            state.copy(
                channels = saved?.channels ?: defaultChannels(),
                pads = saved?.pads ?: defaultPads(),
                controlKeys = saved?.controlKeys ?: defaultControlKeys(),
                activeKitName = saved?.kitName ?: "Starter Kit",
                savedKits = kits
            )
        }
        refreshAudioDevices()
        deviceCallback = AudioDeviceHelper.registerCallback(ctx) { refreshAudioDevices() }
        syncAllToNative()
        reloadPersistedPadSamples()
    }

    fun refreshAudioDevices() {
        val ctx = getApplication<Application>()
        _uiState.update {
            it.copy(
                inputDevices = AudioDeviceHelper.listInputDevices(ctx),
                outputDevices = AudioDeviceHelper.listOutputDevices(ctx)
            )
        }
    }

    fun setMicPermissionGranted(granted: Boolean) {
        NativeAudioBridge.setMicPermissionGranted(granted)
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
        syncAllToNative()
        val started = NativeAudioBridge.startEngine()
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
        NativeAudioBridge.stopEngine()
        MixerForegroundService.stop(ctx)
        telemetryJob?.cancel()
        _uiState.update {
            it.copy(
                telemetry = EngineTelemetry(isRunning = false),
                bgm = it.bgm.copy(isPlaying = false)
            )
        }
    }

    private fun ensureEngineRunning() {
        if (!NativeAudioBridge.isRunning()) {
            startEngine()
        }
    }

    private fun startTelemetryLoop() {
        telemetryJob?.cancel()
        telemetryJob = viewModelScope.launch {
            while (isActive) {
                NativeAudioBridge.getTelemetry(telemetryBuffer)
                val mask = NativeAudioBridge.getActivePadsMask()
                val channels = List(5) { idx ->
                    val base = idx * 8
                    ChannelMeterData(
                        peakL = telemetryBuffer[base + 0],
                        peakR = telemetryBuffer[base + 1],
                        rmsL = telemetryBuffer[base + 2],
                        rmsR = telemetryBuffer[base + 3],
                        holdL = telemetryBuffer[base + 4],
                        holdR = telemetryBuffer[base + 5],
                        clipped = telemetryBuffer[base + 6] > 0.5f,
                        compGrDb = telemetryBuffer[base + 7]
                    )
                }
                val running = telemetryBuffer[40] > 0.5f
                val sr = telemetryBuffer[41].toInt().coerceAtLeast(8000)
                val burst = telemetryBuffer[42].toInt().coerceAtLeast(32)
                val latMs = telemetryBuffer[43]
                val xruns = telemetryBuffer[44].toInt()
                val bgmPos = telemetryBuffer[45]
                val bgmDur = telemetryBuffer[46]

                _uiState.update { st ->
                    st.copy(
                        telemetry = EngineTelemetry(
                            isRunning = running,
                            sampleRate = sr,
                            framesPerBurst = burst,
                            estimatedLatencyMs = latMs,
                            xrunCount = xruns,
                            channels = channels,
                            activePadsMask = mask
                        ),
                        bgm = st.bgm.copy(
                            positionSec = bgmPos,
                            durationSec = if (bgmDur > 0f) bgmDur else st.bgm.durationSec,
                            isPlaying = st.bgm.isPlaying && running && (bgmDur <= 0f || bgmPos < bgmDur || st.bgm.isLooping)
                        )
                    )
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

    fun clearStatusNotice() {
        _uiState.update { it.copy(statusNotice = null) }
    }

    fun clearImportError() {
        _uiState.update { it.copy(importStatus = ImportStatus.Idle) }
    }

    fun setMicMonitorEnabled(enabled: Boolean) {
        NativeAudioBridge.setMicMonitorEnabled(enabled)
        _uiState.update { it.copy(micMonitorEnabled = enabled) }
    }

    fun selectInputDevice(deviceId: Int) {
        NativeAudioBridge.setInputDevice(deviceId)
        _uiState.update { it.copy(selectedInputDeviceId = deviceId) }
    }

    fun selectOutputDevice(deviceId: Int) {
        NativeAudioBridge.setOutputDevice(deviceId)
        _uiState.update { it.copy(selectedOutputDeviceId = deviceId) }
    }

    fun resetAllClips() {
        NativeAudioBridge.resetClips()
    }

    fun updateChannel(channelId: ChannelId, transform: (ChannelState) -> ChannelState) {
        var updated: ChannelState? = null
        _uiState.update { st ->
            val list = st.channels.map { ch ->
                if (ch.id == channelId) {
                    transform(ch).also { updated = it }
                } else ch
            }
            st.copy(channels = list)
        }
        updated?.let {
            pushChannelToNative(it)
            persistCurrentSession()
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
        NativeAudioBridge.triggerPad(padIndex)
    }

    fun releasePadUp(padIndex: Int) {
        val pad = _uiState.value.pads.getOrNull(padIndex) ?: return
        if (pad.mode == PadPlayMode.HOLD && !_uiState.value.padEditMode) {
            NativeAudioBridge.releasePad(padIndex)
        }
    }

    fun stopAllPads() {
        NativeAudioBridge.stopAllPads()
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
            NativeAudioBridge.setPadParams(it.index, it.volume, it.mode.code, it.chokeGroup)
            persistCurrentSession()
        }
    }

    fun clearPad(padIndex: Int) {
        val oldFile = _uiState.value.pads.getOrNull(padIndex)?.localFileName
        if (!oldFile.isNullOrBlank()) {
            runCatching { File(repo.samplesDir, oldFile).delete() }
        }
        NativeAudioBridge.clearPad(padIndex)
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
                    AudioDecoder.decodeFile(destFile, sr, maxSeconds = 45, displayName = name)
                }
            }

            when (result) {
                is DecodeResult.Success -> {
                    val prevFile = _uiState.value.pads.getOrNull(padIndex)?.localFileName
                    if (!prevFile.isNullOrBlank() && prevFile != fileName) {
                        runCatching { File(repo.samplesDir, prevFile).delete() }
                    }
                    NativeAudioBridge.loadPadPcm(padIndex, result.interleavedStereo)
                    val current = _uiState.value.pads.getOrNull(padIndex) ?: PadState(padIndex)
                    val nextPad = current.copy(
                        label = current.label.ifBlank { result.displayName.take(16) },
                        hasAudio = true,
                        isBuiltInStarter = false,
                        localFileName = fileName,
                        durationSec = result.durationSec
                    )
                    NativeAudioBridge.setPadParams(padIndex, nextPad.volume, nextPad.mode.code, nextPad.chokeGroup)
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
                    AudioDecoder.decodeFile(destFile, sr, maxSeconds = 600, displayName = name)
                }
            }

            when (result) {
                is DecodeResult.Success -> {
                    val prevFile = _uiState.value.bgm.localFileName
                    if (!prevFile.isNullOrBlank() && prevFile != fileName) {
                        runCatching { File(repo.samplesDir, prevFile).delete() }
                    }
                    NativeAudioBridge.loadBgmPcm(result.interleavedStereo)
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
        NativeAudioBridge.setBgmPlaying(next)
        _uiState.update { it.copy(bgm = it.bgm.copy(isPlaying = next)) }
    }

    fun toggleBgmLoop() {
        val next = !_uiState.value.bgm.isLooping
        NativeAudioBridge.setBgmLoop(next)
        _uiState.update { it.copy(bgm = it.bgm.copy(isLooping = next)) }
    }

    fun seekBgm(norm: Float) {
        NativeAudioBridge.seekBgm(norm.coerceIn(0f, 1f))
    }

    fun triggerControlKey(keyId: String) {
        when (keyId) {
            "mic_reverb" -> {
                val mic = _uiState.value.channels[ChannelId.MIC.index]
                updateChannel(ChannelId.MIC) { it.copy(reverbEnabled = !mic.reverbEnabled) }
            }
            "mic_gate" -> {
                val mic = _uiState.value.channels[ChannelId.MIC.index]
                updateChannel(ChannelId.MIC) { it.copy(gateEnabled = !mic.gateEnabled) }
            }
            "duck_bgm" -> {
                val bgm = _uiState.value.bgm
                val chBgm = _uiState.value.channels[ChannelId.BGM.index]
                if (!bgm.ducked) {
                    val pre = chBgm.faderDb
                    _uiState.update { it.copy(bgm = it.bgm.copy(ducked = true, preDuckFaderDb = pre)) }
                    updateChannel(ChannelId.BGM) { it.copy(faderDb = (pre - 12f).coerceAtLeast(-60f)) }
                } else {
                    val restore = bgm.preDuckFaderDb
                    _uiState.update { it.copy(bgm = it.bgm.copy(ducked = false)) }
                    updateChannel(ChannelId.BGM) { it.copy(faderDb = restore) }
                }
            }
            "mute_mic" -> {
                val mic = _uiState.value.channels[ChannelId.MIC.index]
                updateChannel(ChannelId.MIC) { it.copy(mute = !mic.mute) }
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
        val snapshot = KitSnapshot(name, st.channels, st.pads, st.controlKeys)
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
        NativeAudioBridge.stopAllPads()
        _uiState.update {
            it.copy(
                channels = defaultChannels(),
                pads = defaultPads(),
                controlKeys = defaultControlKeys(),
                activeKitName = "Starter Kit",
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
                        val res = AudioDecoder.decodeFile(file, sr, 45, p.label)
                        if (res is DecodeResult.Success) {
                            NativeAudioBridge.loadPadPcm(p.index, res.interleavedStereo)
                        }
                    }
                }
                NativeAudioBridge.setPadParams(p.index, p.volume, p.mode.code, p.chokeGroup)
            }
        }
    }

    private fun syncAllToNative() {
        _uiState.value.channels.forEach { pushChannelToNative(it) }
        _uiState.value.pads.forEach {
            NativeAudioBridge.setPadParams(it.index, it.volume, it.mode.code, it.chokeGroup)
        }
        NativeAudioBridge.setMicMonitorEnabled(_uiState.value.micMonitorEnabled)
    }

    private fun pushChannelToNative(ch: ChannelState) {
        val i = ch.id.index
        NativeAudioBridge.setChannelGain(i, ch.gainDb)
        NativeAudioBridge.setChannelFader(i, ch.faderDb)
        NativeAudioBridge.setChannelPan(i, ch.pan)
        NativeAudioBridge.setChannelMute(i, ch.mute)
        NativeAudioBridge.setChannelSolo(i, ch.solo)
        NativeAudioBridge.setChannelPhase(i, ch.phaseInvert)
        NativeAudioBridge.setChannelSend(i, ch.sendLevel, ch.sendPreFader, ch.sendMute)
        NativeAudioBridge.setChannelFilter(i, ch.hpfEnabled, ch.hpfFreqHz, ch.lpfEnabled, ch.lpfFreqHz)
        NativeAudioBridge.setChannelEq(i, ch.eqEnabled, ch.eqLowDb, ch.eqMidDb, ch.eqHighDb)
        NativeAudioBridge.setChannelGate(i, ch.gateEnabled, ch.gateThresholdDb)
        NativeAudioBridge.setChannelCompressor(i, ch.compEnabled, ch.compThresholdDb, ch.compRatio, ch.compMakeupDb)
        NativeAudioBridge.setChannelReverb(i, ch.reverbEnabled, ch.reverbRoom, ch.reverbDamp, ch.reverbWet)
        NativeAudioBridge.setChannelDelay(i, ch.delayEnabled, ch.delayTimeMs, ch.delayFeedback, ch.delayPingPong, ch.delayWet)
    }

    private fun persistCurrentSession() {
        val st = _uiState.value
        repo.saveLastSession(KitSnapshot(st.activeKitName, st.channels, st.pads, st.controlKeys))
    }

    override fun onCleared() {
        super.onCleared()
        AudioDeviceHelper.unregisterCallback(getApplication(), deviceCallback)
    }
}
