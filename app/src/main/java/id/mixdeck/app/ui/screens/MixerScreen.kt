package id.mixdeck.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.mixdeck.app.model.BgmState
import id.mixdeck.app.model.ChannelId
import id.mixdeck.app.model.ChannelMeterData
import id.mixdeck.app.model.ChannelState
import id.mixdeck.app.model.FxTab
import id.mixdeck.app.model.ImportStatus
import id.mixdeck.app.model.MixerMath
import id.mixdeck.app.model.MixerUiState
import id.mixdeck.app.ui.components.TactileToggleButton
import id.mixdeck.app.ui.components.VerticalFaderAndMeter
import id.mixdeck.app.ui.theme.MixDeckColors
import id.mixdeck.app.ui.theme.TabularReadoutStyle

@Composable
fun MixerScreen(
    state: MixerUiState,
    onUpdateChannel: (ChannelId, (ChannelState) -> ChannelState) -> Unit,
    onOpenChannelFx: (ChannelId, FxTab) -> Unit,
    onOpenPresets: () -> Unit,
    onToggleMicMonitor: () -> Unit,
    onToggleAppCapture: () -> Unit,
    onResetClips: () -> Unit,
    onPickBgmFile: () -> Unit,
    onToggleBgmPlay: () -> Unit,
    onToggleBgmLoop: () -> Unit,
    onSeekBgm: (Float) -> Unit
) {
    val cfg = LocalConfiguration.current
    val isShortLandscape = cfg.screenHeightDp < 500
    val isWide = cfg.screenWidthDp >= 600
    val isCompactPhone = cfg.screenWidthDp < 360
    val fitAllWithoutScroll = isWide && cfg.screenWidthDp >= 740
    val stripWidth = when {
        isCompactPhone -> 104.dp
        isWide -> 118.dp
        else -> 112.dp
    }

    val inputChannels = state.channels.filter { it.id != ChannelId.MASTER }
    val masterChannel = state.channels.first { it.id == ChannelId.MASTER }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MixDeckColors.ConsoleGround)
            .padding(horizontal = 6.dp, vertical = if (isShortLandscape) 4.dp else 6.dp),
        verticalArrangement = Arrangement.spacedBy(if (isShortLandscape) 4.dp else 6.dp)
    ) {
        BgmTransportBar(
            bgm = state.bgm,
            activePresetName = state.activePresetName,
            importStatus = state.importStatus,
            isShortLandscape = isShortLandscape,
            micMonitorEnabled = state.micMonitorEnabled,
            appCaptureRunning = state.appCaptureRunning,
            onOpenPresets = onOpenPresets,
            onToggleMicMonitor = onToggleMicMonitor,
            onToggleAppCapture = onToggleAppCapture,
            onPickBgmFile = onPickBgmFile,
            onTogglePlay = onToggleBgmPlay,
            onToggleLoop = onToggleBgmLoop,
            onSeek = onSeekBgm
        )

        if (fitAllWithoutScroll) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                state.channels.forEach { ch ->
                    val meter = state.telemetry.channels.getOrElse(ch.id.index) { ChannelMeterData() }
                    ChannelStripCard(
                        channel = ch,
                        meter = meter,
                        stripWidth = null,
                        isMaster = ch.id == ChannelId.MASTER,
                        isShortLandscape = isShortLandscape,
                        micMonitorEnabled = state.micMonitorEnabled,
                        appCaptureRunning = state.appCaptureRunning,
                        onToggleMicMonitor = onToggleMicMonitor,
                        onToggleAppCapture = onToggleAppCapture,
                        onUpdate = { fn -> onUpdateChannel(ch.id, fn) },
                        onOpenFx = { tab -> onOpenChannelFx(ch.id, tab) },
                        onResetClip = onResetClips,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    inputChannels.forEach { ch ->
                        val meter = state.telemetry.channels.getOrElse(ch.id.index) { ChannelMeterData() }
                        ChannelStripCard(
                            channel = ch,
                            meter = meter,
                            stripWidth = stripWidth,
                            isMaster = false,
                            isShortLandscape = isShortLandscape,
                            micMonitorEnabled = state.micMonitorEnabled,
                            appCaptureRunning = state.appCaptureRunning,
                            onToggleMicMonitor = onToggleMicMonitor,
                            onToggleAppCapture = onToggleAppCapture,
                            onUpdate = { fn -> onUpdateChannel(ch.id, fn) },
                            onOpenFx = { tab -> onOpenChannelFx(ch.id, tab) },
                            onResetClip = onResetClips,
                            modifier = Modifier.fillMaxHeight()
                        )
                    }
                }

                val masterMeter = state.telemetry.channels.getOrElse(ChannelId.MASTER.index) { ChannelMeterData() }
                ChannelStripCard(
                    channel = masterChannel,
                    meter = masterMeter,
                    stripWidth = stripWidth,
                    isMaster = true,
                    isShortLandscape = isShortLandscape,
                    micMonitorEnabled = state.micMonitorEnabled,
                    appCaptureRunning = state.appCaptureRunning,
                    onToggleMicMonitor = onToggleMicMonitor,
                    onToggleAppCapture = onToggleAppCapture,
                    onUpdate = { fn -> onUpdateChannel(ChannelId.MASTER, fn) },
                    onOpenFx = { tab -> onOpenChannelFx(ChannelId.MASTER, tab) },
                    onResetClip = onResetClips,
                    modifier = Modifier.fillMaxHeight()
                )
            }
        }
    }
}

@Composable
private fun BgmTransportBar(
    bgm: BgmState,
    activePresetName: String,
    importStatus: ImportStatus,
    isShortLandscape: Boolean,
    micMonitorEnabled: Boolean,
    appCaptureRunning: Boolean,
    onOpenPresets: () -> Unit,
    onToggleMicMonitor: () -> Unit,
    onToggleAppCapture: () -> Unit,
    onPickBgmFile: () -> Unit,
    onTogglePlay: () -> Unit,
    onToggleLoop: () -> Unit,
    onSeek: (Float) -> Unit
) {
    val btnHeight = if (isShortLandscape) 34.dp else 44.dp
    Surface(
        color = MixDeckColors.ChassisSurface,
        border = BorderStroke(1.dp, MixDeckColors.ControlBorder),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("bgm_transport_bar")
    ) {
        CompositionLocalProvider(
            LocalMinimumInteractiveComponentSize provides if (isShortLandscape) Dp.Unspecified else 48.dp
        ) {
            Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = if (isShortLandscape) 4.dp else 6.dp)) {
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
                    text = when (importStatus) {
                        is ImportStatus.Loading -> importStatus.targetLabel
                        else -> if (bgm.hasTrack) bgm.trackName else "No BGM loaded"
                    },
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (bgm.hasTrack) MixDeckColors.TextPrimary else MixDeckColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                if (isShortLandscape) {
                    if (bgm.hasTrack) {
                        Text(
                            text = "${MixerMath.formatTimeSec(bgm.positionSec)}/${MixerMath.formatTimeSec(bgm.durationSec)}",
                            style = TabularReadoutStyle.copy(fontSize = 11.sp, color = MixDeckColors.TextSecondary),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    TactileToggleButton(
                        label = if (micMonitorEnabled) "MON" else "NO MON",
                        active = micMonitorEnabled,
                        activeBg = MixDeckColors.SoloCyan,
                        activeFg = MixDeckColors.ConsoleGround,
                        onClick = onToggleMicMonitor,
                        minHeight = btnHeight
                    )
                    TactileToggleButton(
                        label = if (appCaptureRunning) "CAP ON" else "CAP",
                        active = appCaptureRunning,
                        activeBg = MixDeckColors.MeterGreen,
                        activeFg = MixDeckColors.ConsoleGround,
                        onClick = onToggleAppCapture,
                        minHeight = btnHeight
                    )
                }

                TactileToggleButton(
                    label = "LOOP",
                    active = bgm.isLooping,
                    activeBg = MixDeckColors.SoloCyan,
                    activeFg = MixDeckColors.ConsoleGround,
                    onClick = onToggleLoop,
                    minHeight = btnHeight
                )

                Button(
                    onClick = onOpenPresets,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (activePresetName != "Default") MixDeckColors.AccentAmber else MixDeckColors.StripSurface,
                        contentColor = if (activePresetName != "Default") MixDeckColors.ConsoleGround else MixDeckColors.TextPrimary
                    ),
                    border = BorderStroke(
                        1.dp,
                        if (activePresetName != "Default") MixDeckColors.AccentAmber else MixDeckColors.ControlBorder
                    ),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 7.dp),
                    modifier = Modifier
                        .height(btnHeight)
                        .testTag("btn_open_presets")
                ) {
                    Text("Preset", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }

                Button(
                    onClick = onTogglePlay,
                    enabled = bgm.hasTrack,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (bgm.isPlaying) MixDeckColors.AccentAmber else MixDeckColors.StripSurface,
                        contentColor = if (bgm.isPlaying) MixDeckColors.ConsoleGround else MixDeckColors.TextPrimary,
                        disabledContainerColor = MixDeckColors.ConsoleGround,
                        disabledContentColor = MixDeckColors.TextMuted
                    ),
                    border = BorderStroke(1.dp, MixDeckColors.ControlBorder),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier.height(btnHeight)
                ) {
                    Icon(
                        imageVector = if (bgm.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (bgm.isPlaying) "Pause BGM" else "Play BGM",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (!isShortLandscape && bgm.hasTrack) {
                val norm = if (bgm.durationSec > 0.1f) (bgm.positionSec / bgm.durationSec).coerceIn(0f, 1f) else 0f
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "${MixerMath.formatTimeSec(bgm.positionSec)} / ${MixerMath.formatTimeSec(bgm.durationSec)}",
                        style = TabularReadoutStyle.copy(fontSize = 11.sp, color = MixDeckColors.TextSecondary),
                        maxLines = 1,
                        softWrap = false
                    )
                    Slider(
                        value = norm,
                        onValueChange = onSeek,
                        modifier = Modifier
                            .weight(1f)
                            .height(24.dp),
                        colors = SliderDefaults.colors(
                            thumbColor = MixDeckColors.AccentAmber,
                            activeTrackColor = MixDeckColors.AccentAmber,
                            inactiveTrackColor = MixDeckColors.ControlBorder
                        )
                    )
                }
            }

            if (importStatus is ImportStatus.Loading) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    color = MixDeckColors.AccentAmber,
                    trackColor = MixDeckColors.StripSurface
                )
            }
        }
        }
    }
}

@Composable
private fun ChannelStripCard(
    channel: ChannelState,
    meter: ChannelMeterData,
    stripWidth: Dp?,
    isMaster: Boolean,
    isShortLandscape: Boolean,
    micMonitorEnabled: Boolean,
    appCaptureRunning: Boolean,
    onToggleMicMonitor: () -> Unit,
    onToggleAppCapture: () -> Unit,
    onUpdate: ((ChannelState) -> ChannelState) -> Unit,
    onOpenFx: (FxTab) -> Unit,
    onResetClip: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accentColor = if (isMaster) MixDeckColors.AccentAmber else MixDeckColors.SoloCyan
    val cardMod = if (stripWidth != null) modifier.width(stripWidth) else modifier

    val eqActive = channel.eqEnabled && (channel.eqLowDb != 0f || channel.eqMidDb != 0f || channel.eqHighDb != 0f)
    val dynActive = channel.denoiseEnabled || channel.gateEnabled || channel.compEnabled
    val fxActive = channel.reverbEnabled || channel.delayEnabled

    Surface(
        color = MixDeckColors.StripSurface,
        border = BorderStroke(1.dp, if (isMaster) MixDeckColors.AccentAmber else MixDeckColors.ControlBorder),
        shape = RoundedCornerShape(10.dp),
        modifier = cardMod.testTag("strip_${channel.id.name}")
    ) {
        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(if (isShortLandscape) 4.dp else 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (isShortLandscape) 3.dp else 4.dp)
        ) {
            Surface(
                onClick = { onOpenFx(FxTab.INPUT) },
                color = if (isMaster) MixDeckColors.AccentAmber else MixDeckColors.ChassisSurface,
                contentColor = if (isMaster) MixDeckColors.ConsoleGround else MixDeckColors.TextPrimary,
                border = BorderStroke(1.dp, if (isMaster) MixDeckColors.AccentAmber else MixDeckColors.ControlBorder),
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (isShortLandscape) 30.dp else 40.dp)
                    .testTag("strip_header_${channel.id.name}")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = channel.id.shortLabel,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 11.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = "Configure ${channel.id.fullName}",
                        modifier = Modifier.size(15.dp)
                    )
                }
            }

            if (!isShortLandscape) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "G ${MixerMath.formatDb(channel.gainDb)}",
                        style = TabularReadoutStyle.copy(fontSize = 10.sp, color = MixDeckColors.TextSecondary),
                        maxLines = 1,
                        softWrap = false
                    )
                    when (channel.id) {
                        ChannelId.MIC -> {
                            Surface(
                                onClick = onToggleMicMonitor,
                                color = if (micMonitorEnabled) MixDeckColors.SoloCyan else MixDeckColors.ChassisSurface,
                                contentColor = if (micMonitorEnabled) MixDeckColors.ConsoleGround else MixDeckColors.TextSecondary,
                                border = BorderStroke(1.dp, MixDeckColors.ControlBorder),
                                shape = RoundedCornerShape(4.dp)
                            ) {
                                Text(
                                    text = if (micMonitorEnabled) "MON" else "NO MON",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                )
                            }
                        }
                        ChannelId.APP -> {
                            Surface(
                                onClick = onToggleAppCapture,
                                color = if (appCaptureRunning) MixDeckColors.MeterGreen else MixDeckColors.ChassisSurface,
                                contentColor = if (appCaptureRunning) MixDeckColors.ConsoleGround else MixDeckColors.TextSecondary,
                                border = BorderStroke(1.dp, MixDeckColors.ControlBorder),
                                shape = RoundedCornerShape(4.dp)
                            ) {
                                Text(
                                    text = if (appCaptureRunning) "CAP ON" else "CAP",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                )
                            }
                        }
                        else -> {
                            Text(
                                text = if (channel.hpfEnabled) "HPF" else "FLAT",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (channel.hpfEnabled) MixDeckColors.AccentAmber else MixDeckColors.TextMuted,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                FxSlotChip("EQ", eqActive, isShortLandscape, Modifier.weight(1f)) { onOpenFx(FxTab.EQ) }
                FxSlotChip("DYN", dynActive, isShortLandscape, Modifier.weight(1f)) { onOpenFx(FxTab.DYN) }
                FxSlotChip("FX", fxActive, isShortLandscape, Modifier.weight(1f)) { onOpenFx(FxTab.FX) }
            }

            if (!isShortLandscape) {
                if (channel.id.index <= ChannelId.APP.index) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Surface(
                            onClick = { onUpdate { it.copy(sendPreFader = !it.sendPreFader) } },
                            color = MixDeckColors.ChassisSurface,
                            border = BorderStroke(1.dp, MixDeckColors.ControlBorder),
                            shape = RoundedCornerShape(4.dp),
                            modifier = Modifier.height(26.dp)
                        ) {
                            Box(Modifier.padding(horizontal = 4.dp), contentAlignment = Alignment.Center) {
                                Text(
                                    text = if (channel.sendPreFader) "PRE" else "PST",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (channel.sendPreFader) MixDeckColors.SoloCyan else MixDeckColors.TextSecondary,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                        Slider(
                            value = channel.sendLevel,
                            onValueChange = { v -> onUpdate { it.copy(sendLevel = v) } },
                            valueRange = 0f..1f,
                            modifier = Modifier
                                .weight(1f)
                                .height(22.dp),
                            colors = SliderDefaults.colors(
                                thumbColor = MixDeckColors.SoloCyan,
                                activeTrackColor = MixDeckColors.SoloCyan,
                                inactiveTrackColor = MixDeckColors.ControlBorder
                            )
                        )
                    }
                }

                if (!isMaster) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = when {
                                channel.pan < -0.08f -> "L${(-channel.pan * 100).toInt()}"
                                channel.pan > 0.08f -> "R${(channel.pan * 100).toInt()}"
                                else -> "C"
                            },
                            style = TabularReadoutStyle.copy(fontSize = 10.sp, color = MixDeckColors.TextSecondary),
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.width(26.dp)
                        )
                        Slider(
                            value = channel.pan,
                            onValueChange = { v -> onUpdate { it.copy(pan = v) } },
                            valueRange = -1f..1f,
                            modifier = Modifier
                                .weight(1f)
                                .height(22.dp),
                            colors = SliderDefaults.colors(
                                thumbColor = MixDeckColors.TextPrimary,
                                activeTrackColor = MixDeckColors.ControlBorder,
                                inactiveTrackColor = MixDeckColors.ControlBorder
                            )
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                TactileToggleButton(
                    label = "M",
                    active = channel.mute,
                    activeBg = MixDeckColors.MuteRed,
                    activeFg = Color.White,
                    onClick = { onUpdate { it.copy(mute = !it.mute) } },
                    minHeight = if (isShortLandscape) 32.dp else 44.dp,
                    modifier = Modifier.weight(1f)
                )
                if (!isMaster) {
                    TactileToggleButton(
                        label = "S",
                        active = channel.solo,
                        activeBg = MixDeckColors.SoloCyan,
                        activeFg = MixDeckColors.ConsoleGround,
                        onClick = { onUpdate { it.copy(solo = !it.solo) } },
                        minHeight = if (isShortLandscape) 32.dp else 44.dp,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            VerticalFaderAndMeter(
                faderDb = channel.faderDb,
                meter = meter,
                accentColor = accentColor,
                onFaderChange = { db -> onUpdate { it.copy(faderDb = db) } },
                onResetClip = onResetClip,
                faderTestTag = "fader_${channel.id.name}",
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(4.dp))
                    .background(MixDeckColors.ConsoleGround)
                    .padding(vertical = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "${MixerMath.formatDb(channel.faderDb)} dB",
                    style = TabularReadoutStyle.copy(
                        fontSize = 10.sp,
                        color = if (channel.mute) MixDeckColors.MuteRed else MixDeckColors.TextPrimary
                    ),
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
        }
    }
}

@Composable
private fun FxSlotChip(
    label: String,
    active: Boolean,
    compact: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = if (active) MixDeckColors.AccentAmber else MixDeckColors.ChassisSurface,
        contentColor = if (active) MixDeckColors.ConsoleGround else MixDeckColors.TextSecondary,
        border = BorderStroke(1.dp, if (active) MixDeckColors.AccentAmber else MixDeckColors.ControlBorder),
        shape = RoundedCornerShape(4.dp),
        modifier = modifier.height(if (compact) 24.dp else 32.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
