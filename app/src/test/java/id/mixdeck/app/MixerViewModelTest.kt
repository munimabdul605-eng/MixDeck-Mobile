package id.mixdeck.app

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import id.mixdeck.app.audio.AppCaptureStateHolder
import id.mixdeck.app.audio.AudioEngineGateway
import id.mixdeck.app.audio.ExternalMusicApp
import id.mixdeck.app.audio.ExternalPlayerBridge
import id.mixdeck.app.model.BufferProfile
import id.mixdeck.app.model.ChannelId
import id.mixdeck.app.model.ChannelMeterData
import id.mixdeck.app.model.DockTab
import id.mixdeck.app.model.PadPlayMode
import id.mixdeck.app.model.ReverbType
import id.mixdeck.app.model.UpdateStatus
import id.mixdeck.app.model.builtInMixerPresets
import id.mixdeck.app.update.AppReleaseInfo
import id.mixdeck.app.update.AppUpdateClient
import id.mixdeck.app.update.AppUpdateHelper
import id.mixdeck.app.update.UpdateCheckResult
import id.mixdeck.app.viewmodel.MixerViewModel
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import android.os.Looper

private class FakeAudioEngineGateway : AudioEngineGateway {
    var running = false
    var micMonitor = false
    var restoreStarterCalled = false
    var denoiseLearnChannel: Int? = null
    var lastDenoiseEnabled: Boolean? = null
    var lastFaderDb = mutableMapOf<Int, Float>()
    var lastTriggeredPad: Int? = null
    var lastSeekNorm: Float? = null

    var lastOutputBluetooth: Boolean? = null
    var lastBufferProfile: Int? = null
    var lastOutputRoute: Pair<Int, Boolean>? = null
    var outputRouteCalls = 0
    var eqCallCount = 0
    var faderCallCount = 0
    var lastReverbMode = mutableMapOf<Int, Int>()
    override fun startEngine(): Boolean { running = true; return true }
    override fun stopEngine() { running = false }
    override fun isRunning(): Boolean = running
    override fun setMicPermissionGranted(granted: Boolean) {}
    override fun setMicMonitorEnabled(enabled: Boolean) { micMonitor = enabled }
    override fun setDefaultAudioValues(sampleRate: Int, framesPerBurst: Int) {}
    override fun setBufferProfile(profile: Int) { lastBufferProfile = profile }
    override fun setInputDevice(deviceId: Int) {}
    override fun setOutputDevice(deviceId: Int) {}
    override fun setOutputBluetoothMode(isBluetooth: Boolean) { lastOutputBluetooth = isBluetooth }
    override fun setOutputRoute(deviceId: Int, isBluetooth: Boolean) {
        lastOutputRoute = deviceId to isBluetooth
        outputRouteCalls++
    }
    override fun setChannelGain(ch: Int, db: Float) {}
    override fun setChannelFader(ch: Int, db: Float) {
        lastFaderDb[ch] = db
        faderCallCount++
    }
    override fun setChannelPan(ch: Int, pan: Float) {}
    override fun setChannelMute(ch: Int, mute: Boolean) {}
    override fun setChannelSolo(ch: Int, solo: Boolean) {}
    override fun setChannelPhase(ch: Int, invert: Boolean) {}
    override fun setChannelSend(ch: Int, level: Float, preFader: Boolean, sendMute: Boolean) {}
    override fun setChannelFilter(ch: Int, hpfOn: Boolean, hpfHz: Float, lpfOn: Boolean, lpfHz: Float) {}
    override fun setChannelEq(ch: Int, eqOn: Boolean, lowDb: Float, midDb: Float, highDb: Float) {
        eqCallCount++
    }
    override fun setChannelDenoise(ch: Int, enabled: Boolean, amount: Float, rangeDb: Float) {
        if (ch == ChannelId.MIC.index) lastDenoiseEnabled = enabled
    }
    override fun startChannelDenoiseLearn(ch: Int) { denoiseLearnChannel = ch }
    override fun setChannelGate(ch: Int, gateOn: Boolean, thresholdDb: Float) {}
    override fun setChannelCompressor(ch: Int, compOn: Boolean, thresholdDb: Float, ratio: Float, makeupDb: Float) {}
    override fun setChannelReverb(ch: Int, revOn: Boolean, mode: Int, room: Float, damp: Float, wet: Float) {
        lastReverbMode[ch] = mode
    }
    override fun setChannelDelay(ch: Int, dlyOn: Boolean, timeMs: Float, feedback: Float, pingPong: Boolean, wet: Float) {}
    override fun resetClips() {}
    override fun loadPadPcm(idx: Int, pcmArray: FloatArray) {}
    override fun clearPad(idx: Int) {}
    override fun setPadParams(idx: Int, volume: Float, mode: Int, chokeGroup: Int) {}
    override fun triggerPad(idx: Int) { lastTriggeredPad = idx }
    override fun releasePad(idx: Int) {}
    override fun stopAllPads() {}
    override fun restoreStarterKit() { restoreStarterCalled = true }
    override fun loadBgmPcm(pcmArray: FloatArray) {}
    override fun clearBgm() {}
    override fun setBgmPlaying(playing: Boolean) {}
    override fun setBgmLoop(loop: Boolean) {}
    override fun seekBgm(norm: Float) { lastSeekNorm = norm }
    override fun pushAppCapturePcm(pcmArray: FloatArray, floatCount: Int) {}
    override fun clearAppCapture() {}
    override fun getTelemetry(outArray: FloatArray) {}
    override fun getActivePadsMask(): Long = 0L
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MixerViewModelTest {

    private lateinit var app: Application
    private lateinit var fakeEngine: FakeAudioEngineGateway
    private lateinit var vm: MixerViewModel

    @Before
    fun setup() {
        app = ApplicationProvider.getApplicationContext()
        fakeEngine = FakeAudioEngineGateway()
        vm = MixerViewModel(app, fakeEngine, autoInit = false)
    }

    @Test
    fun defaultsHaveFeedbackSafeMonitorAndAppCaptureAtMinus12Db() {
        val st = vm.uiState.value
        assertFalse(st.micMonitorEnabled)
        assertEquals(6, st.channels.size)
        assertEquals(-12f, st.channels[ChannelId.APP.index].faderDb, 0.01f)
    }

    @Test
    fun denoiseAndLearnPushToEngine() {
        vm.updateChannel(ChannelId.MIC) { it.copy(denoiseEnabled = true, denoiseAmount = 0.8f) }
        assertEquals(true, fakeEngine.lastDenoiseEnabled)

        vm.startDenoiseLearn(ChannelId.MIC)
        assertTrue(fakeEngine.running)
        assertEquals(ChannelId.MIC.index, fakeEngine.denoiseLearnChannel)
    }

    @Test
    fun duckBgmTogglesAndClearsOnManualDrag() {
        val initialBgmDb = vm.uiState.value.channels[ChannelId.BGM.index].faderDb
        vm.triggerControlKey("duck_bgm")
        assertTrue(vm.uiState.value.bgm.ducked)
        assertEquals(initialBgmDb - 12f, vm.uiState.value.channels[ChannelId.BGM.index].faderDb, 0.01f)

        vm.triggerControlKey("duck_bgm")
        assertFalse(vm.uiState.value.bgm.ducked)
        assertEquals(initialBgmDb, vm.uiState.value.channels[ChannelId.BGM.index].faderDb, 0.01f)

        vm.triggerControlKey("duck_bgm")
        assertTrue(vm.uiState.value.bgm.ducked)
        vm.updateChannel(ChannelId.BGM) { it.copy(faderDb = -2f) }
        assertFalse(vm.uiState.value.bgm.ducked)
        assertEquals(-2f, fakeEngine.lastFaderDb[ChannelId.BGM.index]!!, 0.01f)
    }

    @Test
    fun restoreStarterKitResetsNativeEngineAndMetadata() {
        vm.updatePadMeta(0, label = "Edited", mode = PadPlayMode.LOOP)
        vm.restoreFactoryStarterKit()
        assertTrue(fakeEngine.restoreStarterCalled)
        assertEquals("Air Horn", vm.uiState.value.pads[0].label)
        assertEquals(PadPlayMode.ONE_SHOT, vm.uiState.value.pads[0].mode)
    }

    @Test
    fun navigateWebAndBookmarksUpdateState() {
        vm.navigateWeb("yt music")
        assertTrue(vm.uiState.value.webUrl.contains("youtube.com/results"))

        vm.navigateWeb("music.youtube.com")
        assertEquals("https://music.youtube.com", vm.uiState.value.webUrl)
        val seqAfterFirst = vm.uiState.value.webNavSeq
        vm.navigateWeb("https://music.youtube.com")
        assertTrue(vm.uiState.value.webNavSeq > seqAfterFirst)

        vm.addBookmark("My Stream", "https://stream.example.com")
        assertTrue(vm.uiState.value.bookmarks.any { it.url == "https://stream.example.com" })
        vm.removeBookmark("https://stream.example.com")
        assertFalse(vm.uiState.value.bookmarks.any { it.url == "https://stream.example.com" })
    }

    @Test
    fun telemetryDefaultsAndStopEngineClearsAppCaptureState() {
        assertEquals(-1f, ChannelMeterData().denoiseLearnProgress, 0.001f)
        AppCaptureStateHolder.setCapturing(true)
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertTrue(vm.uiState.value.appCaptureRunning)

        vm.stopEngine()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertFalse(vm.uiState.value.appCaptureRunning)
    }

    @Test
    fun searchUrlAdaptsToYtMusicAndExternalAppFallbackOpensBuiltInWeb() {
        val ytmSearch = ExternalPlayerBridge.resolveSearchOrUrl("lofi beats", "https://music.youtube.com")
        assertTrue(ytmSearch.contains("music.youtube.com/search?q="))

        val ytSearch = ExternalPlayerBridge.resolveSearchOrUrl("lofi beats", "https://m.youtube.com")
        assertTrue(ytSearch.contains("m.youtube.com/results?search_query="))

        vm.openExternalMusicApp(ExternalMusicApp.YMUSIC)
        assertEquals(DockTab.WEB, vm.uiState.value.activeTab)
        assertEquals("https://music.youtube.com", vm.uiState.value.webUrl)
        assertTrue(vm.uiState.value.statusNotice?.contains("not installed") == true)
    }

    @Test
    fun builtInAndCustomPresetsUpdateChannelsAndPreservePads() {
        vm.updatePadMeta(0, label = "MyHorn", mode = PadPlayMode.LOOP)
        val karaoke = builtInMixerPresets().first { it.id == "karaoke_hall" }
        vm.applyMixerPreset(karaoke)

        assertEquals("Karaoke / Vokal Hall", vm.uiState.value.activePresetName)
        assertEquals(ReverbType.HALL, vm.uiState.value.channels[ChannelId.FX_BUS.index].reverbType)
        assertEquals(ReverbType.HALL.code, fakeEngine.lastReverbMode[ChannelId.FX_BUS.index])
        assertEquals(0.82f, vm.uiState.value.channels[ChannelId.FX_BUS.index].reverbRoom, 0.01f)
        assertTrue(vm.uiState.value.channels[ChannelId.FX_BUS.index].delayEnabled)
        assertEquals("MyHorn", vm.uiState.value.pads[0].label)

        vm.updateChannel(ChannelId.MIC) { it.copy(reverbType = ReverbType.CATHEDRAL, reverbEnabled = true) }
        assertEquals(ReverbType.CATHEDRAL.code, fakeEngine.lastReverbMode[ChannelId.MIC.index])

        vm.saveCurrentAsPreset("Live Ku")
        val saved = vm.uiState.value.customPresets.firstOrNull { it.name == "Live Ku" }
        assertTrue(saved != null)

        val noisy = builtInMixerPresets().first { it.id == "noisy_room" }
        vm.applyMixerPreset(noisy)
        assertTrue(vm.uiState.value.channels[ChannelId.MIC.index].denoiseEnabled)

        vm.applyMixerPreset(saved!!)
        assertEquals("Live Ku", vm.uiState.value.activePresetName)
        assertTrue(vm.uiState.value.channels[ChannelId.FX_BUS.index].delayEnabled)

        vm.deleteCustomPreset(saved.fileName!!)
        assertFalse(vm.uiState.value.customPresets.any { it.name == "Live Ku" })
    }

    @Test
    fun appUpdateFlowTransitionsAvailableDownloadingAndReadyToInstall() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val fakeClient = object : AppUpdateClient {
            var nextCheck: UpdateCheckResult = UpdateCheckResult.UpToDate("1.1.0")
            var failDownload: Boolean = false

            override suspend fun checkLatest(currentVersion: String): UpdateCheckResult = nextCheck

            override suspend fun downloadApk(
                release: AppReleaseInfo,
                targetFile: File,
                onProgress: (Int) -> Unit
            ): Result<File> {
                if (failDownload) {
                    return Result.failure(IllegalStateException("Network lost"))
                }
                onProgress(50)
                targetFile.parentFile?.mkdirs()
                targetFile.writeText("fake-apk-payload")
                onProgress(100)
                return Result.success(targetFile)
            }
        }

        val updaterVm = MixerViewModel(app, fakeEngine, autoInit = false, updateClient = fakeClient)

        // Silent startup check when up-to-date stays IDLE
        updaterVm.checkAppUpdate(userInitiated = false)
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertEquals(UpdateStatus.IDLE, updaterVm.uiState.value.appUpdate.status)

        // Manual check when up-to-date shows UP_TO_DATE
        updaterVm.checkAppUpdate(userInitiated = true)
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertEquals(UpdateStatus.UP_TO_DATE, updaterVm.uiState.value.appUpdate.status)

        // Release available -> Download -> READY_TO_INSTALL
        val release = AppReleaseInfo(
            versionName = "1.2.0",
            tagName = "v1.2.0",
            downloadUrl = "https://github.com/munimabdul605-eng/MixDeck-Mobile/releases/download/v1.2.0/MixDeck-v1.2.0.apk",
            apkSizeBytes = 1024L,
            expectedSha256 = null,
            releaseNotes = "Stabilisasi USB Mixer",
            htmlUrl = "https://github.com/munimabdul605-eng/MixDeck-Mobile/releases/tag/v1.2.0"
        )
        fakeClient.nextCheck = UpdateCheckResult.UpdateAvailable(release)
        updaterVm.checkAppUpdate(userInitiated = true)
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertEquals(UpdateStatus.AVAILABLE, updaterVm.uiState.value.appUpdate.status)
        assertEquals("1.2.0", updaterVm.uiState.value.appUpdate.availableVersion)

        updaterVm.downloadAppUpdate()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertEquals(UpdateStatus.READY_TO_INSTALL, updaterVm.uiState.value.appUpdate.status)
        assertEquals(100, updaterVm.uiState.value.appUpdate.downloadProgress)
        val apkPath = updaterVm.uiState.value.appUpdate.downloadedApkPath
        assertTrue(apkPath != null && File(apkPath).exists())

        // Subsequent check finds verified cached APK on disk and goes straight to READY_TO_INSTALL
        val cachedSha = AppUpdateHelper.computeSha256(File(apkPath!!))
        fakeClient.nextCheck = UpdateCheckResult.UpdateAvailable(release.copy(expectedSha256 = cachedSha))
        updaterVm.checkAppUpdate(userInitiated = true)
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertEquals(UpdateStatus.READY_TO_INSTALL, updaterVm.uiState.value.appUpdate.status)

        File(apkPath).delete()

        // Error & dismiss behavior
        fakeClient.nextCheck = UpdateCheckResult.Error("Timeout")
        updaterVm.checkAppUpdate(userInitiated = true)
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertEquals(UpdateStatus.ERROR, updaterVm.uiState.value.appUpdate.status)
        updaterVm.dismissAppUpdateError()
        assertEquals(UpdateStatus.IDLE, updaterVm.uiState.value.appUpdate.status)
    }

    @Test
    fun bufferProfileOutputRouteAndChannelDiffPushWorkCleanly() {
        vm.selectBufferProfile(BufferProfile.ULTRA)
        assertEquals(BufferProfile.ULTRA, vm.uiState.value.bufferProfile)
        assertEquals(BufferProfile.ULTRA.code, fakeEngine.lastBufferProfile)

        vm.selectOutputDevice(42)
        assertEquals(42, vm.uiState.value.selectedOutputDeviceId)
        assertEquals(1, fakeEngine.outputRouteCalls)
        assertEquals(42, fakeEngine.lastOutputRoute?.first)

        val eqBefore = fakeEngine.eqCallCount
        val faderBefore = fakeEngine.faderCallCount
        vm.updateChannel(ChannelId.MIC) { it.copy(faderDb = -3f) }
        assertEquals(faderBefore + 1, fakeEngine.faderCallCount)
        assertEquals(eqBefore, fakeEngine.eqCallCount)
    }
}
