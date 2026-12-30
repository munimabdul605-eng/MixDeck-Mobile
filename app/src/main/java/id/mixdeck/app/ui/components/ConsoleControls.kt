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
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.SettingsInputComponent
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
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
import id.mixdeck.app.model.UpdateState
import id.mixdeck.app.model.UpdateStatus
import id.mixdeck.app.model.MixerMath
import id.mixdeck.app.ui.theme.MixDeckColors
import id.mixdeck.app.ui.theme.TabularReadoutStyle

@Composable
fun TopConsoleBar(
    telemetry: EngineTelemetry,
    onToggleEngine: () -> Unit,
    onStopAll: () -> Unit,
    updateState: UpdateState = UpdateState(),
    onOpenUpdates: () -> Unit = {}
) {
    val cfg = LocalConfiguration.current
    val isShortLandscape = cfg.screenHeightDp < 500
    val isCompactPhone = cfg.screenWidthDp < 360

    val barPadV = if (isShortLandscape) 3.dp else 6.dp
    val barPadH = if (isCompactPhone) 8.dp else 12.dp
    val btnHeight = if (isShortLandscape) 36.dp else 44.dp
    val btnPadH = if (isCompactPhone) 8.dp else 10.dp

    Surface(
        color = MixDeckColors.ChassisSurface,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("top_bar")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = barPadH, vertical = barPadV),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(if (isShortLandscape) 28.dp else 32.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(MixDeckColors.StripSurface)
                        .border(1.dp, MixDeckColors.ControlBorder, RoundedCornerShape(6.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "MD",
                        color = MixDeckColors.AccentAmber,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 11.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "MixDeck",
                        color = MixDeckColors.TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = if (isShortLandscape) 13.sp else 14.sp,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                    val srLabel = if (telemetry.sampleRate % 1000 == 0) {
                        "${telemetry.sampleRate / 1000}kHz"
                    } else {
                        "${"%.1f".format(telemetry.sampleRate / 1000f)}kHz"
                    }
                    Text(
                        text = if (telemetry.isRunning) {
                            "$srLabel | ${"%.1f".format(telemetry.estimatedLatencyMs)}ms"
                        } else {
                            "Engine Off"
                        },
                        style = TabularReadoutStyle.copy(
                            fontSize = 10.sp,
                            color = MixDeckColors.TextSecondary
                        ),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            CompositionLocalProvider(
                LocalMinimumInteractiveComponentSize provides if (isShortLandscape) Dp.Unspecified else 48.dp
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (isCompactPhone) 4.dp else 6.dp)
                ) {
                    if (
                        updateState.status == UpdateStatus.AVAILABLE ||
                        updateState.status == UpdateStatus.DOWNLOADING ||
                        updateState.status == UpdateStatus.READY_TO_INSTALL
                    ) {
                        val isReady = updateState.status == UpdateStatus.READY_TO_INSTALL
                        val chipBg = if (isReady) MixDeckColors.MeterGreen else MixDeckColors.StripSurface
                        val chipFg = if (isReady) MixDeckColors.ConsoleGround else MixDeckColors.AccentAmber
                        val chipBorder = if (isReady) MixDeckColors.MeterGreen else MixDeckColors.AccentAmber
                        Button(
                            onClick = onOpenUpdates,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = chipBg,
                                contentColor = chipFg
                            ),
                            border = BorderStroke(1.dp, chipBorder),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(
                                horizontal = if (isCompactPhone) 6.dp else 8.dp,
                                vertical = 0.dp
                            ),
                            modifier = Modifier
                                .height(btnHeight)
                                .testTag("btn_top_update")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SystemUpdateAlt,
                                contentDescription = "Pembaruan Aplikasi",
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = when (updateState.status) {
                                    UpdateStatus.READY_TO_INSTALL -> if (isCompactPhone) "INST" else "PASANG"
                                    UpdateStatus.DOWNLOADING -> "${updateState.downloadProgress}%"
                                    else -> "UPD"
                                },
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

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
                        contentPadding = PaddingValues(horizontal = btnPadH, vertical = 0.dp),
                        modifier = Modifier
                            .height(btnHeight)
                            .testTag("btn_engine_toggle")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PowerSettingsNew,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (telemetry.isRunning) "LIVE" else "START",
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    Button(
                        onClick = onStopAll,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MixDeckColors.MuteRed,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = btnPadH, vertical = 0.dp),
                        modifier = Modifier
                            .height(btnHeight)
                            .testTag("btn_stop_all")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Stop,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(
                            text = if (isCompactPhone) "STOP" else "STOP ALL",
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(MixDeckColors.ControlBorder)
        )
        }
    }
}

@Composable
fun PersistentBottomDock(
    activeTab: DockTab,
    onSelectTab: (DockTab) -> Unit
) {
    val cfg = LocalConfiguration.current
    val isShortLandscape = cfg.screenHeightDp < 500
    val dockHeight = if (isShortLandscape) 42.dp else 54.dp

    Surface(
        color = MixDeckColors.ChassisSurface,
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .testTag("bottom_dock")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(MixDeckColors.ControlBorder)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(dockHeight),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DockTab.entries.forEach { tab ->
                    val selected = tab == activeTab
                    val icon = when (tab) {
                        DockTab.MIXER -> Icons.Rounded.GraphicEq
                        DockTab.PADS -> Icons.Rounded.GridView
                        DockTab.EASY -> Icons.Rounded.Dashboard
                        DockTab.WEB -> Icons.Rounded.Public
                        DockTab.METER -> Icons.Rounded.Speed
                        DockTab.AUDIO -> Icons.Rounded.SettingsInputComponent
                    }
                    val fg = if (selected) MixDeckColors.AmberText else MixDeckColors.TextSecondary
                    val bg = if (selected) MixDeckColors.AccentAmber.copy(alpha = 0.09f) else Color.Transparent

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .background(bg)
                            .clickable { onSelectTab(tab) }
                            .testTag("dock_${tab.name}")
                            .semantics { contentDescription = tab.label },
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.dp)
                                .background(if (selected) MixDeckColors.AccentAmber else Color.Transparent)
                        )
                        if (isShortLandscape) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = fg,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = tab.label,
                                    color = fg,
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        } else {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 2.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = fg,
                                    modifier = Modifier.size(19.dp)
                                )
                                Spacer(Modifier.height(1.dp))
                                Text(
                                    text = tab.label,
                                    color = fg,
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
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
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
        Surface(
            onClick = onClick,
            color = if (active) activeBg else MixDeckColors.ChassisSurface,
            contentColor = if (active) activeFg else MixDeckColors.TextPrimary,
            border = BorderStroke(1.dp, if (active) activeBg else MixDeckColors.ControlBorder),
            shape = RoundedCornerShape(6.dp),
            modifier = modifier
                .defaultMinSize(minWidth = 44.dp, minHeight = minHeight)
                .height(minHeight)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = label,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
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
            Text(
                text = label,
                fontSize = 12.sp,
                color = MixDeckColors.TextSecondary,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Text(valueText, style = TabularReadoutStyle, maxLines = 1, softWrap = false)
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
    modifier: Modifier = Modifier,
    faderTestTag: String? = null
) {
    var heightPx by remember { mutableStateOf(1f) }
    val faderPos = MixerMath.dbToFaderPos(faderDb)

    // Recessed Web-style fader & stereo meter well
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(MixDeckColors.ConsoleGround)
            .border(1.dp, MixDeckColors.WellBorder, RoundedCornerShape(8.dp))
            .padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Vertical Studio Fader Track
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .defaultMinSize(minWidth = 34.dp)
                .let { if (faderTestTag != null) it.testTag(faderTestTag) else it }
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
                val padY = 10.dp.toPx()
                val usableH = (size.height - padY * 2).coerceAtLeast(10f)

                // Unity 0 dB tick
                val zeroY = padY + usableH * (1f - 0.78f)
                drawLine(
                    color = MixDeckColors.ControlBorder.copy(alpha = 0.7f),
                    start = Offset(4.dp.toPx(), zeroY),
                    end = Offset(size.width - 4.dp.toPx(), zeroY),
                    strokeWidth = 1.dp.toPx()
                )

                // Clean recessed rail
                drawRoundRect(
                    color = Color(0xFF2C3646),
                    topLeft = Offset(trackX - 2.dp.toPx(), padY),
                    size = Size(4.dp.toPx(), usableH),
                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                )

                val thumbY = padY + usableH * (1f - faderPos)
                val capW = (size.width - 4.dp.toPx()).coerceIn(24.dp.toPx(), 32.dp.toPx())
                val capH = 18.dp.toPx()
                val capLeft = (size.width - capW) * 0.5f
                val capTop = (thumbY - capH * 0.5f).coerceIn(1.dp.toPx(), size.height - capH - 1.dp.toPx())
                val capFill = if (accentColor == MixDeckColors.AccentAmber) MixDeckColors.AccentAmber else Color(0xFFE2E8F0)

                drawRoundRect(
                    color = MixDeckColors.ChassisSurface,
                    topLeft = Offset(capLeft - 1.5.dp.toPx(), capTop - 1.5.dp.toPx()),
                    size = Size(capW + 3.dp.toPx(), capH + 3.dp.toPx()),
                    cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
                )
                drawRoundRect(
                    color = capFill,
                    topLeft = Offset(capLeft, capTop),
                    size = Size(capW, capH),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )
            }
        }

        // Stereo Segmented LED Meter + Clip Indicator
        Column(
            modifier = Modifier
                .width(15.dp)
                .fillMaxHeight(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(if (meter.clipped) MixDeckColors.MuteRed else Color(0xFF1B222D))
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
