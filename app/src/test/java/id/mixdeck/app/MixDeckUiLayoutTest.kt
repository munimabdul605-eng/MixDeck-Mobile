package id.mixdeck.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.printToString
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import id.mixdeck.app.model.BufferProfile
import id.mixdeck.app.model.ChannelId
import id.mixdeck.app.model.DockTab
import id.mixdeck.app.model.FxTab
import id.mixdeck.app.model.MixerUiState
import id.mixdeck.app.model.ReverbType
import id.mixdeck.app.model.UpdateState
import id.mixdeck.app.model.UpdateStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class MixDeckUiLayoutTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun mountApp(initial: MixerUiState = MixerUiState()): Pair<() -> MixerUiState, () -> List<String>> {
        var state by mutableStateOf(initial)
        val events = mutableListOf<String>()

        composeRule.setContent {
            MixDeckAppContent(
                state = state,
                enableWebView = false,
                onSelectTab = { tab -> state = state.copy(activeTab = tab) },
                onToggleEngine = {
                    val next = !state.telemetry.isRunning
                    state = state.copy(telemetry = state.telemetry.copy(isRunning = next))
                },
                onStartEngine = {
                    state = state.copy(telemetry = state.telemetry.copy(isRunning = true))
                },
                onStopAllPads = { events.add("stop_all") },
                onUpdateChannel = { id, fn ->
                    state = state.copy(
                        channels = state.channels.map { if (it.id == id) fn(it) else it }
                    )
                },
                onOpenChannelFx = { id, tab -> state = state.copy(editingChannelFx = id to tab) },
                onCloseChannelFx = { state = state.copy(editingChannelFx = null) },
                onStartDenoiseLearn = { id -> events.add("learn_${id.name}") },
                onToggleMicMonitor = { state = state.copy(micMonitorEnabled = !state.micMonitorEnabled) },
                onSetMicMonitor = { v -> state = state.copy(micMonitorEnabled = v) },
                onToggleAppCapture = { state = state.copy(appCaptureRunning = !state.appCaptureRunning) },
                onDismissCaptureError = { state = state.copy(appCaptureError = null) },
                onResetClips = { events.add("reset_clips") },
                onPickBgmFile = { events.add("pick_bgm") },
                onToggleBgmPlay = { events.add("toggle_bgm") },
                onToggleBgmLoop = { state = state.copy(bgm = state.bgm.copy(isLooping = !state.bgm.isLooping)) },
                onSeekBgm = {},
                onSelectPadBank = { b -> state = state.copy(selectedPadBank = b) },
                onTogglePadEditMode = { state = state.copy(padEditMode = !state.padEditMode) },
                onSetShowKitManager = { show -> state = state.copy(showKitManager = show) },
                onSetShowPresetSheet = { show -> state = state.copy(showPresetSheet = show) },
                onApplyPreset = { preset ->
                    state = state.copy(
                        channels = preset.channels,
                        activePresetName = preset.name,
                        showPresetSheet = false
                    )
                },
                onSavePreset = { name -> events.add("save_preset_$name") },
                onDeletePreset = { fn -> events.add("del_preset_$fn") },
                onPadDown = { idx -> events.add("pad_down_$idx") },
                onPadUp = { idx -> events.add("pad_up_$idx") },
                onOpenPadEditor = { idx -> state = state.copy(editingPadIndex = idx) },
                onClosePadEditor = { state = state.copy(editingPadIndex = null) },
                onPickPadFile = { idx -> events.add("pick_pad_$idx") },
                onUpdatePadMeta = { idx, lbl, clr, vol, mode, choke ->
                    state = state.copy(
                        pads = state.pads.map { p ->
                            if (p.index == idx) p.copy(
                                label = lbl ?: p.label,
                                colorId = clr ?: p.colorId,
                                volume = vol ?: p.volume,
                                mode = mode ?: p.mode,
                                chokeGroup = choke ?: p.chokeGroup
                            ) else p
                        }
                    )
                },
                onClearPad = { idx -> events.add("clear_pad_$idx") },
                onDismissImportError = {},
                onSaveKit = { name -> events.add("save_kit_$name") },
                onLoadKit = {},
                onDeleteKit = {},
                onRestoreStarterKit = { events.add("restore_starter") },
                onToggleEasyWebPlayer = { state = state.copy(easyShowWebPlayer = !state.easyShowWebPlayer) },
                onTriggerControlKey = { keyId -> events.add("key_$keyId") },
                onCycleControlKeyColor = { keyId -> events.add("color_$keyId") },
                onNavigateWeb = { url -> state = state.copy(webUrl = url, webNavSeq = state.webNavSeq + 1L) },
                onToggleWebDesktopMode = { state = state.copy(webDesktopMode = !state.webDesktopMode) },
                onAddBookmark = { t, u -> events.add("bm_${t}_$u") },
                onRemoveBookmark = {},
                onRequestMicPermission = { events.add("req_mic") },
                onOpenExternalMusicApp = { app -> events.add("launch_${app.id}") },
                onSendMediaKey = { code -> events.add("media_$code") },
                onRefreshDevices = { events.add("refresh_dev") },
                onSelectInput = { id -> state = state.copy(selectedInputDeviceId = id) },
                onSelectOutput = { id -> state = state.copy(selectedOutputDeviceId = id) },
                onSelectBufferProfile = { p -> state = state.copy(bufferProfile = p) },
                onClearStatusNotice = { state = state.copy(statusNotice = null) },
                onCheckAppUpdate = { events.add("check_update") },
                onDownloadAppUpdate = { events.add("download_update") },
                onInstallAppUpdate = { p -> events.add("install_update_$p") },
                onDismissUpdateError = {
                    state = state.copy(appUpdate = state.appUpdate.copy(status = UpdateStatus.IDLE, errorMessage = null))
                }
            )
        }
        return { state } to { events.toList() }
    }

    private fun assertShellAndAllScreens(screenW: Float, screenH: Float, minFaderH: Float, minPadH: Float) {
        val (getState, getEvents) = mountApp()

        // Top Bar & 6 Dock Tabs must fit inside viewport width
        val topBounds = composeRule.onNodeWithTag("top_bar").getUnclippedBoundsInRoot()
        assertTrue("top_bar overflow: ${topBounds.right}", topBounds.right.value <= screenW + 1f)
        composeRule.onNodeWithTag("btn_engine_toggle").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_stop_all").assertIsDisplayed()

        DockTab.entries.forEach { tab ->
            val b = composeRule.onNodeWithTag("dock_${tab.name}").getUnclippedBoundsInRoot()
            assertTrue("dock_${tab.name} overflow: ${b.right}", b.right.value <= screenW + 1f)
            assertTrue("dock_${tab.name} width=${b.width}", b.width.value >= 44f)
        }

        // 1. Mixer Screen checks
        val faderMic = composeRule.onNodeWithTag("fader_MIC").getUnclippedBoundsInRoot()
        val faderMaster = composeRule.onNodeWithTag("fader_MASTER").getUnclippedBoundsInRoot()
        assertTrue("fader_MIC too short: ${faderMic.height}", faderMic.height.value >= minFaderH)
        assertTrue("fader_MASTER too short: ${faderMaster.height}", faderMaster.height.value >= minFaderH)
        assertTrue("fader_MASTER clipped right: ${faderMaster.right}", faderMaster.right.value <= screenW + 1f)

        // 1b. Presets Sheet checks (Open from Mixer bar, verify 6 built-ins + Save input, apply Karaoke)
        val presetBtn = composeRule.onNodeWithTag("btn_open_presets").assertDisplayedWithDebug("btn_open_presets")
        assertTrue("btn_open_presets overflow", presetBtn.getUnclippedBoundsInRoot().right.value <= screenW + 1f)
        presetBtn.tapVerified("btn_open_presets")
        composeRule.onNodeWithTag("preset_name_input").assertDisplayedWithDebug("preset_name_input")
        composeRule.onNodeWithTag("btn_save_preset").assertDisplayedWithDebug("btn_save_preset")
        composeRule.onNodeWithTag("preset_builtin_karaoke_hall").tapVerified("preset_builtin_karaoke_hall")
        composeRule.runOnIdle {
            assertTrue(getState().activePresetName == "Karaoke / Vokal Hall")
        }

        // Click Channel header -> open ChannelFxSheet -> verify Input, EQ, Dyn (Denoise Learn), FX -> close
        composeRule.onNodeWithTag("strip_header_MIC").tapVerified("strip_header_MIC")
        composeRule.onNodeWithTag("fx_tab_DYN").tapVerified("fx_tab_DYN")
        composeRule.onNodeWithTag("btn_denoise_learn").tapVerified("btn_denoise_learn")
        assertTrue(getEvents().contains("learn_MIC"))
        composeRule.onNodeWithTag("fx_tab_EQ").tapVerified("fx_tab_EQ")
        composeRule.onNodeWithTag("fx_tab_FX").tapVerified("fx_tab_FX")
        composeRule.onNodeWithText("Insert Reverb").assertDisplayedWithDebug("Insert Reverb")
        composeRule.onNodeWithTag("reverb_type_HALL").assertDisplayedWithDebug("reverb_type_HALL")
        composeRule.onNodeWithTag("reverb_type_CATHEDRAL").tapVerified("reverb_type_CATHEDRAL")
        composeRule.runOnIdle {
            assertTrue(getState().channels[ChannelId.MIC.index].reverbType == ReverbType.CATHEDRAL)
        }
        composeRule.onNodeWithTag("fx_tab_INPUT").tapVerified("fx_tab_INPUT")
        // Close sheet via content description
        composeRule.runOnIdle {
            assertTrue(getState().editingChannelFx?.first == ChannelId.MIC)
        }
        composeRule.onNodeWithText("Microphone DSP").assertDisplayedWithDebug("Microphone DSP")
        composeRule.onNodeWithContentDescriptionCompat("Close DSP sheet")

        // 2. Sample Pads Screen checks (16 pads in viewport)
        composeRule.onNodeWithTag("dock_PADS").tapVerified("dock_PADS")
        for (i in 0 until 16) {
            val pb = composeRule.onNodeWithTag("pad_$i").getUnclippedBoundsInRoot()
            assertTrue("pad_$i right=${pb.right} > $screenW", pb.right.value <= screenW + 1f)
            assertTrue("pad_$i bottom=${pb.bottom} > $screenH", pb.bottom.value <= screenH + 1f)
            assertTrue("pad_$i height=${pb.height} < $minPadH", pb.height.value >= minPadH)
            assertTrue("pad_$i width=${pb.width} < 55", pb.width.value >= 55f)
        }

        // Open Pad Editor on pad 0 (also check landscape side-rail tags)
        if (screenW >= 600f && screenH < 500f) {
            composeRule.onNodeWithTag("btn_kit_manager").assertIsDisplayed()
            composeRule.onNodeWithTag("btn_pad_stop_all").assertIsDisplayed()
        }
        composeRule.onNodeWithTag("btn_pad_edit").tapVerified("btn_pad_edit")
        composeRule.onNodeWithTag("pad_0").tapVerified("pad_0")
        composeRule.onNodeWithText("Pad 1 Settings").assertDisplayedWithDebug("Pad 1 Settings")
        composeRule.onNodeWithContentDescriptionCompat("Close pad editor")

        // 3. Easy Mode checks (Control Keys + Faders + BGM Title + Quick Pads + Web switch)
        composeRule.onNodeWithTag("dock_EASY").tapVerified("dock_EASY")
        val easyMic = composeRule.onNodeWithTag("easy_fader_MIC").getUnclippedBoundsInRoot()
        assertTrue("easy_fader_MIC height=${easyMic.height} < $minFaderH", easyMic.height.value >= minFaderH - 5f)
        val easyBgmTitle = composeRule.onNodeWithTag("easy_bgm_title").getUnclippedBoundsInRoot()
        assertTrue("easy_bgm_title width=${easyBgmTitle.width} < 100", easyBgmTitle.width.value >= 100f)
        assertTrue("easy_bgm_title overflow: ${easyBgmTitle.right}", easyBgmTitle.right.value <= screenW + 1f)

        listOf("mic_reverb", "mic_gate", "duck_bgm", "mute_mic").forEach { id ->
            val kb = composeRule.onNodeWithTag("control_key_$id").getUnclippedBoundsInRoot()
            assertTrue("control_key_$id width=${kb.width} too small", kb.width.value >= 60f)
            assertTrue("control_key_$id right=${kb.right} > $screenW", kb.right.value <= screenW + 1f)
        }
        composeRule.onNodeWithTag("control_key_duck_bgm").tapVerified("control_key_duck_bgm")
        assertTrue(getEvents().contains("key_duck_bgm"))

        composeRule.onNodeWithTag("btn_easy_mode_switch").tapVerified("btn_easy_mode_switch")
        composeRule.onNodeWithTag("easy_web_player").assertDisplayedWithDebug("easy_web_player")

        // 4. Web Player Screen checks
        composeRule.onNodeWithTag("dock_WEB").tapVerified("dock_WEB")
        val webInput = composeRule.onNodeWithTag("web_url_input").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue("web_url_input width=${webInput.width} < 120", webInput.width.value >= 120f)
        assertTrue("web_url_input overflow: ${webInput.right}", webInput.right.value <= screenW + 1f)
        val mediaPlay = composeRule.onNodeWithTag("btn_media_play_pause").assertDisplayedWithDebug("btn_media_play_pause")
        assertTrue("btn_media_play_pause overflow", mediaPlay.getUnclippedBoundsInRoot().right.value <= screenW + 1f)
        mediaPlay.tapVerified("btn_media_play_pause")
        val ymusicBtn = composeRule.onNodeWithTag("btn_launch_ymusic").assertDisplayedWithDebug("btn_launch_ymusic")
        assertTrue("btn_launch_ymusic overflow", ymusicBtn.getUnclippedBoundsInRoot().right.value <= screenW + 1f)
        ymusicBtn.tapVerified("btn_launch_ymusic")
        assertTrue(getEvents().contains("launch_ymusic"))
        composeRule.onNodeWithTag("btn_web_capture").tapVerified("btn_web_capture")
        assertTrue(getState().appCaptureRunning)
        composeRule.onNodeWithTag("web_player_surface").assertIsDisplayed()

        // 5. Meter Suite Screen checks
        composeRule.onNodeWithTag("dock_METER").tapVerified("dock_METER")
        composeRule.onNodeWithTag("meter_stopped_banner").assertIsDisplayed()
        composeRule.onNodeWithText("Master Output Meter").assertIsDisplayed()
        composeRule.onNodeWithText("Channel Bus Levels").performScrollTo().assertIsDisplayed()

        // 6. Audio Routing Screen checks
        composeRule.onNodeWithTag("dock_AUDIO").tapVerified("dock_AUDIO")
        composeRule.onNodeWithText("Oboe Audio Engine").assertIsDisplayed()
        composeRule.onNodeWithTag("card_app_capture").assertIsDisplayed()
        composeRule.onNodeWithTag("card_buffer_latency").performScrollTo().assertDisplayedWithDebug("card_buffer_latency")
        val ultraBtn = composeRule.onNodeWithTag("buf_profile_ULTRA").performScrollTo().assertDisplayedWithDebug("buf_profile_ULTRA")
        assertTrue("buf_profile_ULTRA right=${ultraBtn.getUnclippedBoundsInRoot().right} > $screenW", ultraBtn.getUnclippedBoundsInRoot().right.value <= screenW + 1f)
        ultraBtn.tapVerified("buf_profile_ULTRA")
        composeRule.runOnIdle {
            assertEquals(BufferProfile.ULTRA, getState().bufferProfile)
        }
        composeRule.onNodeWithTag("usb_empty_notice").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("card_app_update").performScrollTo().assertIsDisplayed()
        val checkUpdateBtn = composeRule.onNodeWithTag("btn_check_update").performScrollTo().assertDisplayedWithDebug("btn_check_update")
        assertTrue("btn_check_update right=${checkUpdateBtn.getUnclippedBoundsInRoot().right} > $screenW", checkUpdateBtn.getUnclippedBoundsInRoot().right.value <= screenW + 1f)
        checkUpdateBtn.tapVerified("btn_check_update")
        assertTrue(getEvents().contains("check_update"))
    }

    private fun SemanticsNodeInteraction.tapVerified(label: String): SemanticsNodeInteraction {
        assertDisplayedWithDebug(label)
        performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        return this
    }

    private fun SemanticsNodeInteraction.assertDisplayedWithDebug(label: String): SemanticsNodeInteraction {
        try {
            return assertIsDisplayed()
        } catch (e: AssertionError) {
            val node = runCatching { fetchSemanticsNode() }.getOrNull()
            val detail = if (node != null) {
                "boundsInRoot=${node.boundsInRoot}, boundsInWindow=${node.boundsInWindow}, posInRoot=${node.positionInRoot}, size=${node.size}"
            } else {
                "node not found"
            }
            val tree = runCatching { composeRule.onRoot().printToString(maxDepth = 12) }.getOrDefault("<no tree>")
            throw AssertionError("$label not displayed ($detail)\n$tree", e)
        }
    }

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onNodeWithContentDescriptionCompat(desc: String) {
        onNode(androidx.compose.ui.test.hasContentDescription(desc)).tapVerified(desc)
    }

    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-xhdpi")
    fun portraitMobile_360x780_AllScreensAndControlsFit() {
        assertShellAndAllScreens(screenW = 360f, screenH = 780f, minFaderH = 140f, minPadH = 60f)
    }

    @Test
    @Config(sdk = [34], qualifiers = "w320dp-h640dp-xhdpi")
    fun compactMobile_320x640_AllScreensAndControlsFit() {
        assertShellAndAllScreens(screenW = 320f, screenH = 640f, minFaderH = 100f, minPadH = 56f)
    }

    @Test
    @Config(sdk = [34], qualifiers = "w800dp-h360dp-land-xhdpi")
    fun landscapeMobile_800x360_FadersPadsAndEasyModeFitCleanly() {
        assertShellAndAllScreens(screenW = 800f, screenH = 360f, minFaderH = 85f, minPadH = 44f)
    }

    @Test
    @Config(sdk = [34], qualifiers = "w320dp-h640dp-xhdpi")
    fun compactMobile_320x640_TopBarUpdateChipAndCardFitCleanly() {
        val (getState, getEvents) = mountApp(
            MixerUiState(
                activeTab = DockTab.AUDIO,
                appUpdate = UpdateState(
                    status = UpdateStatus.AVAILABLE,
                    availableVersion = "1.2.0",
                    downloadUrl = "https://github.com/munimabdul605-eng/MixDeck-Mobile/releases/download/v1.2.0/MixDeck-v1.2.0.apk",
                    apkSizeBytes = 19_000_000L,
                    releaseNotes = "Stabilitas output USB Mixer."
                )
            )
        )
        composeRule.waitForIdle()
        val updChip = composeRule.onNodeWithTag("btn_top_update").assertDisplayedWithDebug("btn_top_update")
        val engBtn = composeRule.onNodeWithTag("btn_engine_toggle").assertDisplayedWithDebug("btn_engine_toggle")
        val stopBtn = composeRule.onNodeWithTag("btn_stop_all").assertDisplayedWithDebug("btn_stop_all")
        assertTrue(updChip.getUnclippedBoundsInRoot().right.value <= engBtn.getUnclippedBoundsInRoot().left.value + 1f)
        assertTrue(stopBtn.getUnclippedBoundsInRoot().right.value <= 321f)

        val dlBtn = composeRule.onNodeWithTag("btn_download_update").performScrollTo().assertDisplayedWithDebug("btn_download_update")
        assertTrue(dlBtn.getUnclippedBoundsInRoot().right.value <= 321f)
        dlBtn.tapVerified("btn_download_update")
        assertTrue(getEvents().contains("download_update"))
        assertEquals(DockTab.AUDIO, getState().activeTab)
    }
}
