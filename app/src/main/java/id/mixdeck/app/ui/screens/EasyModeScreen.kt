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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
    onUpdateChannel: (ChannelId, (ChannelState) -> ChannelState) -> Unit,
    onOpenChannelFx: (ChannelId, FxTab) -> Unit,
    onToggleMicMonitor: () -> Unit,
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

    val micCh = state.channels[ChannelId.MIC.index]
    val padsCh = state.channels[ChannelId.PADS.index]
    val masterCh = state.channels[ChannelId.MASTER.index]

    val micMeter = state.telemetry.channels.getOrElse(ChannelId.MIC.index) { ChannelMeterData() }
    val padsMeter = state.telemetry.channels.getOrElse(ChannelId.PADS.index) { ChannelMeterData() }
    val masterMeter = state.telemetry.channels.getOrElse(ChannelId.MASTER.index) { ChannelMeterData() }

    if (isLandscapeWide) {
        // GP Mix Easy Mode landscape 3-column layout: Channels Left | Center Deck & Keys | Master + Quick Pads Right
        Row(
            modifier = Modifier
                .fillMaxSize()
                .background(MixDeckColors.ConsoleGround)
                .padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            EasyCompactChannel(
                title = "MIC",
                ch = micCh,
                meter = micMeter,
                accent = MixDeckColors.SoloCyan,
                extraToggleLabel = if (state.micMonitorEnabled) "MON ON" else "MON OFF",
                extraToggleActive = state.micMonitorEnabled,
                onExtraToggle = onToggleMicMonitor,
                onFader = { db -> onUpdateChannel(ChannelId.MIC) { it.copy(faderDb = db) } },
                onMute = { onUpdateChannel(ChannelId.MIC) { it.copy(mute = !it.mute) } },
                onOpenFx = { onOpenChannelFx(ChannelId.MIC, FxTab.EQ) },
                onResetClip = onResetClips,
                modifier = Modifier
                    .width(116.dp)
                    .fillMaxHeight()
            )

            EasyCompactChannel(
                title = "PADS",
                ch = padsCh,
                meter = padsMeter,
                accent = MixDeckColors.SoloCyan,
                extraToggleLabel = null,
                extraToggleActive = false,
                onExtraToggle = {},
                onFader = { db -> onUpdateChannel(ChannelId.PADS) { it.copy(faderDb = db) } },
                onMute = { onUpdateChannel(ChannelId.PADS) { it.copy(mute = !it.mute) } },
                onOpenFx = { onOpenChannelFx(ChannelId.PADS, FxTab.INPUT) },
                onResetClip = onResetClips,
                modifier = Modifier
                    .width(110.dp)
                    .fillMaxHeight()
            )

            // Center Stage: Master Meter + BGM Deck + Control Keys + 2x4 Quick Sample Pads
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EasyCenterDeck(
                    state = state,
                    masterMeter = masterMeter,
                    onPickBgmFile = onPickBgmFile,
                    onToggleBgmPlay = onToggleBgmPlay,
                    onTriggerControlKey = onTriggerControlKey,
                    onCycleControlKeyColor = onCycleControlKeyColor,
                    modifier = Modifier.fillMaxWidth()
                )
                EasyQuickPadsGrid(
                    state = state,
                    onPadDown = onPadDown,
                    onPadUp = onPadUp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            }

            EasyCompactChannel(
                title = "MASTER",
                ch = masterCh,
                meter = masterMeter,
                accent = MixDeckColors.AccentAmber,
                extraToggleLabel = null,
                extraToggleActive = false,
                onExtraToggle = {},
                onFader = { db -> onUpdateChannel(ChannelId.MASTER) { it.copy(faderDb = db) } },
                onMute = { onUpdateChannel(ChannelId.MASTER) { it.copy(mute = !it.mute) } },
                onOpenFx = { onOpenChannelFx(ChannelId.MASTER, FxTab.DYN) },
                onResetClip = onResetClips,
                modifier = Modifier
                    .width(116.dp)
                    .fillMaxHeight()
            )
        }
    } else {
        // Portrait reflow: stacked controls so nothing overlaps or clips
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MixDeckColors.ConsoleGround)
                .verticalScroll(rememberScrollState())
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            EasyCenterDeck(
                state = state,
                masterMeter = masterMeter,
                onPickBgmFile = onPickBgmFile,
                onToggleBgmPlay = onToggleBgmPlay,
                onTriggerControlKey = onTriggerControlKey,
                onCycleControlKeyColor = onCycleControlKeyColor,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(270.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EasyCompactChannel(
                    title = "MIC",
                    ch = micCh,
                    meter = micMeter,
                    accent = MixDeckColors.SoloCyan,
                    extraToggleLabel = if (state.micMonitorEnabled) "MON" else "NO MON",
                    extraToggleActive = state.micMonitorEnabled,
                    onExtraToggle = onToggleMicMonitor,
                    onFader = { db -> onUpdateChannel(ChannelId.MIC) { it.copy(faderDb = db) } },
                    onMute = { onUpdateChannel(ChannelId.MIC) { it.copy(mute = !it.mute) } },
                    onOpenFx = { onOpenChannelFx(ChannelId.MIC, FxTab.EQ) },
                    onResetClip = onResetClips,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
                EasyCompactChannel(
                    title = "PADS",
                    ch = padsCh,
                    meter = padsMeter,
                    accent = MixDeckColors.SoloCyan,
                    extraToggleLabel = null,
                    extraToggleActive = false,
                    onExtraToggle = {},
                    onFader = { db -> onUpdateChannel(ChannelId.PADS) { it.copy(faderDb = db) } },
                    onMute = { onUpdateChannel(ChannelId.PADS) { it.copy(mute = !it.mute) } },
                    onOpenFx = { onOpenChannelFx(ChannelId.PADS, FxTab.INPUT) },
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

            EasyQuickPadsGrid(
                state = state,
                onPadDown = onPadDown,
                onPadUp = onPadUp,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(170.dp)
            )
        }
    }
}

@Composable
private fun EasyCompactChannel(
    title: String,
    ch: ChannelState,
    meter: ChannelMeterData,
    accent: Color,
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                IconButton(onClick = onOpenFx, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.Tune, contentDescription = "FX $title", tint = MixDeckColors.AccentAmber, modifier = Modifier.size(16.dp))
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
                    minHeight = 36.dp
                )
            }

            TactileToggleButton(
                label = if (ch.mute) "MUTED" else "MUTE",
                active = ch.mute,
                activeBg = MixDeckColors.MuteRed,
                activeFg = Color.White,
                onClick = onMute,
                modifier = Modifier.fillMaxWidth(),
                minHeight = 40.dp
            )

            VerticalFaderAndMeter(
                faderDb = ch.faderDb,
                meter = meter,
                accentColor = accent,
                onFaderChange = onFader,
                onResetClip = onResetClip,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )

            Text(
                text = "${MixerMath.formatDb(ch.faderDb)} dB",
                style = TabularReadoutStyle.copy(fontSize = 11.sp)
            )
        }
    }
}

@Composable
private fun EasyCenterDeck(
    state: MixerUiState,
    masterMeter: ChannelMeterData,
    onPickBgmFile: () -> Unit,
    onToggleBgmPlay: () -> Unit,
    onTriggerControlKey: (String) -> Unit,
    onCycleControlKeyColor: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val micCh = state.channels[ChannelId.MIC.index]

    Surface(
        color = MixDeckColors.ChassisSurface,
        border = BorderStroke(1.dp, MixDeckColors.ControlBorder),
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onPickBgmFile,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MixDeckColors.StripSurface,
                        contentColor = MixDeckColors.TextPrimary
                    ),
                    border = BorderStroke(1.dp, MixDeckColors.ControlBorder),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier.height(44.dp)
                ) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Track", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (state.bgm.hasTrack) state.bgm.trackName else "No BGM selected",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (state.bgm.hasTrack) {
                            "${MixerMath.formatTimeSec(state.bgm.positionSec)} / ${MixerMath.formatTimeSec(state.bgm.durationSec)}"
                        } else {
                            "Master Peak ${MixerMath.formatDb(MixerMath.linearToDb(maxOf(masterMeter.peakL, masterMeter.peakR)))} dB"
                        },
                        style = TabularReadoutStyle.copy(fontSize = 11.sp, color = MixDeckColors.TextSecondary)
                    )
                }

                StereoLedBar(
                    peakL = masterMeter.peakL,
                    peakR = masterMeter.peakR,
                    holdL = masterMeter.holdL,
                    holdR = masterMeter.holdR,
                    modifier = Modifier
                        .width(18.dp)
                        .height(36.dp),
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
                    modifier = Modifier.height(44.dp)
                ) {
                    Icon(
                        if (state.bgm.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = "Play/Pause BGM"
                    )
                }
            }

            // 4 Customizable Control Keys
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                state.controlKeys.forEach { key ->
                    val isActive = when (key.id) {
                        "mic_reverb" -> micCh.reverbEnabled
                        "mic_gate" -> micCh.gateEnabled
                        "duck_bgm" -> state.bgm.ducked
                        "mute_mic" -> micCh.mute
                        else -> false
                    }
                    EasyControlKeyButton(
                        key = key,
                        active = isActive,
                        onPress = { onTriggerControlKey(key.id) },
                        onCycleColor = { onCycleControlKeyColor(key.id) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun EasyControlKeyButton(
    key: ControlKeyConfig,
    active: Boolean,
    onPress: () -> Unit,
    onCycleColor: () -> Unit,
    modifier: Modifier = Modifier
) {
    val preset = PadColorPreset.fromId(key.colorId)
    val bg = if (active) Color(preset.bgHex) else MixDeckColors.StripSurface
    val fg = if (active) Color(preset.fgHex) else MixDeckColors.TextPrimary

    Surface(
        onClick = onPress,
        color = bg,
        contentColor = fg,
        border = BorderStroke(1.dp, if (active) Color.White else Color(preset.bgHex)),
        shape = RoundedCornerShape(8.dp),
        modifier = modifier.height(52.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = key.label,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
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
                    tint = fg.copy(alpha = 0.85f),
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
                    val isPlaying = ((state.telemetry.activePadsMask ushr pad.index) and 1L) == 1L
                    val bg = if (pad.hasAudio) Color(preset.bgHex) else MixDeckColors.StripSurface
                    val fg = if (pad.hasAudio) Color(preset.fgHex) else MixDeckColors.TextSecondary

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(8.dp))
                            .background(bg)
                            .border(
                                width = if (isPlaying) 2.5.dp else 1.dp,
                                color = if (isPlaying) Color.White else MixDeckColors.ControlBorder,
                                shape = RoundedCornerShape(8.dp)
                            )
                            .pointerInput(pad.index) {
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false)
                                    onPadDown(pad.index)
                                    waitForUpOrCancellation()
                                    onPadUp(pad.index)
                                }
                            }
                            .padding(6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = pad.label.ifBlank { "Pad ${pad.index + 1}" },
                            color = fg,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
