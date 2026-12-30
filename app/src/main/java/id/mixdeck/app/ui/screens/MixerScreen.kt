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
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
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
    onResetClips: () -> Unit,
    onPickBgmFile: () -> Unit,
    onToggleBgmPlay: () -> Unit,
    onToggleBgmLoop: () -> Unit,
    onSeekBgm: (Float) -> Unit
) {
    val cfg = LocalConfiguration.current
    val isWide = cfg.screenWidthDp >= 640
    val stripWidth = if (isWide) 120.dp else 104.dp

    val inputChannels = state.channels.filter { it.id != ChannelId.MASTER }
    val masterChannel = state.channels.first { it.id == ChannelId.MASTER }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MixDeckColors.ConsoleGround)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        BgmTransportBar(
            bgm = state.bgm,
            importStatus = state.importStatus,
            onPickBgmFile = onPickBgmFile,
            onTogglePlay = onToggleBgmPlay,
            onToggleLoop = onToggleBgmLoop,
            onSeek = onSeekBgm
        )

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
                        onUpdate = { fn -> onUpdateChannel(ch.id, fn) },
                        onOpenFx = { tab -> onOpenChannelFx(ch.id, tab) },
                        onResetClip = onResetClips
                    )
                }
            }

            // Pinned Master Strip on the right
            val masterMeter = state.telemetry.channels.getOrElse(ChannelId.MASTER.index) { ChannelMeterData() }
            ChannelStripCard(
                channel = masterChannel,
                meter = masterMeter,
                stripWidth = stripWidth,
                isMaster = true,
                onUpdate = { fn -> onUpdateChannel(ChannelId.MASTER, fn) },
                onOpenFx = { tab -> onOpenChannelFx(ChannelId.MASTER, tab) },
                onResetClip = onResetClips
            )
        }
    }
}

@Composable
private fun BgmTransportBar(
    bgm: BgmState,
    importStatus: ImportStatus,
    onPickBgmFile: () -> Unit,
    onTogglePlay: () -> Unit,
    onToggleLoop: () -> Unit,
    onSeek: (Float) -> Unit
) {
    Surface(
        color = MixDeckColors.ChassisSurface,
        border = BorderStroke(1.dp, MixDeckColors.ControlBorder),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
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
                    Text("BGM", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when (importStatus) {
                            is ImportStatus.Loading -> importStatus.targetLabel
                            else -> if (bgm.hasTrack) bgm.trackName else "No BGM loaded (tap BGM to select audio)"
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (bgm.hasTrack) MixDeckColors.TextPrimary else MixDeckColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (bgm.hasTrack) {
                        val norm = if (bgm.durationSec > 0.1f) (bgm.positionSec / bgm.durationSec).coerceIn(0f, 1f) else 0f
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "${MixerMath.formatTimeSec(bgm.positionSec)} / ${MixerMath.formatTimeSec(bgm.durationSec)}",
                                style = TabularReadoutStyle.copy(fontSize = 11.sp, color = MixDeckColors.TextSecondary)
                            )
                            Slider(
                                value = norm,
                                onValueChange = onSeek,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(22.dp),
                                colors = SliderDefaults.colors(
                                    thumbColor = MixDeckColors.AccentAmber,
                                    activeTrackColor = MixDeckColors.AccentAmber,
                                    inactiveTrackColor = MixDeckColors.ControlBorder
                                )
                            )
                        }
                    }
                }

                TactileToggleButton(
                    label = "LOOP",
                    active = bgm.isLooping,
                    activeBg = MixDeckColors.SoloCyan,
                    activeFg = MixDeckColors.ConsoleGround,
                    onClick = onToggleLoop
                )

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
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    modifier = Modifier.height(44.dp)
                ) {
                    Icon(
                        imageVector = if (bgm.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (bgm.isPlaying) "Pause BGM" else "Play BGM",
                        modifier = Modifier.size(18.dp)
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

@Composable
private fun ChannelStripCard(
    channel: ChannelState,
    meter: ChannelMeterData,
    stripWidth: Dp,
    isMaster: Boolean,
    onUpdate: ((ChannelState) -> ChannelState) -> Unit,
    onOpenFx: (FxTab) -> Unit,
    onResetClip: () -> Unit
) {
    val accentColor = if (isMaster) MixDeckColors.AccentAmber else MixDeckColors.SoloCyan

    Surface(
        color = MixDeckColors.StripSurface,
        border = BorderStroke(1.dp, if (isMaster) MixDeckColors.AccentAmber else MixDeckColors.ControlBorder),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .width(stripWidth)
            .fillMaxHeight()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Channel Header -> Opens FX Sheet
            Surface(
                onClick = { onOpenFx(FxTab.INPUT) },
                color = if (isMaster) MixDeckColors.AccentAmber else MixDeckColors.ChassisSurface,
                contentColor = if (isMaster) MixDeckColors.ConsoleGround else MixDeckColors.TextPrimary,
                border = BorderStroke(1.dp, if (isMaster) MixDeckColors.AccentAmber else MixDeckColors.ControlBorder),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = channel.id.shortLabel,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 12.sp,
                        maxLines = 1
                    )
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = "Configure ${channel.id.fullName}",
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            // Gain & Filter summary
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "G ${MixerMath.formatDb(channel.gainDb)}",
                    style = TabularReadoutStyle.copy(fontSize = 11.sp, color = MixDeckColors.TextSecondary)
                )
                Text(
                    text = if (channel.hpfEnabled) "HPF" else "FLAT",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (channel.hpfEnabled) MixDeckColors.AccentAmber else MixDeckColors.TextMuted
                )
            }

            // Insert FX Slot Matrix (GATE / EQ / CMP / REV / DLY)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                FxSlotChip("EQ", channel.eqEnabled && (channel.eqLowDb != 0f || channel.eqMidDb != 0f || channel.eqHighDb != 0f), Modifier.weight(1f)) {
                    onOpenFx(FxTab.EQ)
                }
                FxSlotChip("CMP", channel.compEnabled, Modifier.weight(1f)) {
                    onOpenFx(FxTab.DYN)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                FxSlotChip("GATE", channel.gateEnabled, Modifier.weight(1f)) {
                    onOpenFx(FxTab.DYN)
                }
                FxSlotChip("REV", channel.reverbEnabled, Modifier.weight(1f)) {
                    onOpenFx(FxTab.FX)
                }
                FxSlotChip("DLY", channel.delayEnabled, Modifier.weight(1f)) {
                    onOpenFx(FxTab.FX)
                }
            }

            // FX Send bar (for CH 0..2)
            if (channel.id.index <= ChannelId.BGM.index) {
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
                                color = if (channel.sendPreFader) MixDeckColors.SoloCyan else MixDeckColors.TextSecondary
                            )
                        }
                    }
                    Slider(
                        value = channel.sendLevel,
                        onValueChange = { v -> onUpdate { it.copy(sendLevel = v) } },
                        valueRange = 0f..1f,
                        modifier = Modifier
                            .weight(1f)
                            .height(24.dp),
                        colors = SliderDefaults.colors(
                            thumbColor = MixDeckColors.SoloCyan,
                            activeTrackColor = MixDeckColors.SoloCyan,
                            inactiveTrackColor = MixDeckColors.ControlBorder
                        )
                    )
                }
            }

            // Pan control (channels 0..3)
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
                        modifier = Modifier.width(28.dp)
                    )
                    Slider(
                        value = channel.pan,
                        onValueChange = { v -> onUpdate { it.copy(pan = v) } },
                        valueRange = -1f..1f,
                        modifier = Modifier
                            .weight(1f)
                            .height(24.dp),
                        colors = SliderDefaults.colors(
                            thumbColor = MixDeckColors.TextPrimary,
                            activeTrackColor = MixDeckColors.ControlBorder,
                            inactiveTrackColor = MixDeckColors.ControlBorder
                        )
                    )
                }
            }

            // Mute / Solo Row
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
                    modifier = Modifier.weight(1f)
                )
                if (!isMaster) {
                    TactileToggleButton(
                        label = "S",
                        active = channel.solo,
                        activeBg = MixDeckColors.SoloCyan,
                        activeFg = MixDeckColors.ConsoleGround,
                        onClick = { onUpdate { it.copy(solo = !it.solo) } },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Vertical Fader + Stereo Meter
            VerticalFaderAndMeter(
                faderDb = channel.faderDb,
                meter = meter,
                accentColor = accentColor,
                onFaderChange = { db -> onUpdate { it.copy(faderDb = db) } },
                onResetClip = onResetClip,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )

            // Numeric dB Readout
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(4.dp))
                    .background(MixDeckColors.ConsoleGround)
                    .padding(vertical = 3.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "${MixerMath.formatDb(channel.faderDb)} dB",
                    style = TabularReadoutStyle.copy(
                        fontSize = 11.sp,
                        color = if (channel.mute) MixDeckColors.MuteRed else MixDeckColors.TextPrimary
                    )
                )
            }
        }
    }
}

@Composable
private fun FxSlotChip(
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = if (active) MixDeckColors.AccentAmber else MixDeckColors.ChassisSurface,
        contentColor = if (active) MixDeckColors.ConsoleGround else MixDeckColors.TextSecondary,
        border = BorderStroke(1.dp, if (active) MixDeckColors.AccentAmber else MixDeckColors.ControlBorder),
        shape = RoundedCornerShape(4.dp),
        modifier = modifier.height(28.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}
