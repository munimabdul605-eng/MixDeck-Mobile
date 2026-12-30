package id.mixdeck.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.mixdeck.app.model.ChannelId
import id.mixdeck.app.model.ChannelMeterData
import id.mixdeck.app.model.ChannelState
import id.mixdeck.app.model.FxTab
import id.mixdeck.app.model.MixerMath
import id.mixdeck.app.model.ReverbType
import id.mixdeck.app.ui.components.LabeledSlider
import id.mixdeck.app.ui.components.TactileToggleButton
import id.mixdeck.app.ui.theme.MixDeckColors
import id.mixdeck.app.ui.theme.TabularReadoutStyle
import kotlin.math.exp

@Composable
fun ChannelFxSheet(
    channel: ChannelState,
    meter: ChannelMeterData,
    initialTab: FxTab,
    onOpenPresets: () -> Unit,
    onDismiss: () -> Unit,
    onStartDenoiseLearn: () -> Unit,
    onUpdate: ((ChannelState) -> ChannelState) -> Unit
) {
    var activeTab by remember(channel.id, initialTab) { mutableStateOf(initialTab) }
    val cfg = LocalConfiguration.current
    val isShortLandscape = cfg.screenHeightDp < 500

    BackHandler(onBack = onDismiss)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.65f))
            .statusBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clickable(onClick = onDismiss)
        )
        Surface(
            color = MixDeckColors.ChassisSurface,
            contentColor = MixDeckColors.TextPrimary,
            border = BorderStroke(1.dp, MixDeckColors.ControlBorder),
            shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .heightIn(max = (cfg.screenHeightDp * 0.90f).dp)
                .navigationBarsPadding()
                .imePadding()
        ) {
            CompositionLocalProvider(
                    LocalMinimumInteractiveComponentSize provides if (isShortLandscape) Dp.Unspecified else 48.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = if (isShortLandscape) 10.dp else 14.dp),
                        verticalArrangement = Arrangement.spacedBy(if (isShortLandscape) 8.dp else 12.dp)
                    ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "${channel.id.fullName} DSP",
                        fontSize = if (isShortLandscape) 16.sp else 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = MixDeckColors.TextPrimary
                    )
                    Text(
                        text = "Fader ${MixerMath.formatDb(channel.faderDb)} dB",
                        style = TabularReadoutStyle.copy(color = MixDeckColors.TextSecondary)
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Button(
                        onClick = onOpenPresets,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MixDeckColors.StripSurface,
                            contentColor = MixDeckColors.AccentAmber
                        ),
                        border = BorderStroke(1.dp, MixDeckColors.ControlBorder),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier
                            .height(if (isShortLandscape) 34.dp else 40.dp)
                            .testTag("btn_fx_open_presets")
                    ) {
                        Text("Presets", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close DSP sheet", tint = MixDeckColors.TextPrimary)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FxTab.entries.forEach { tab ->
                    TactileToggleButton(
                        label = tab.label,
                        active = activeTab == tab,
                        activeBg = MixDeckColors.AccentAmber,
                        activeFg = MixDeckColors.ConsoleGround,
                        onClick = { activeTab = tab },
                        minHeight = if (isShortLandscape) 38.dp else 44.dp,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("fx_tab_${tab.name}")
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (activeTab) {
                    FxTab.INPUT -> InputTabContent(channel, onUpdate)
                    FxTab.EQ -> EqTabContent(channel, isShortLandscape, onUpdate)
                    FxTab.DYN -> DynamicsTabContent(channel, meter, onStartDenoiseLearn, onUpdate)
                    FxTab.FX -> TimeFxTabContent(channel, onUpdate)
                }
            }
                    }
                }
            }
        }
    }

@Composable
private fun InputTabContent(
    ch: ChannelState,
    onUpdate: ((ChannelState) -> ChannelState) -> Unit
) {
    LabeledSlider(
        label = "Input Gain",
        valueText = "${MixerMath.formatDb(ch.gainDb)} dB",
        value = ch.gainDb,
        valueRange = -18f..24f,
        onValueChange = { v -> onUpdate { it.copy(gainDb = v) } }
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        TactileToggleButton(
            label = if (ch.phaseInvert) "Phase: INV" else "Phase: NORM",
            active = ch.phaseInvert,
            activeBg = MixDeckColors.SoloCyan,
            activeFg = MixDeckColors.ConsoleGround,
            onClick = { onUpdate { it.copy(phaseInvert = !it.phaseInvert) } },
            modifier = Modifier.weight(1f)
        )
        TactileToggleButton(
            label = "Reset Strip",
            active = false,
            activeBg = MixDeckColors.StripSurface,
            activeFg = MixDeckColors.TextPrimary,
            onClick = {
                onUpdate {
                    it.copy(gainDb = 0f, pan = 0f, phaseInvert = false, hpfEnabled = false, lpfEnabled = false)
                }
            },
            modifier = Modifier.weight(1f)
        )
    }

    SectionToggleHeader("High-Pass Filter (HPF)", ch.hpfEnabled) { checked ->
        onUpdate { it.copy(hpfEnabled = checked) }
    }
    if (ch.hpfEnabled) {
        LabeledSlider(
            label = "HPF Cutoff",
            valueText = "${ch.hpfFreqHz.toInt()} Hz",
            value = ch.hpfFreqHz,
            valueRange = 20f..500f,
            onValueChange = { v -> onUpdate { it.copy(hpfFreqHz = v) } }
        )
    }

    SectionToggleHeader("Low-Pass Filter (LPF)", ch.lpfEnabled) { checked ->
        onUpdate { it.copy(lpfEnabled = checked) }
    }
    if (ch.lpfEnabled) {
        LabeledSlider(
            label = "LPF Cutoff",
            valueText = "${ch.lpfFreqHz.toInt()} Hz",
            value = ch.lpfFreqHz,
            valueRange = 2000f..20000f,
            onValueChange = { v -> onUpdate { it.copy(lpfFreqHz = v) } }
        )
    }

    if (ch.id.index <= ChannelId.APP.index) {
        LabeledSlider(
            label = "Send to FX Bus",
            valueText = "${(ch.sendLevel * 100).toInt()}%",
            value = ch.sendLevel,
            valueRange = 0f..1f,
            onValueChange = { v -> onUpdate { it.copy(sendLevel = v) } }
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            TactileToggleButton(
                label = if (ch.sendPreFader) "Mode: Pre-Fader" else "Mode: Post-Fader",
                active = ch.sendPreFader,
                activeBg = MixDeckColors.SoloCyan,
                activeFg = MixDeckColors.ConsoleGround,
                onClick = { onUpdate { it.copy(sendPreFader = !it.sendPreFader) } },
                modifier = Modifier.weight(1f)
            )
            TactileToggleButton(
                label = if (ch.sendMute) "Send Muted" else "Send Active",
                active = ch.sendMute,
                activeBg = MixDeckColors.MuteRed,
                activeFg = Color.White,
                onClick = { onUpdate { it.copy(sendMute = !it.sendMute) } },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun EqTabContent(
    ch: ChannelState,
    compact: Boolean,
    onUpdate: ((ChannelState) -> ChannelState) -> Unit
) {
    SectionToggleHeader("3-Band Parametric EQ", ch.eqEnabled) { checked ->
        onUpdate { it.copy(eqEnabled = checked) }
    }

    EqCurveCanvas(ch = ch, heightDp = if (compact) 76 else 110)

    LabeledSlider(
        label = "Low Shelf (100 Hz)",
        valueText = "${MixerMath.formatDb(ch.eqLowDb)} dB",
        value = ch.eqLowDb,
        valueRange = -12f..12f,
        onValueChange = { v -> onUpdate { it.copy(eqLowDb = v) } }
    )
    LabeledSlider(
        label = "Mid Peak (1000 Hz)",
        valueText = "${MixerMath.formatDb(ch.eqMidDb)} dB",
        value = ch.eqMidDb,
        valueRange = -12f..12f,
        onValueChange = { v -> onUpdate { it.copy(eqMidDb = v) } }
    )
    LabeledSlider(
        label = "High Shelf (8000 Hz)",
        valueText = "${MixerMath.formatDb(ch.eqHighDb)} dB",
        value = ch.eqHighDb,
        valueRange = -12f..12f,
        onValueChange = { v -> onUpdate { it.copy(eqHighDb = v) } }
    )
    TactileToggleButton(
        label = "Flat EQ (0 dB)",
        active = false,
        activeBg = MixDeckColors.StripSurface,
        activeFg = MixDeckColors.TextPrimary,
        onClick = { onUpdate { it.copy(eqLowDb = 0f, eqMidDb = 0f, eqHighDb = 0f) } },
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun EqCurveCanvas(ch: ChannelState, heightDp: Int) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(heightDp.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(MixDeckColors.ConsoleGround)
            .border(1.dp, MixDeckColors.ControlBorder, RoundedCornerShape(8.dp))
    ) {
        val midY = size.height * 0.5f
        drawLine(
            color = MixDeckColors.ControlBorder,
            start = Offset(0f, midY),
            end = Offset(size.width, midY),
            strokeWidth = 1.dp.toPx()
        )
        val path = Path()
        val steps = 64
        for (i in 0..steps) {
            val u = i.toFloat() / steps
            val lowW = 1f / (1f + exp(((u - 0.25f) * 10f).toDouble()).toFloat())
            val midW = exp(-((u - 0.55f) * 4.5f) * ((u - 0.55f) * 4.5f))
            val highW = 1f / (1f + exp((-(u - 0.78f) * 10f).toDouble()).toFloat())
            var db = if (ch.eqEnabled) {
                ch.eqLowDb * lowW + ch.eqMidDb * midW + ch.eqHighDb * highW
            } else 0f
            if (ch.hpfEnabled && u < 0.22f) {
                db -= (0.22f - u) * 55f
            }
            if (ch.lpfEnabled && u > 0.85f) {
                db -= (u - 0.85f) * 70f
            }
            val x = u * size.width
            val y = (midY - (db / 14f) * (size.height * 0.42f)).coerceIn(4f, size.height - 4f)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(
            path = path,
            color = if (ch.eqEnabled) MixDeckColors.AccentAmber else MixDeckColors.TextMuted,
            style = Stroke(width = 2.5.dp.toPx())
        )
    }
}

@Composable
private fun DynamicsTabContent(
    ch: ChannelState,
    meter: ChannelMeterData,
    onStartDenoiseLearn: () -> Unit,
    onUpdate: ((ChannelState) -> ChannelState) -> Unit
) {
    val denoiseLearnProgress = meter.denoiseLearnProgress
    // Voice Denoise (Zero-Latency Multi-Band + Learn Room Noise)
    SectionToggleHeader("Voice Denoise (Zero-Latency)", ch.denoiseEnabled) { checked ->
        onUpdate { it.copy(denoiseEnabled = checked) }
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Button(
            onClick = onStartDenoiseLearn,
            colors = ButtonDefaults.buttonColors(
                containerColor = MixDeckColors.SoloCyan,
                contentColor = MixDeckColors.ConsoleGround
            ),
            shape = RoundedCornerShape(8.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
            modifier = Modifier
                .height(44.dp)
                .testTag("btn_denoise_learn")
        ) {
            val label = when {
                denoiseLearnProgress in 0f..1f -> "Learning ${(denoiseLearnProgress * 100).toInt()}%"
                denoiseLearnProgress >= 1.5f -> "Re-Learn Noise"
                else -> "Learn Room Noise"
            }
            Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
        }
        Text(
            text = when {
                denoiseLearnProgress in 0f..1f -> "Keep silent for 1.5s..."
                denoiseLearnProgress >= 1.5f -> "Noise profile ready"
                else -> "Sample room noise while silent"
            },
            fontSize = 11.sp,
            color = if (denoiseLearnProgress >= 1.5f) MixDeckColors.MeterGreen else MixDeckColors.TextSecondary,
            modifier = Modifier.weight(1f)
        )
    }
    if (denoiseLearnProgress in 0f..1f) {
        LinearProgressIndicator(
            progress = { denoiseLearnProgress },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp)),
            color = MixDeckColors.SoloCyan,
            trackColor = MixDeckColors.ConsoleGround
        )
    }
    LabeledSlider(
        label = "Denoise Amount",
        valueText = "${(ch.denoiseAmount * 100).toInt()}%",
        value = ch.denoiseAmount,
        valueRange = 0f..1f,
        onValueChange = { v -> onUpdate { it.copy(denoiseAmount = v) } }
    )
    LabeledSlider(
        label = "Max Reduction (Range)",
        valueText = "${ch.denoiseRangeDb.toInt()} dB",
        value = ch.denoiseRangeDb,
        valueRange = -40f..-6f,
        onValueChange = { v -> onUpdate { it.copy(denoiseRangeDb = v) } }
    )

    Spacer(Modifier.height(4.dp))
    SectionToggleHeader("Noise Gate", ch.gateEnabled) { checked ->
        onUpdate { it.copy(gateEnabled = checked) }
    }
    LabeledSlider(
        label = "Gate Threshold",
        valueText = "${ch.gateThresholdDb.toInt()} dB",
        value = ch.gateThresholdDb,
        valueRange = -60f..0f,
        onValueChange = { v -> onUpdate { it.copy(gateThresholdDb = v) } }
    )

    Spacer(Modifier.height(4.dp))
    SectionToggleHeader("Compressor", ch.compEnabled) { checked ->
        onUpdate { it.copy(compEnabled = checked) }
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("Gain Reduction", fontSize = 12.sp, color = MixDeckColors.TextSecondary)
        LinearProgressIndicator(
            progress = { (meter.compGrDb / 18f).coerceIn(0f, 1f) },
            modifier = Modifier
                .weight(1f)
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp)),
            color = MixDeckColors.AccentAmber,
            trackColor = MixDeckColors.ConsoleGround
        )
        Text("-${"%.1f".format(meter.compGrDb)} dB", style = TabularReadoutStyle)
    }
    LabeledSlider(
        label = "Threshold",
        valueText = "${ch.compThresholdDb.toInt()} dB",
        value = ch.compThresholdDb,
        valueRange = -40f..0f,
        onValueChange = { v -> onUpdate { it.copy(compThresholdDb = v) } }
    )
    LabeledSlider(
        label = "Ratio",
        valueText = "${"%.1f".format(ch.compRatio)}:1",
        value = ch.compRatio,
        valueRange = 1f..12f,
        onValueChange = { v -> onUpdate { it.copy(compRatio = v) } }
    )
    LabeledSlider(
        label = "Makeup Gain",
        valueText = "+${"%.1f".format(ch.compMakeupDb)} dB",
        value = ch.compMakeupDb,
        valueRange = 0f..18f,
        onValueChange = { v -> onUpdate { it.copy(compMakeupDb = v) } }
    )
}

@Composable
private fun TimeFxTabContent(
    ch: ChannelState,
    onUpdate: ((ChannelState) -> ChannelState) -> Unit
) {
    SectionToggleHeader("Insert Reverb", ch.reverbEnabled) { checked ->
        onUpdate { it.copy(reverbEnabled = checked) }
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        ReverbType.entries.forEach { rType ->
            TactileToggleButton(
                label = rType.label,
                active = ch.reverbType == rType,
                activeBg = MixDeckColors.AccentAmber,
                activeFg = MixDeckColors.ConsoleGround,
                onClick = { onUpdate { it.copy(reverbType = rType, reverbEnabled = true) } },
                modifier = Modifier
                    .weight(1f)
                    .testTag("reverb_type_${rType.name}")
            )
        }
    }
    LabeledSlider(
        label = "Room Size",
        valueText = "${(ch.reverbRoom * 100).toInt()}%",
        value = ch.reverbRoom,
        valueRange = 0.05f..0.96f,
        onValueChange = { v -> onUpdate { it.copy(reverbRoom = v) } }
    )
    LabeledSlider(
        label = "Damping",
        valueText = "${(ch.reverbDamp * 100).toInt()}%",
        value = ch.reverbDamp,
        valueRange = 0.05f..0.95f,
        onValueChange = { v -> onUpdate { it.copy(reverbDamp = v) } }
    )
    LabeledSlider(
        label = "Reverb Wet Mix",
        valueText = "${(ch.reverbWet * 100).toInt()}%",
        value = ch.reverbWet,
        valueRange = 0f..1f,
        onValueChange = { v -> onUpdate { it.copy(reverbWet = v) } }
    )

    Spacer(Modifier.height(4.dp))
    SectionToggleHeader("Insert Delay", ch.delayEnabled) { checked ->
        onUpdate { it.copy(delayEnabled = checked) }
    }
    LabeledSlider(
        label = "Delay Time",
        valueText = "${ch.delayTimeMs.toInt()} ms",
        value = ch.delayTimeMs,
        valueRange = 30f..1000f,
        onValueChange = { v -> onUpdate { it.copy(delayTimeMs = v) } }
    )
    LabeledSlider(
        label = "Feedback",
        valueText = "${(ch.delayFeedback * 100).toInt()}%",
        value = ch.delayFeedback,
        valueRange = 0f..0.85f,
        onValueChange = { v -> onUpdate { it.copy(delayFeedback = v) } }
    )
    LabeledSlider(
        label = "Delay Wet Mix",
        valueText = "${(ch.delayWet * 100).toInt()}%",
        value = ch.delayWet,
        valueRange = 0f..1f,
        onValueChange = { v -> onUpdate { it.copy(delayWet = v) } }
    )
    TactileToggleButton(
        label = if (ch.delayPingPong) "Stereo: Ping-Pong ON" else "Stereo: Dual Delay",
        active = ch.delayPingPong,
        activeBg = MixDeckColors.SoloCyan,
        activeFg = MixDeckColors.ConsoleGround,
        onClick = { onUpdate { it.copy(delayPingPong = !it.delayPingPong) } },
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun SectionToggleHeader(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Surface(
        color = MixDeckColors.StripSurface,
        border = BorderStroke(1.dp, MixDeckColors.ControlBorder),
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = MixDeckColors.ConsoleGround,
                    checkedTrackColor = MixDeckColors.AccentAmber
                )
            )
        }
    }
}
