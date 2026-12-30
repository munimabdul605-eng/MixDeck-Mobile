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
        isCompactPhone -> 86.dp
        isWide -> 114.dp
        else -> 94.dp
    }

    val allChannels = state.channels
    val inputChannels = allChannels.filter { it.id != ChannelId.MASTER }
    val masterChannel = allChannels.first { it.id == ChannelId.MASTER }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MixDeckColors.ConsoleGround)
            .padding(horizontal = 8.dp, vertical = if (isShortLandscape) 4.dp else 8.dp),
        verticalArrangement = Arrangement.spacedBy(if (isShortLandscape) 4.dp else 8.dp)
    ) {
        if (isShortLandscape) {
            // Merge quick actions and BGM into one sleek 38dp row so landscape faders stay tall
            BgmAndQuickLandscapeBar(
                bgm = state.bgm,
                activePresetName = state.activePresetName,
                micMonitorEnabled = state.micMonitorEnabled,
                appCaptureRunning = state.appCaptureRunning,
                onOpenPresets = onOpenPresets,
                onToggleMicMonitor = onToggleMicMonitor,
                onToggleAppCapture = onToggleAppCapture,
                onResetClips = onResetClips,
                onPickBgmFile = onPickBgmFile,
                onTogglePlay = onToggleBgmPlay,
                onToggleLoop = onToggleBgmLoop
            )
        } else {
            QuickActionStrip(
                activePresetName = state.activePresetName,
                micMonitorEnabled = state.micMonitorEnabled,
                appCaptureRunning = state.appCaptureRunning,
                isShortLandscape = false,
                onOpenPresets = onOpenPresets,
                onToggleMicMonitor = onToggleMicMonitor,
                onToggleAppCapture = onToggleAppCapture,
                onResetClips = onResetClips
            )
        }

        if (fitAllWithoutScroll) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                allChannels.forEach { ch ->
                    val meter = state.telemetry.channels.getOrElse(ch.id.index) { ChannelMeterData() }
                    ChannelStripCard(
                        channel = ch,
                        meter = meter,
                        stripWidth = null,
                        isMaster = ch.id == ChannelId.MASTER,
                        isShortLandscape = isShortLandscape,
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
                    onUpdate = { fn -> onUpdateChannel(ChannelId.MASTER, fn) },
                    onOpenFx = { tab -> onOpenChannelFx(ChannelId.MASTER, tab) },
                    onResetClip = onResetClips,
                    modifier = Modifier.fillMaxHeight()
                )
            }
        }

        // Web-style Bottom BGM Dock (portrait & tall screens)
        if (!isShortLandscape) {
            BgmTransportBar(
                bgm = state.bgm,
                importStatus = state.importStatus,
                isShortLandscape = false,
                onPickBgmFile = onPickBgmFile,
                onTogglePlay = onToggleBgmPlay,
                onToggleLoop = onToggleBgmLoop,
                onSeek = onSeekBgm
            )
        }
    }
}

@Composable
private fun BgmAndQuickLandscapeBar(
    bgm: BgmState,
    activePresetName: String,
    micMonitorEnabled: Boolean,
    appCaptureRunning: Boolean,
    onOpenPresets: () -> Unit,
    onToggleMicMonitor: () -> Unit,
    onToggleAppCapture: () -> Unit,
    onResetClips: () -> Unit,
    onPickBgmFile: () -> Unit,
    onTogglePlay: () -> Unit,
    onToggleLoop: () -> Unit
) {
    Surface(
        color = MixDeckColors.ChassisSurface,
        border = BorderStroke(1.dp, MixDeckColors.ControlBorder),
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("bgm_transport_bar")
    ) {
        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Button(
                    onClick = onOpenPresets,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MixDeckColors.StripSurface,
                        contentColor = MixDeckColors.AmberText
                    ),
                    border = BorderStroke(1.dp, MixDeckColors.AccentAmber),
                    shape = RoundedCornerShape(6.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier
                        .height(30.dp)
                        .testTag("btn_open_presets")
                ) {
                    Text(
                        text = if (activePresetName == "Default") "Presets" else activePresetName,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                TactileToggleButton(
                    label = if (micMonitorEnabled) "MON" else "NO MON",
                    active = micMonitorEnabled,
                    activeBg = MixDeckColors.SoloCyan.copy(alpha = 0.2f),
                    activeFg = MixDeckColors.SoloCyan,
                    onClick = onToggleMicMonitor,
                    minHeight = 30.dp
                )
                TactileToggleButton(
                    label = if (appCaptureRunning) "CAP ON" else "CAP",
                    active = appCaptureRunning,
                    activeBg = MixDeckColors.MeterGreen.copy(alpha = 0.2f),
                    activeFg = MixDeckColors.MeterGreen,
                    onClick = onToggleAppCapture,
                    minHeight = 30.dp
                )
                TactileToggleButton(
                    label = "Reset",
                    active = false,
                    activeBg = MixDeckColors.StripRaised,
                    activeFg = MixDeckColors.TextPrimary,
                    onClick = onResetClips,
                    minHeight = 30.dp
                )

                Button(
                    onClick = onPickBgmFile,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MixDeckColors.StripSurface,
                        contentColor = MixDeckColors.TextPrimary
                    ),
                    border = BorderStroke(1.dp, MixDeckColors.BorderBright),
                    shape = RoundedCornerShape(6.dp),
                    contentPadding = PaddingValues(horizontal = 7.dp),
                    modifier = Modifier.height(30.dp)
                ) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("BGM", fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }

                Text(
                    text = if (bgm.hasTrack) bgm.trackName else "No BGM",
                    fontSize = 11.sp,
                    color = MixDeckColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                Button(
                    onClick = onTogglePlay,
                    enabled = bgm.hasTrack,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (bgm.isPlaying) MixDeckColors.AccentAmber else MixDeckColors.StripSurface,
                        contentColor = if (bgm.isPlaying) MixDeckColors.ConsoleGround else MixDeckColors.TextPrimary,
                        disabledContainerColor = MixDeckColors.StripSurface.copy(alpha = 0.55f),
                        disabledContentColor = MixDeckColors.TextMuted
                    ),
                    border = BorderStroke(1.dp, MixDeckColors.BorderBright),
                    shape = RoundedCornerShape(6.dp),
                    contentPadding = PaddingValues(horizontal = 7.dp),
                    modifier = Modifier.height(30.dp)
                ) {
                    Icon(
                        imageVector = if (bgm.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (bgm.isPlaying) "Pause BGM" else "Play BGM",
                        modifier = Modifier.size(14.dp)
                    )
                }

                TactileToggleButton(
                    label = "LOOP",
                    active = bgm.isLooping,
                    activeBg = MixDeckColors.AccentAmber.copy(alpha = 0.18f),
                    activeFg = MixDeckColors.AmberText,
                    onClick = onToggleLoop,
                    minHeight = 30.dp
                )
            }
        }
    }
}

@Composable
private fun QuickActionStrip(
    activePresetName: String,
    micMonitorEnabled: Boolean,
    appCaptureRunning: Boolean,
    isShortLandscape: Boolean,
    onOpenPresets: () -> Unit,
    onToggleMicMonitor: () -> Unit,
    onToggleAppCapture: () -> Unit,
    onResetClips: () -> Unit
) {
    val btnHeight = if (isShortLandscape) 32.dp else 38.dp
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = onOpenPresets,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MixDeckColors.ChassisSurface,
                    contentColor = MixDeckColors.AmberText
                ),
                border = BorderStroke(1.dp, MixDeckColors.AccentAmber),
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 10.dp),
                modifier = Modifier
                    .height(btnHeight)
                    .testTag("btn_open_presets")
            ) {
                Text(
                    text = "Presets: $activePresetName",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }

            TactileToggleButton(
                label = if (micMonitorEnabled) "MON ON" else "NO MON",
                active = micMonitorEnabled,
                activeBg = MixDeckColors.SoloCyan.copy(alpha = 0.2f),
                activeFg = MixDeckColors.SoloCyan,
                onClick = onToggleMicMonitor,
                minHeight = btnHeight
            )

            TactileToggleButton(
                label = if (appCaptureRunning) "CAP ON" else "CAP OFF",
                active = appCaptureRunning,
                activeBg = MixDeckColors.MeterGreen.copy(alpha = 0.2f),
                activeFg = MixDeckColors.MeterGreen,
                onClick = onToggleAppCapture,
                minHeight = btnHeight
            )

            TactileToggleButton(
                label = "Reset Clip",
                active = false,
                activeBg = MixDeckColors.StripRaised,
                activeFg = MixDeckColors.TextPrimary,
                onClick = onResetClips,
                minHeight = btnHeight
            )
        }
    }
}

@Composable
private fun BgmTransportBar(
    bgm: BgmState,
    importStatus: ImportStatus,
    isShortLandscape: Boolean,
    onPickBgmFile: () -> Unit,
    onTogglePlay: () -> Unit,
    onToggleLoop: () -> Unit,
    onSeek: (Float) -> Unit
) {
    val btnHeight = if (isShortLandscape) 34.dp else 40.dp
    Surface(
        color = MixDeckColors.ChassisSurface,
        border = BorderStroke(1.dp, MixDeckColors.ControlBorder),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("bgm_transport_bar")
    ) {
        CompositionLocalProvider(
            LocalMinimumInteractiveComponentSize provides if (isShortLandscape) Dp.Unspecified else 44.dp
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = if (isShortLandscape) 4.dp else 8.dp),
                verticalArrangement = Arrangement.spacedBy(if (isShortLandscape) 2.dp else 6.dp)
            ) {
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
                        border = BorderStroke(1.dp, MixDeckColors.BorderBright),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier.height(btnHeight)
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("BGM", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }

                    Text(
                        text = when (importStatus) {
                            is ImportStatus.Loading -> importStatus.targetLabel
                            else -> if (bgm.hasTrack) bgm.trackName else "Belum ada lagu BGM"
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (bgm.hasTrack) MixDeckColors.TextPrimary else MixDeckColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    if (isShortLandscape && bgm.hasTrack) {
                        Text(
                            text = "${MixerMath.formatTimeSec(bgm.positionSec)} / ${MixerMath.formatTimeSec(bgm.durationSec)}",
                            style = TabularReadoutStyle.copy(fontSize = 11.sp, color = MixDeckColors.TextSecondary),
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    Button(
                        onClick = onTogglePlay,
                        enabled = bgm.hasTrack,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (bgm.isPlaying) MixDeckColors.AccentAmber else MixDeckColors.StripSurface,
                            contentColor = if (bgm.isPlaying) MixDeckColors.ConsoleGround else MixDeckColors.TextPrimary,
                            disabledContainerColor = MixDeckColors.StripSurface.copy(alpha = 0.55f),
                            disabledContentColor = MixDeckColors.TextMuted
                        ),
                        border = BorderStroke(1.dp, MixDeckColors.BorderBright),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier.height(btnHeight)
                    ) {
                        Icon(
                            imageVector = if (bgm.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (bgm.isPlaying) "Pause BGM" else "Play BGM",
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    TactileToggleButton(
                        label = "LOOP",
                        active = bgm.isLooping,
                        activeBg = MixDeckColors.AccentAmber.copy(alpha = 0.18f),
                        activeFg = MixDeckColors.AmberText,
                        onClick = onToggleLoop,
                        minHeight = btnHeight
                    )
                }

                if (!isShortLandscape && bgm.hasTrack) {
                    val norm = if (bgm.durationSec > 0.1f) (bgm.positionSec / bgm.durationSec).coerceIn(0f, 1f) else 0f
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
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
                        Text(
                            text = "${MixerMath.formatTimeSec(bgm.positionSec)} / ${MixerMath.formatTimeSec(bgm.durationSec)}",
                            style = TabularReadoutStyle.copy(fontSize = 11.sp, color = MixDeckColors.TextSecondary),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                if (importStatus is ImportStatus.Loading) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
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
    onUpdate: ((ChannelState) -> ChannelState) -> Unit,
    onOpenFx: (FxTab) -> Unit,
    onResetClip: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accentColor = if (isMaster) MixDeckColors.AccentAmber else MixDeckColors.SoloCyan
    val cardMod = if (stripWidth != null) modifier.width(stripWidth) else modifier
    val anyFxOn = channel.denoiseEnabled || channel.gateEnabled || channel.compEnabled ||
        channel.reverbEnabled || channel.delayEnabled ||
        (channel.eqEnabled && (channel.eqLowDb != 0f || channel.eqMidDb != 0f || channel.eqHighDb != 0f))

    Surface(
        color = if (isMaster) Color(0xFF181E27) else MixDeckColors.ChassisSurface,
        border = BorderStroke(1.dp, if (isMaster) MixDeckColors.AccentAmber else MixDeckColors.ControlBorder),
        shape = RoundedCornerShape(10.dp),
        modifier = cardMod.testTag("strip_${channel.id.name}")
    ) {
        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 6.dp, vertical = if (isShortLandscape) 5.dp else 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(if (isShortLandscape) 4.dp else 6.dp)
            ) {
                // Clean Web-style Channel Title (inline in short landscape to keep fader tall)
                Surface(
                    onClick = { onOpenFx(FxTab.INPUT) },
                    color = Color.Transparent,
                    contentColor = MixDeckColors.TextPrimary,
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("strip_header_${channel.id.name}")
                ) {
                    if (isShortLandscape) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 2.dp, vertical = 1.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = channel.id.shortLabel,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 10.sp,
                                maxLines = 1,
                                softWrap = false
                            )
                            Text(
                                text = "${MixerMath.formatDb(channel.faderDb)}",
                                style = TabularReadoutStyle.copy(
                                    fontSize = 10.sp,
                                    color = if (channel.mute) MixDeckColors.MuteRed else MixDeckColors.AmberText
                                ),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    } else {
                        Column(
                            modifier = Modifier.padding(vertical = 2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = channel.id.shortLabel,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 11.sp,
                                maxLines = 1,
                                softWrap = false
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "${MixerMath.formatDb(channel.faderDb)} dB",
                                style = TabularReadoutStyle.copy(
                                    fontSize = 11.sp,
                                    color = if (channel.mute) MixDeckColors.MuteRed else MixDeckColors.AmberText
                                ),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                // Tall recessed vertical fader + twin stereo meter well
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

                // Mute / Solo row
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
                        minHeight = if (isShortLandscape) 28.dp else 36.dp,
                        modifier = Modifier.weight(1f)
                    )
                    if (!isMaster) {
                        TactileToggleButton(
                            label = "S",
                            active = channel.solo,
                            activeBg = MixDeckColors.SoloCyan,
                            activeFg = MixDeckColors.ConsoleGround,
                            onClick = { onUpdate { it.copy(solo = !it.solo) } },
                            minHeight = if (isShortLandscape) 28.dp else 36.dp,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Single clean FX button opening full ChannelFxSheet (Input/EQ/Dyn/Reverb/Delay)
                Surface(
                    onClick = { onOpenFx(FxTab.EQ) },
                    color = if (anyFxOn) MixDeckColors.StripRaised else MixDeckColors.StripSurface,
                    contentColor = if (anyFxOn) MixDeckColors.AmberText else MixDeckColors.TextPrimary,
                    border = BorderStroke(
                        1.dp,
                        if (anyFxOn) MixDeckColors.AccentAmber else MixDeckColors.BorderBright
                    ),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (isShortLandscape) 26.dp else 36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "FX",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}
