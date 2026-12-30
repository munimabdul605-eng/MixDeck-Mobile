package id.mixdeck.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.mixdeck.app.model.ChannelId
import id.mixdeck.app.model.ChannelMeterData
import id.mixdeck.app.model.ChannelState
import id.mixdeck.app.model.ControlKeyConfig
import id.mixdeck.app.model.FxTab
import id.mixdeck.app.model.MixerMath
import id.mixdeck.app.model.MixerUiState
import id.mixdeck.app.model.PadColorPreset
import id.mixdeck.app.ui.components.StereoLedBar
import id.mixdeck.app.ui.components.TactileToggleButton
import id.mixdeck.app.ui.components.VerticalFaderAndMeter
import id.mixdeck.app.ui.theme.MixDeckColors
import id.mixdeck.app.ui.theme.TabularReadoutStyle

@Composable
fun EasyModeScreen(
    state: MixerUiState,
    webViewHolder: WebViewHolder,
    enableWebView: Boolean,
    onUpdateChannel: (ChannelId, (ChannelState) -> ChannelState) -> Unit,
    onOpenChannelFx: (ChannelId, FxTab) -> Unit,
    onToggleMicMonitor: () -> Unit,
    onToggleAppCapture: () -> Unit,
    onToggleEasyWebPlayer: () -> Unit,
    onNavigateWeb: (String) -> Unit,
    onTriggerControlKey: (String) -> Unit,
    onCycleControlKeyColor: (String) -> Unit,
    onPickBgmFile: () -> Unit,
    onToggleBgmPlay: () -> Unit,
    onPadDown: (Int) -> Unit,
    onPadUp: (Int) -> Unit,
    onResetClips: () -> Unit
) {
    val cfg = LocalConfiguration.current
    val isLandscapeWide = cfg.screenWidthDp >= 600
    val isShortLandscape = cfg.screenHeightDp < 500
    val isCompactHeight = cfg.screenHeightDp < 680

    val micCh = state.channels[ChannelId.MIC.index]
    val padsCh = state.channels[ChannelId.PADS.index]
    val appCh = state.channels[ChannelId.APP.index]
    val masterCh = state.channels[ChannelId.MASTER.index]

    val micMeter = state.telemetry.channels.getOrElse(ChannelId.MIC.index) { ChannelMeterData() }
    val padsMeter = state.telemetry.channels.getOrElse(ChannelId.PADS.index) { ChannelMeterData() }
    val appMeter = state.telemetry.channels.getOrElse(ChannelId.APP.index) { ChannelMeterData() }
    val masterMeter = state.telemetry.channels.getOrElse(ChannelId.MASTER.index) { ChannelMeterData() }

    if (isLandscapeWide) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .background(MixDeckColors.ConsoleGround)
                .padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            EasyCompactChannel(
                title = "MIC",
                ch = micCh,
                meter = micMeter,
                accent = MixDeckColors.SoloCyan,
                compact = isShortLandscape,
                extraToggleLabel = if (state.micMonitorEnabled) "MON" else "NO MON",
                extraToggleActive = state.micMonitorEnabled,
                onExtraToggle = onToggleMicMonitor,
                onFader = { db -> onUpdateChannel(ChannelId.MIC) { it.copy(faderDb = db) } },
                onMute = { onUpdateChannel(ChannelId.MIC) { it.copy(mute = !it.mute) } },
                onOpenFx = { onOpenChannelFx(ChannelId.MIC, FxTab.DYN) },
                onResetClip = onResetClips,
                modifier = Modifier
                    .width(104.dp)
                    .fillMaxHeight()
            )

            EasyCompactChannel(
                title = if (state.easyShowWebPlayer) "APP" else "PADS",
                ch = if (state.easyShowWebPlayer) appCh else padsCh,
                meter = if (state.easyShowWebPlayer) appMeter else padsMeter,
                accent = MixDeckColors.SoloCyan,
                compact = isShortLandscape,
                extraToggleLabel = if (state.easyShowWebPlayer) {
                    if (state.appCaptureRunning) "CAP ON" else "CAP"
                } else null,
                extraToggleActive = state.appCaptureRunning,
                onExtraToggle = onToggleAppCapture,
                onFader = { db ->
                    val id = if (state.easyShowWebPlayer) ChannelId.APP else ChannelId.PADS
                    onUpdateChannel(id) { it.copy(faderDb = db) }
                },
                onMute = {
                    val id = if (state.easyShowWebPlayer) ChannelId.APP else ChannelId.PADS
                    onUpdateChannel(id) { it.copy(mute = !it.mute) }
                },
                onOpenFx = {
                    val id = if (state.easyShowWebPlayer) ChannelId.APP else ChannelId.PADS
                    onOpenChannelFx(id, FxTab.INPUT)
                },
                onResetClip = onResetClips,
                modifier = Modifier
                    .width(98.dp)
                    .fillMaxHeight()
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                EasyCenterDeck(
                    state = state,
                    masterMeter = masterMeter,
                    landscape = true,
                    compactHeight = false,
                    onToggleEasyWebPlayer = onToggleEasyWebPlayer,
                    onToggleAppCapture = onToggleAppCapture,
                    onPickBgmFile = onPickBgmFile,
                    onToggleBgmPlay = onToggleBgmPlay,
                    onTriggerControlKey = onTriggerControlKey,
                    onCycleControlKeyColor = onCycleControlKeyColor,
                    modifier = Modifier.fillMaxWidth()
                )
                if (state.easyShowWebPlayer) {
                    EmbeddedWebPlayer(
                        url = state.webUrl,
                        navSeq = state.webNavSeq,
                        desktopMode = state.webDesktopMode,
                        webViewHolder = webViewHolder,
                        enableWebView = enableWebView,
                        onUrlChanged = {},
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .testTag("easy_web_player")
                    )
                } else {
                    EasyQuickPadsGrid(
                        state = state,
                        onPadDown = onPadDown,
                        onPadUp = onPadUp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    )
                }
            }

            EasyCompactChannel(
                title = "MASTER",
                ch = masterCh,
                meter = masterMeter,
                accent = MixDeckColors.AccentAmber,
                compact = isShortLandscape,
                extraToggleLabel = null,
                extraToggleActive = false,
                onExtraToggle = {},
                onFader = { db -> onUpdateChannel(ChannelId.MASTER) { it.copy(faderDb = db) } },
                onMute = { onUpdateChannel(ChannelId.MASTER) { it.copy(mute = !it.mute) } },
                onOpenFx = { onOpenChannelFx(ChannelId.MASTER, FxTab.DYN) },
                onResetClip = onResetClips,
                modifier = Modifier
                    .width(104.dp)
                    .fillMaxHeight()
            )
        }
    } else {
        val channelRowHeight = if (isCompactHeight) 280.dp else 318.dp
        val centerAreaHeight = if (state.easyShowWebPlayer) 210.dp else if (isCompactHeight) 140.dp else 160.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MixDeckColors.ConsoleGround)
                .verticalScroll(rememberScrollState())
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            EasyCenterDeck(
                state = state,
                masterMeter = masterMeter,
                landscape = false,
                compactHeight = isCompactHeight,
                onToggleEasyWebPlayer = onToggleEasyWebPlayer,
                onToggleAppCapture = onToggleAppCapture,
                onPickBgmFile = onPickBgmFile,
                onToggleBgmPlay = onToggleBgmPlay,
                onTriggerControlKey = onTriggerControlKey,
                onCycleControlKeyColor = onCycleControlKeyColor,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(channelRowHeight),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                EasyCompactChannel(
                    title = "MIC",
                    ch = micCh,
                    meter = micMeter,
                    accent = MixDeckColors.SoloCyan,
                    compact = false,
                    extraToggleLabel = if (state.micMonitorEnabled) "MON" else "NO MON",
                    extraToggleActive = state.micMonitorEnabled,
                    onExtraToggle = onToggleMicMonitor,
                    onFader = { db -> onUpdateChannel(ChannelId.MIC) { it.copy(faderDb = db) } },
                    onMute = { onUpdateChannel(ChannelId.MIC) { it.copy(mute = !it.mute) } },
                    onOpenFx = { onOpenChannelFx(ChannelId.MIC, FxTab.DYN) },
                    onResetClip = onResetClips,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
                EasyCompactChannel(
                    title = if (state.easyShowWebPlayer) "APP" else "PADS",
                    ch = if (state.easyShowWebPlayer) appCh else padsCh,
                    meter = if (state.easyShowWebPlayer) appMeter else padsMeter,
                    accent = MixDeckColors.SoloCyan,
                    compact = false,
                    extraToggleLabel = if (state.easyShowWebPlayer) {
                        if (state.appCaptureRunning) "CAP ON" else "CAP"
                    } else null,
                    extraToggleActive = state.appCaptureRunning,
                    onExtraToggle = onToggleAppCapture,
                    onFader = { db ->
                        val id = if (state.easyShowWebPlayer) ChannelId.APP else ChannelId.PADS
                        onUpdateChannel(id) { it.copy(faderDb = db) }
                    },
                    onMute = {
                        val id = if (state.easyShowWebPlayer) ChannelId.APP else ChannelId.PADS
                        onUpdateChannel(id) { it.copy(mute = !it.mute) }
                    },
                    onOpenFx = {
                        val id = if (state.easyShowWebPlayer) ChannelId.APP else ChannelId.PADS
                        onOpenChannelFx(id, FxTab.INPUT)
                    },
                    onResetClip = onResetClips,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
                EasyCompactChannel(
                    title = "MASTER",
                    ch = masterCh,
                    meter = masterMeter,
                    accent = MixDeckColors.AccentAmber,
                    compact = false,
                    extraToggleLabel = null,
                    extraToggleActive = false,
                    onExtraToggle = {},
                    onFader = { db -> onUpdateChannel(ChannelId.MASTER) { it.copy(faderDb = db) } },
                    onMute = { onUpdateChannel(ChannelId.MASTER) { it.copy(mute = !it.mute) } },
                    onOpenFx = { onOpenChannelFx(ChannelId.MASTER, FxTab.DYN) },
                    onResetClip = onResetClips,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
            }

            if (state.easyShowWebPlayer) {
                EmbeddedWebPlayer(
                    url = state.webUrl,
                    navSeq = state.webNavSeq,
                    desktopMode = state.webDesktopMode,
                    webViewHolder = webViewHolder,
                    enableWebView = enableWebView,
                    onUrlChanged = {},
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(centerAreaHeight)
                        .testTag("easy_web_player")
                )
            } else {
                EasyQuickPadsGrid(
                    state = state,
                    onPadDown = onPadDown,
                    onPadUp = onPadUp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(centerAreaHeight)
                )
            }
        }
    }
}

@Composable
private fun EasyCompactChannel(
    title: String,
    ch: ChannelState,
    meter: ChannelMeterData,
    accent: Color,
    compact: Boolean,
    extraToggleLabel: String?,
    extraToggleActive: Boolean,
    onExtraToggle: () -> Unit,
    onFader: (Float) -> Unit,
    onMute: () -> Unit,
    onOpenFx: () -> Unit,
    onResetClip: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MixDeckColors.StripSurface,
        border = BorderStroke(1.dp, MixDeckColors.ControlBorder),
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
    ) {
        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(if (compact) 4.dp else 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (compact) 3.dp else 4.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (compact) 26.dp else 32.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, fontWeight = FontWeight.ExtraBold, fontSize = 11.sp, maxLines = 1, softWrap = false)
                IconButton(onClick = onOpenFx, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Rounded.Tune, contentDescription = "FX $title", tint = MixDeckColors.AccentAmber, modifier = Modifier.size(15.dp))
                }
            }

            if (extraToggleLabel != null) {
                TactileToggleButton(
                    label = extraToggleLabel,
                    active = extraToggleActive,
                    activeBg = MixDeckColors.SoloCyan,
                    activeFg = MixDeckColors.ConsoleGround,
                    onClick = onExtraToggle,
                    modifier = Modifier.fillMaxWidth(),
                    minHeight = if (compact) 30.dp else 36.dp
                )
            }

            TactileToggleButton(
                label = if (ch.mute) "MUTED" else "MUTE",
                active = ch.mute,
                activeBg = MixDeckColors.MuteRed,
                activeFg = Color.White,
                onClick = onMute,
                modifier = Modifier.fillMaxWidth(),
                minHeight = if (compact) 32.dp else 40.dp
            )

            VerticalFaderAndMeter(
                faderDb = ch.faderDb,
                meter = meter,
                accentColor = accent,
                onFaderChange = onFader,
                onResetClip = onResetClip,
                faderTestTag = "easy_fader_$title",
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )

            Text(
                text = "${MixerMath.formatDb(ch.faderDb)} dB",
                style = TabularReadoutStyle.copy(fontSize = 10.sp),
                maxLines = 1,
                softWrap = false
            )
        }
        }
    }
}

@Composable
private fun EasyCenterDeck(
    state: MixerUiState,
    masterMeter: ChannelMeterData,
    landscape: Boolean,
    compactHeight: Boolean,
    onToggleEasyWebPlayer: () -> Unit,
    onToggleAppCapture: () -> Unit,
    onPickBgmFile: () -> Unit,
    onToggleBgmPlay: () -> Unit,
    onTriggerControlKey: (String) -> Unit,
    onCycleControlKeyColor: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val micCh = state.channels[ChannelId.MIC.index]
    val btnHeight = if (landscape) 36.dp else if (compactHeight) 40.dp else 44.dp

    Surface(
        color = MixDeckColors.ChassisSurface,
        border = BorderStroke(1.dp, MixDeckColors.ControlBorder),
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
    ) {
        CompositionLocalProvider(
            LocalMinimumInteractiveComponentSize provides if (landscape || compactHeight) Dp.Unspecified else 48.dp
        ) {
        Column(
            modifier = Modifier.padding(if (landscape) 7.dp else if (compactHeight) 8.dp else 10.dp),
            verticalArrangement = Arrangement.spacedBy(if (landscape || compactHeight) 6.dp else 8.dp)
        ) {
            if (landscape) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    TactileToggleButton(
                        label = if (state.easyShowWebPlayer) "Pads" else "Web",
                        active = state.easyShowWebPlayer,
                        activeBg = MixDeckColors.AccentAmber,
                        activeFg = MixDeckColors.ConsoleGround,
                        onClick = onToggleEasyWebPlayer,
                        minHeight = btnHeight,
                        modifier = Modifier.testTag("btn_easy_mode_switch")
                    )

                    TactileToggleButton(
                        label = if (state.appCaptureRunning) "CAP ON" else "CAP",
                        active = state.appCaptureRunning,
                        activeBg = MixDeckColors.MeterGreen,
                        activeFg = MixDeckColors.ConsoleGround,
                        onClick = onToggleAppCapture,
                        minHeight = btnHeight
                    )

                    Button(
                        onClick = onPickBgmFile,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MixDeckColors.StripSurface,
                            contentColor = MixDeckColors.TextPrimary
                        ),
                        border = BorderStroke(1.dp, MixDeckColors.ControlBorder),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier.height(btnHeight)
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("BGM", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }

                    Column(modifier = Modifier.weight(1f).testTag("easy_bgm_title")) {
                        Text(
                            text = if (state.bgm.hasTrack) state.bgm.trackName else "No BGM",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "M ${MixerMath.formatDb(MixerMath.linearToDb(maxOf(masterMeter.peakL, masterMeter.peakR)))} dB",
                            style = TabularReadoutStyle.copy(fontSize = 10.sp, color = MixDeckColors.TextSecondary),
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    StereoLedBar(
                        peakL = masterMeter.peakL,
                        peakR = masterMeter.peakR,
                        holdL = masterMeter.holdL,
                        holdR = masterMeter.holdR,
                        modifier = Modifier
                            .width(14.dp)
                            .height(28.dp),
                        segments = 10
                    )

                    Button(
                        onClick = onToggleBgmPlay,
                        enabled = state.bgm.hasTrack,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (state.bgm.isPlaying) MixDeckColors.AccentAmber else MixDeckColors.StripSurface,
                            contentColor = if (state.bgm.isPlaying) MixDeckColors.ConsoleGround else MixDeckColors.TextPrimary
                        ),
                        border = BorderStroke(1.dp, MixDeckColors.ControlBorder),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier.height(btnHeight)
                    ) {
                        Icon(
                            if (state.bgm.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = "Play/Pause BGM"
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TactileToggleButton(
                        label = if (state.easyShowWebPlayer) "Pads" else "Web",
                        active = state.easyShowWebPlayer,
                        activeBg = MixDeckColors.AccentAmber,
                        activeFg = MixDeckColors.ConsoleGround,
                        onClick = onToggleEasyWebPlayer,
                        minHeight = btnHeight,
                        modifier = Modifier.testTag("btn_easy_mode_switch")
                    )

                    TactileToggleButton(
                        label = if (state.appCaptureRunning) "CAP ON" else "CAP",
                        active = state.appCaptureRunning,
                        activeBg = MixDeckColors.MeterGreen,
                        activeFg = MixDeckColors.ConsoleGround,
                        onClick = onToggleAppCapture,
                        minHeight = btnHeight
                    )

                    Spacer(Modifier.weight(1f))

                    Text(
                        text = "M ${MixerMath.formatDb(MixerMath.linearToDb(maxOf(masterMeter.peakL, masterMeter.peakR)))} dB",
                        style = TabularReadoutStyle.copy(fontSize = 11.sp, color = MixDeckColors.TextSecondary),
                        maxLines = 1,
                        softWrap = false
                    )

                    StereoLedBar(
                        peakL = masterMeter.peakL,
                        peakR = masterMeter.peakR,
                        holdL = masterMeter.holdL,
                        holdR = masterMeter.holdR,
                        modifier = Modifier
                            .width(14.dp)
                            .height(34.dp),
                        segments = 10
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Button(
                        onClick = onPickBgmFile,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MixDeckColors.StripSurface,
                            contentColor = MixDeckColors.TextPrimary
                        ),
                        border = BorderStroke(1.dp, MixDeckColors.ControlBorder),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier.height(btnHeight)
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("BGM", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }

                    Text(
                        text = if (state.bgm.hasTrack) state.bgm.trackName else "No BGM loaded",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (state.bgm.hasTrack) MixDeckColors.TextPrimary else MixDeckColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("easy_bgm_title")
                    )

                    Button(
                        onClick = onToggleBgmPlay,
                        enabled = state.bgm.hasTrack,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (state.bgm.isPlaying) MixDeckColors.AccentAmber else MixDeckColors.StripSurface,
                            contentColor = if (state.bgm.isPlaying) MixDeckColors.ConsoleGround else MixDeckColors.TextPrimary
                        ),
                        border = BorderStroke(1.dp, MixDeckColors.ControlBorder),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier.height(btnHeight)
                    ) {
                        Icon(
                            if (state.bgm.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = "Play/Pause BGM"
                        )
                    }
                }
            }

            if (landscape) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    state.controlKeys.forEach { key ->
                        val isActive = isControlKeyActive(key.id, micCh, state.bgm.ducked)
                        EasyControlKeyButton(
                            key = key,
                            active = isActive,
                            compact = true,
                            onPress = { onTriggerControlKey(key.id) },
                            onCycleColor = { onCycleControlKeyColor(key.id) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (r in 0 until 2) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            for (c in 0 until 2) {
                                val key = state.controlKeys[r * 2 + c]
                                val isActive = isControlKeyActive(key.id, micCh, state.bgm.ducked)
                                EasyControlKeyButton(
                                    key = key,
                                    active = isActive,
                                    compact = false,
                                    onPress = { onTriggerControlKey(key.id) },
                                    onCycleColor = { onCycleControlKeyColor(key.id) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }
        }
    }
}

private fun isControlKeyActive(keyId: String, micCh: ChannelState, bgmDucked: Boolean): Boolean = when (keyId) {
    "mic_reverb" -> micCh.reverbEnabled
    "mic_gate" -> micCh.gateEnabled
    "duck_bgm" -> bgmDucked
    "mute_mic" -> micCh.mute
    else -> false
}

@Composable
private fun EasyControlKeyButton(
    key: ControlKeyConfig,
    active: Boolean,
    compact: Boolean,
    onPress: () -> Unit,
    onCycleColor: () -> Unit,
    modifier: Modifier = Modifier
) {
    val preset = PadColorPreset.fromId(key.colorId)
    val accent = Color(preset.bgHex)
    val bg = if (active) MixDeckColors.StripRaised else MixDeckColors.StripSurface

    Surface(
        onClick = onPress,
        color = bg,
        contentColor = MixDeckColors.TextPrimary,
        border = BorderStroke(1.5.dp, if (active) Color.White else accent),
        shape = RoundedCornerShape(8.dp),
        modifier = modifier
            .height(if (compact) 40.dp else 46.dp)
            .testTag("control_key_${key.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = key.label,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = if (active) MixDeckColors.AmberText else MixDeckColors.TextPrimary,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onCycleColor,
                modifier = Modifier.size(28.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Palette,
                    contentDescription = "Change ${key.label} color",
                    tint = accent,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
private fun EasyQuickPadsGrid(
    state: MixerUiState,
    onPadDown: (Int) -> Unit,
    onPadUp: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val quickPads = state.pads.take(8)
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        for (row in 0 until 2) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                for (col in 0 until 4) {
                    val pad = quickPads[row * 4 + col]
                    val preset = PadColorPreset.fromId(pad.colorId)
                    val accent = Color(preset.bgHex)
                    val isPlaying = ((state.telemetry.activePadsMask ushr pad.index) and 1L) == 1L
                    val bg = if (isPlaying) MixDeckColors.StripRaised else MixDeckColors.ChassisSurface
                    val border = when {
                        isPlaying -> Color.White
                        pad.hasAudio -> MixDeckColors.ControlBorder
                        else -> MixDeckColors.WellBorder
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .testTag("easy_pad_${pad.index}")
                            .clip(RoundedCornerShape(10.dp))
                            .background(bg)
                            .border(
                                width = if (isPlaying) 2.dp else 1.5.dp,
                                color = border,
                                shape = RoundedCornerShape(10.dp)
                            )
                            .pointerInput(pad.index) {
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false)
                                    onPadDown(pad.index)
                                    waitForUpOrCancellation()
                                    onPadUp(pad.index)
                                }
                            }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(24.dp)
                                    .height(3.5.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(if (pad.hasAudio) accent else accent.copy(alpha = 0.4f))
                            )
                            Text(
                                text = pad.label.ifBlank { "Pad ${pad.index + 1}" },
                                color = if (pad.hasAudio) MixDeckColors.TextPrimary else MixDeckColors.TextSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
