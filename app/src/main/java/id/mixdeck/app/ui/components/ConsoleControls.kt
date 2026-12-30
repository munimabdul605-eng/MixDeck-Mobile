package id.mixdeck.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.SettingsInputComponent
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.mixdeck.app.model.ChannelMeterData
import id.mixdeck.app.model.DockTab
import id.mixdeck.app.model.EngineTelemetry
import id.mixdeck.app.model.MixerMath
import id.mixdeck.app.ui.theme.MixDeckColors
import id.mixdeck.app.ui.theme.TabularReadoutStyle

@Composable
fun TopConsoleBar(
    telemetry: EngineTelemetry,
    onToggleEngine: () -> Unit,
    onStopAll: () -> Unit
) {
    Surface(
        color = MixDeckColors.ChassisSurface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(MixDeckColors.StripSurface)
                        .border(1.dp, MixDeckColors.ControlBorder, RoundedCornerShape(6.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "MD",
                        color = MixDeckColors.AccentAmber,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 12.sp
                    )
                }
                Column {
                    Text(
                        text = "MixDeck",
                        color = MixDeckColors.TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        maxLines = 1
                    )
                    Text(
                        text = if (telemetry.isRunning) {
                            "${telemetry.sampleRate / 1000}kHz | ${"%.1f".format(telemetry.estimatedLatencyMs)}ms"
                        } else {
                            "Engine Off"
                        },
                        style = TabularReadoutStyle.copy(
                            fontSize = 11.sp,
                            color = MixDeckColors.TextSecondary
                        ),
                        maxLines = 1
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onToggleEngine,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (telemetry.isRunning) MixDeckColors.MeterGreen else MixDeckColors.StripSurface,
                        contentColor = if (telemetry.isRunning) MixDeckColors.ConsoleGround else MixDeckColors.TextPrimary
                    ),
                    border = BorderStroke(
                        1.dp,
                        if (telemetry.isRunning) MixDeckColors.MeterGreen else MixDeckColors.ControlBorder
                    ),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier.height(44.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PowerSettingsNew,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (telemetry.isRunning) "LIVE" else "START",
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                }

                Button(
                    onClick = onStopAll,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MixDeckColors.MuteRed,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier.height(44.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Stop,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "STOP ALL",
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}

@Composable
fun PersistentBottomDock(
    activeTab: DockTab,
    onSelectTab: (DockTab) -> Unit
) {
    Surface(
        color = MixDeckColors.ChassisSurface,
        border = BorderStroke(1.dp, MixDeckColors.ControlBorder),
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            DockTab.entries.forEach { tab ->
                val selected = tab == activeTab
                val icon = when (tab) {
                    DockTab.MIXER -> Icons.Rounded.GraphicEq
                    DockTab.PADS -> Icons.Rounded.GridView
                    DockTab.EASY -> Icons.Rounded.Dashboard
                    DockTab.METER -> Icons.Rounded.Speed
                    DockTab.AUDIO -> Icons.Rounded.SettingsInputComponent
                }
                val fg = if (selected) MixDeckColors.AccentAmber else MixDeckColors.TextSecondary
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) MixDeckColors.StripSurface else Color.Transparent)
                        .clickable { onSelectTab(tab) }
                        .semantics { contentDescription = tab.label },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(26.dp)
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(if (selected) MixDeckColors.AccentAmber else Color.Transparent)
                    )
                    Spacer(Modifier.height(3.dp))
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = fg,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = tab.label,
                        color = fg,
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun TactileToggleButton(
    label: String,
    active: Boolean,
    activeBg: Color,
    activeFg: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    minHeight: Dp = 44.dp
) {
    Surface(
        onClick = onClick,
        color = if (active) activeBg else MixDeckColors.ChassisSurface,
        contentColor = if (active) activeFg else MixDeckColors.TextPrimary,
        border = BorderStroke(1.dp, if (active) activeBg else MixDeckColors.ControlBorder),
        shape = RoundedCornerShape(6.dp),
        modifier = modifier.defaultMinSize(minWidth = 44.dp, minHeight = minHeight)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Text(
                text = label,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                maxLines = 1
            )
        }
    }
}

@Composable
fun LabeledSlider(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, fontSize = 12.sp, color = MixDeckColors.TextSecondary, fontWeight = FontWeight.Medium)
            Text(valueText, style = TabularReadoutStyle)
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = MixDeckColors.AccentAmber,
                activeTrackColor = MixDeckColors.AccentAmber,
                inactiveTrackColor = MixDeckColors.ControlBorder
            )
        )
    }
}

@Composable
fun VerticalFaderAndMeter(
    faderDb: Float,
    meter: ChannelMeterData,
    accentColor: Color,
    onFaderChange: (Float) -> Unit,
    onResetClip: () -> Unit,
    modifier: Modifier = Modifier
) {
    var heightPx by remember { mutableStateOf(1f) }
    val faderPos = MixerMath.dbToFaderPos(faderDb)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Vertical Studio Fader Track
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .defaultMinSize(minWidth = 44.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(MixDeckColors.MeterTrackBg)
                .border(1.dp, MixDeckColors.ControlBorder, RoundedCornerShape(6.dp))
                .onSizeChanged { heightPx = it.height.toFloat().coerceAtLeast(1f) }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onDoubleTap = { onFaderChange(0f) },
                        onTap = { offset ->
                            val norm = (1f - (offset.y / heightPx)).coerceIn(0f, 1f)
                            onFaderChange(MixerMath.faderPosToDb(norm))
                        }
                    )
                }
                .pointerInput(Unit) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        val norm = (1f - (change.position.y / heightPx)).coerceIn(0f, 1f)
                        onFaderChange(MixerMath.faderPosToDb(norm))
                    }
                }
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val trackX = size.width * 0.5f
                val padY = 14.dp.toPx()
                val usableH = (size.height - padY * 2).coerceAtLeast(10f)

                // Unity 0 dB tick mark at 0.78
                val zeroY = padY + usableH * (1f - 0.78f)
                drawLine(
                    color = MixDeckColors.TextSecondary,
                    start = Offset(4.dp.toPx(), zeroY),
                    end = Offset(size.width - 4.dp.toPx(), zeroY),
                    strokeWidth = 1.5.dp.toPx()
                )

                // Center slot rail
                drawLine(
                    color = MixDeckColors.ControlBorder,
                    start = Offset(trackX, padY),
                    end = Offset(trackX, size.height - padY),
                    strokeWidth = 3.dp.toPx()
                )

                // Active fill below thumb
                val thumbY = padY + usableH * (1f - faderPos)
                drawLine(
                    color = accentColor,
                    start = Offset(trackX, size.height - padY),
                    end = Offset(trackX, thumbY),
                    strokeWidth = 3.dp.toPx()
                )

                // Hardware fader cap
                val capW = (size.width - 8.dp.toPx()).coerceAtLeast(22.dp.toPx())
                val capH = 22.dp.toPx()
                val capLeft = (size.width - capW) * 0.5f
                val capTop = (thumbY - capH * 0.5f).coerceIn(2.dp.toPx(), size.height - capH - 2.dp.toPx())
                drawRoundRect(
                    color = Color(0xFFD9E2EC),
                    topLeft = Offset(capLeft, capTop),
                    size = Size(capW, capH),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )
                drawLine(
                    color = MixDeckColors.ConsoleGround,
                    start = Offset(capLeft + 3.dp.toPx(), capTop + capH * 0.5f),
                    end = Offset(capLeft + capW - 3.dp.toPx(), capTop + capH * 0.5f),
                    strokeWidth = 2.dp.toPx()
                )
            }
        }

        // Stereo Segmented LED Meter + Clip Indicator
        Column(
            modifier = Modifier
                .width(18.dp)
                .fillMaxHeight(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (meter.clipped) MixDeckColors.MuteRed else MixDeckColors.MeterTrackBg)
                    .border(0.5.dp, MixDeckColors.ControlBorder, RoundedCornerShape(2.dp))
                    .clickable { onResetClip() }
            )
            Spacer(Modifier.height(3.dp))
            StereoLedBar(
                peakL = meter.peakL,
                peakR = meter.peakR,
                holdL = meter.holdL,
                holdR = meter.holdR,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )
        }
    }
}

@Composable
fun StereoLedBar(
    peakL: Float,
    peakR: Float,
    holdL: Float,
    holdR: Float,
    modifier: Modifier = Modifier,
    segments: Int = 18
) {
    Canvas(modifier = modifier) {
        val gap = 2.dp.toPx()
        val barW = ((size.width - gap) * 0.5f).coerceAtLeast(3f)
        val segGap = 1.5.dp.toPx()
        val segH = ((size.height - segGap * (segments - 1)) / segments).coerceAtLeast(2f)

        fun normFromLinear(lin: Float): Float {
            val db = MixerMath.linearToDb(lin)
            return ((db - MixerMath.MIN_DB) / (0f - MixerMath.MIN_DB)).coerceIn(0f, 1f)
        }

        val normL = normFromLinear(peakL)
        val normR = normFromLinear(peakR)
        val normHoldL = normFromLinear(holdL)
        val normHoldR = normFromLinear(holdR)

        for (i in 0 until segments) {
            val frac = (i + 1).toFloat() / segments
            val y = size.height - (i + 1) * segH - i * segGap
            val activeColor = when {
                frac >= 0.88f -> MixDeckColors.MuteRed
                frac >= 0.70f -> MixDeckColors.MeterYellow
                else -> MixDeckColors.MeterGreen
            }
            val offColor = MixDeckColors.MeterTrackBg

            val lLit = normL >= frac - (0.5f / segments)
            val rLit = normR >= frac - (0.5f / segments)

            drawRect(
                color = if (lLit) activeColor else offColor,
                topLeft = Offset(0f, y),
                size = Size(barW, segH)
            )
            drawRect(
                color = if (rLit) activeColor else offColor,
                topLeft = Offset(barW + gap, y),
                size = Size(barW, segH)
            )
        }

        if (normHoldL > 0.02f) {
            val hyL = size.height * (1f - normHoldL)
            drawRect(
                color = Color.White,
                topLeft = Offset(0f, hyL.coerceIn(0f, size.height - 2f)),
                size = Size(barW, 2.dp.toPx())
            )
        }
        if (normHoldR > 0.02f) {
            val hyR = size.height * (1f - normHoldR)
            drawRect(
                color = Color.White,
                topLeft = Offset(barW + gap, hyR.coerceIn(0f, size.height - 2f)),
                size = Size(barW, 2.dp.toPx())
            )
        }
    }
}
