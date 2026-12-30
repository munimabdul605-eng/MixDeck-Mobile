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
    val telemetry = state.telemetry
    val masterMeter = telemetry.channels.getOrElse(ChannelId.MASTER.index) { ChannelMeterData() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MixDeckColors.ConsoleGround)
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!telemetry.isRunning) {
            Surface(
                color = MixDeckColors.ChassisSurface,
                border = BorderStroke(1.dp, MixDeckColors.AccentAmber),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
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

        // Master Stereo Meter + Numeric Telemetry
        Surface(
            color = MixDeckColors.ChassisSurface,
            border = BorderStroke(1.dp, MixDeckColors.ControlBorder),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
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
                        Text(if (masterMeter.clipped) "CLIP! Reset" else "Reset Peak", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StereoLedBar(
                        peakL = masterMeter.peakL,
                        peakR = masterMeter.peakR,
                        holdL = masterMeter.holdL,
                        holdR = masterMeter.holdR,
                        segments = 24,
                        modifier = Modifier
                            .width(56.dp)
                            .fillMaxHeight()
                    )

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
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
                            "Burst / Latency",
                            if (telemetry.isRunning) "${telemetry.framesPerBurst}f / ${"%.1f".format(telemetry.estimatedLatencyMs)} ms" else "--"
                        )
                        TelemetryRow(
                            "Buffer XRuns",
                            if (telemetry.isRunning) "${telemetry.xrunCount}" else "--"
                        )
                    }
                }
            }
        }

        // All 5 Channel Bars
        Surface(
            color = MixDeckColors.ChassisSurface,
            border = BorderStroke(1.dp, MixDeckColors.ControlBorder),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Channel Bus Levels", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    ChannelId.entries.forEach { ch ->
                        val m = telemetry.channels.getOrElse(ch.index) { ChannelMeterData() }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = MixerMath.formatDb(MixerMath.linearToDb(maxOf(m.peakL, m.peakR))),
                                style = TabularReadoutStyle.copy(fontSize = 10.sp, color = MixDeckColors.TextSecondary)
                            )
                            StereoLedBar(
                                peakL = m.peakL,
                                peakR = m.peakR,
                                holdL = m.holdL,
                                holdR = m.holdR,
                                segments = 16,
                                modifier = Modifier
                                    .width(24.dp)
                                    .weight(1f)
                            )
                            Text(
                                text = ch.shortLabel,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (m.clipped) MixDeckColors.MuteRed else MixDeckColors.TextPrimary
                            )
                        }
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
        Text(label, fontSize = 12.sp, color = MixDeckColors.TextSecondary)
        Text(value, style = TabularReadoutStyle)
    }
}
