package id.mixdeck.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.mixdeck.app.model.ChannelId
import id.mixdeck.app.model.ChannelMeterData
import id.mixdeck.app.model.MixerMath
import id.mixdeck.app.model.MixerUiState
import id.mixdeck.app.ui.components.StereoLedBar
import id.mixdeck.app.ui.theme.MixDeckColors
import id.mixdeck.app.ui.theme.TabularReadoutStyle

@Composable
fun MeterSuiteScreen(
    state: MixerUiState,
    onResetClips: () -> Unit,
    onStartEngine: () -> Unit
) {
    val cfg = LocalConfiguration.current
    val isWide = cfg.screenWidthDp >= 600
    val telemetry = state.telemetry
    val masterMeter = telemetry.channels.getOrElse(ChannelId.MASTER.index) { ChannelMeterData() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MixDeckColors.ConsoleGround)
            .verticalScroll(rememberScrollState())
            .padding(if (isWide) 8.dp else 12.dp),
        verticalArrangement = Arrangement.spacedBy(if (isWide) 8.dp else 12.dp)
    ) {
        if (!telemetry.isRunning) {
            Surface(
                color = MixDeckColors.ChassisSurface,
                border = BorderStroke(1.dp, MixDeckColors.AccentAmber),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("meter_stopped_banner")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Audio Engine Stopped", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text(
                            text = "Start the engine to measure real-time peak, RMS, and latency.",
                            fontSize = 12.sp,
                            color = MixDeckColors.TextSecondary
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = onStartEngine,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MixDeckColors.AccentAmber,
                            contentColor = MixDeckColors.ConsoleGround
                        ),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.height(44.dp)
                    ) {
                        Text("START", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        if (isWide) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MasterMeterCard(
                    state = state,
                    masterMeter = masterMeter,
                    meterHeightDp = 165,
                    onResetClips = onResetClips,
                    modifier = Modifier.weight(1.15f)
                )
                ChannelBusLevelsCard(
                    state = state,
                    meterHeightDp = 165,
                    modifier = Modifier.weight(1f)
                )
            }
        } else {
            MasterMeterCard(
                state = state,
                masterMeter = masterMeter,
                meterHeightDp = 190,
                onResetClips = onResetClips,
                modifier = Modifier.fillMaxWidth()
            )
            ChannelBusLevelsCard(
                state = state,
                meterHeightDp = 170,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun MasterMeterCard(
    state: MixerUiState,
    masterMeter: ChannelMeterData,
    meterHeightDp: Int,
    onResetClips: () -> Unit,
    modifier: Modifier = Modifier
) {
    val telemetry = state.telemetry
    Surface(
        color = MixDeckColors.ChassisSurface,
        border = BorderStroke(1.dp, MixDeckColors.ControlBorder),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Master Output Meter", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Button(
                    onClick = onResetClips,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (masterMeter.clipped) MixDeckColors.MuteRed else MixDeckColors.StripSurface,
                        contentColor = if (masterMeter.clipped) Color.White else MixDeckColors.TextPrimary
                    ),
                    border = BorderStroke(1.dp, MixDeckColors.ControlBorder),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.height(44.dp)
                ) {
                    Text(
                        text = if (masterMeter.clipped) "CLIP! Reset" else "Reset Peak",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(meterHeightDp.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.fillMaxHeight(),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.End
                ) {
                    listOf("0", "-12", "-24", "-48", "-60").forEach { mark ->
                        Text(
                            text = mark,
                            style = TabularReadoutStyle.copy(fontSize = 10.sp, color = MixDeckColors.TextMuted)
                        )
                    }
                }

                StereoLedBar(
                    peakL = masterMeter.peakL,
                    peakR = masterMeter.peakR,
                    holdL = masterMeter.holdL,
                    holdR = masterMeter.holdR,
                    segments = 24,
                    modifier = Modifier
                        .width(46.dp)
                        .fillMaxHeight()
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val peakMaxDb = MixerMath.linearToDb(maxOf(masterMeter.peakL, masterMeter.peakR))
                    val rmsMaxDb = MixerMath.linearToDb(maxOf(masterMeter.rmsL, masterMeter.rmsR))
                    val holdMaxDb = MixerMath.linearToDb(maxOf(masterMeter.holdL, masterMeter.holdR))

                    TelemetryRow("True Peak", "${MixerMath.formatDb(peakMaxDb)} dBFS")
                    TelemetryRow("RMS Level", "${MixerMath.formatDb(rmsMaxDb)} dBFS")
                    TelemetryRow("Peak Hold", "${MixerMath.formatDb(holdMaxDb)} dBFS")
                    TelemetryRow(
                        "Sample Rate",
                        if (telemetry.isRunning) "${telemetry.sampleRate} Hz" else "--"
                    )
                    TelemetryRow(
                        "Audio Path",
                        if (telemetry.isRunning) "${telemetry.audioApiLabel} / ${telemetry.sharingLabel} / ${telemetry.performanceLabel}" else "--"
                    )
                    TelemetryRow(
                        "Buffer / Burst",
                        if (telemetry.isRunning) "${telemetry.bufferSizeFrames}f / ${telemetry.framesPerBurst}f" else "--"
                    )
                    TelemetryRow(
                        "Out / In Lat",
                        if (telemetry.isRunning) {
                            val inStr = if (telemetry.inputLatencyMs > 0f) "${"%.1f".format(telemetry.inputLatencyMs)} ms" else "--"
                            "${"%.1f".format(telemetry.estimatedLatencyMs)} ms / $inStr"
                        } else "--"
                    )
                    TelemetryRow(
                        "XRuns / App Cap",
                        if (telemetry.isRunning) "${telemetry.xrunCount} / ${if (telemetry.appCaptureActive) "LIVE" else "IDLE"}" else "--"
                    )
                }
            }
        }
    }
}

@Composable
private fun ChannelBusLevelsCard(
    state: MixerUiState,
    meterHeightDp: Int,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MixDeckColors.ChassisSurface,
        border = BorderStroke(1.dp, MixDeckColors.ControlBorder),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Channel Bus Levels", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(meterHeightDp.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                ChannelId.entries.forEach { ch ->
                    val m = state.telemetry.channels.getOrElse(ch.index) { ChannelMeterData() }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = MixerMath.formatDb(MixerMath.linearToDb(maxOf(m.peakL, m.peakR))),
                            style = TabularReadoutStyle.copy(fontSize = 10.sp, color = MixDeckColors.TextSecondary),
                            maxLines = 1,
                            softWrap = false
                        )
                        StereoLedBar(
                            peakL = m.peakL,
                            peakR = m.peakR,
                            holdL = m.holdL,
                            holdR = m.holdR,
                            segments = 16,
                            modifier = Modifier
                                .width(22.dp)
                                .weight(1f)
                        )
                        Text(
                            text = ch.shortLabel,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (m.clipped) MixDeckColors.MuteRed else MixDeckColors.TextPrimary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TelemetryRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontSize = 11.sp, color = MixDeckColors.TextSecondary, maxLines = 1)
        Text(value, style = TabularReadoutStyle.copy(fontSize = 11.sp), maxLines = 1, softWrap = false)
    }
}
