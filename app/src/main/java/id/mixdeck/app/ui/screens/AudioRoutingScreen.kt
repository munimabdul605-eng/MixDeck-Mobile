package id.mixdeck.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.mixdeck.app.audio.ExternalMusicApp
import id.mixdeck.app.model.AudioDeviceItem
import id.mixdeck.app.model.MixerUiState
import id.mixdeck.app.ui.theme.MixDeckColors

@Composable
fun AudioRoutingScreen(
    state: MixerUiState,
    onRequestMicPermission: () -> Unit,
    onToggleEngine: () -> Unit,
    onToggleMicMonitor: (Boolean) -> Unit,
    onToggleAppCapture: () -> Unit,
    onDismissCaptureError: () -> Unit,
    onOpenExternalMusicApp: (ExternalMusicApp) -> Unit,
    onSendMediaKey: (Int) -> Unit,
    onRefreshDevices: () -> Unit,
    onSelectInput: (Int) -> Unit,
    onSelectOutput: (Int) -> Unit,
    onOpenKitManager: () -> Unit,
    onOpenPresets: () -> Unit
) {
    val cfg = LocalConfiguration.current
    val isWide = cfg.screenWidthDp >= 600

    if (isWide) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .background(MixDeckColors.ConsoleGround)
                .padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EngineAndMicCard(state, onRequestMicPermission, onToggleEngine, onToggleMicMonitor)
                AppCaptureRoutingCard(state, onToggleAppCapture, onDismissCaptureError, onOpenExternalMusicApp, onSendMediaKey)
                KitsShortcutCard(state, onOpenKitManager, onOpenPresets)
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DeviceRoutingCard(state, onRefreshDevices, onSelectInput, onSelectOutput)
            }
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MixDeckColors.ConsoleGround)
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            EngineAndMicCard(state, onRequestMicPermission, onToggleEngine, onToggleMicMonitor)
            AppCaptureRoutingCard(state, onToggleAppCapture, onDismissCaptureError, onOpenExternalMusicApp, onSendMediaKey)
            DeviceRoutingCard(state, onRefreshDevices, onSelectInput, onSelectOutput)
            KitsShortcutCard(state, onOpenKitManager, onOpenPresets)
        }
    }
}

@Composable
private fun EngineAndMicCard(
    state: MixerUiState,
    onRequestMicPermission: () -> Unit,
    onToggleEngine: () -> Unit,
    onToggleMicMonitor: (Boolean) -> Unit
) {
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
                Column(modifier = Modifier.weight(1f)) {
                    Text("Oboe Audio Engine", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text(
                        text = if (state.telemetry.isRunning) {
                            "Running at ${state.telemetry.sampleRate} Hz (Background Service active)"
                        } else {
                            "Stopped. Start engine to process live mic, pads, and BGM."
                        },
                        fontSize = 12.sp,
                        color = MixDeckColors.TextSecondary
                    )
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = onToggleEngine,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (state.telemetry.isRunning) MixDeckColors.MuteRed else MixDeckColors.MeterGreen,
                        contentColor = if (state.telemetry.isRunning) Color.White else MixDeckColors.ConsoleGround
                    ),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.height(44.dp)
                ) {
                    Text(
                        text = if (state.telemetry.isRunning) "Stop" else "Start",
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        Icons.Rounded.Mic,
                        contentDescription = null,
                        tint = if (state.micPermissionGranted) MixDeckColors.MeterGreen else MixDeckColors.AccentAmber
                    )
                    Column {
                        Text("Microphone Permission", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Text(
                            text = if (state.micPermissionGranted) "Granted (Live mic channel enabled)" else "Not granted (Pads & BGM still work)",
                            fontSize = 11.sp,
                            color = MixDeckColors.TextSecondary
                        )
                    }
                }
                if (!state.micPermissionGranted) {
                    Button(
                        onClick = onRequestMicPermission,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MixDeckColors.AccentAmber,
                            contentColor = MixDeckColors.ConsoleGround
                        ),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.height(44.dp)
                    ) {
                        Text("Allow", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Mic Direct Monitor to Output", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    Text(
                        text = "Keep OFF when using phone speaker to prevent acoustic feedback howl.",
                        fontSize = 11.sp,
                        color = MixDeckColors.TextSecondary
                    )
                }
                Switch(
                    checked = state.micMonitorEnabled,
                    onCheckedChange = onToggleMicMonitor,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = MixDeckColors.ConsoleGround,
                        checkedTrackColor = MixDeckColors.AccentAmber
                    )
                )
            }
        }
    }
}

@Composable
private fun AppCaptureRoutingCard(
    state: MixerUiState,
    onToggleAppCapture: () -> Unit,
    onDismissCaptureError: () -> Unit,
    onOpenExternalMusicApp: (ExternalMusicApp) -> Unit,
    onSendMediaKey: (Int) -> Unit
) {
    Surface(
        color = MixDeckColors.ChassisSurface,
        border = BorderStroke(1.dp, if (state.appCaptureRunning) MixDeckColors.MeterGreen else MixDeckColors.ControlBorder),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("card_app_capture")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("App Audio Capture (Android 10+)", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text(
                        text = if (state.appCaptureRunning) {
                            "Capturing device media audio into Mixer APP channel (-12 dB default)."
                        } else {
                            "Capture YouTube, YMusic, or browser audio into Mixer APP channel. Apps blocking capture by OS policy stay muted; use the built-in Web tab as fallback."
                        },
                        fontSize = 11.sp,
                        color = MixDeckColors.TextSecondary
                    )
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = onToggleAppCapture,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (state.appCaptureRunning) MixDeckColors.MuteRed else MixDeckColors.SoloCyan,
                        contentColor = if (state.appCaptureRunning) Color.White else MixDeckColors.ConsoleGround
                    ),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.height(44.dp)
                ) {
                    Text(
                        text = if (state.appCaptureRunning) "Stop Cap" else "Capture",
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ExternalRemoteCluster(
                    installedAppIds = state.installedMusicAppIds,
                    compact = true,
                    onSendMediaKey = onSendMediaKey,
                    onOpenExternalMusicApp = onOpenExternalMusicApp,
                    useTestTags = false
                )
            }

            state.appCaptureError?.let { err ->
                Surface(
                    color = MixDeckColors.MuteRed,
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(err, color = Color.White, fontSize = 11.sp, modifier = Modifier.weight(1f))
                        IconButton(onClick = onDismissCaptureError, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = "Dismiss error", tint = Color.White)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DeviceRoutingCard(
    state: MixerUiState,
    onRefreshDevices: () -> Unit,
    onSelectInput: (Int) -> Unit,
    onSelectOutput: (Int) -> Unit
) {
    val hasUsbDevice = (state.inputDevices + state.outputDevices).any { it.isUsb }
    Surface(
        color = MixDeckColors.ChassisSurface,
        border = BorderStroke(1.dp, MixDeckColors.ControlBorder),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Audio Interface & USB OTG", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                IconButton(onClick = onRefreshDevices) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh audio devices", tint = MixDeckColors.AccentAmber)
                }
            }

            if (!hasUsbDevice) {
                Surface(
                    color = MixDeckColors.StripSurface,
                    border = BorderStroke(1.dp, MixDeckColors.ControlBorder),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("usb_empty_notice")
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Usb, contentDescription = null, tint = MixDeckColors.TextSecondary)
                        Text(
                            text = "No USB OTG audio interface detected. Connect a USB soundcard and tap Refresh.",
                            fontSize = 12.sp,
                            color = MixDeckColors.TextSecondary
                        )
                    }
                }
            }

            Text("Input Source (MIC)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MixDeckColors.AccentAmber)
            DeviceRadioList(
                devices = state.inputDevices,
                selectedId = state.selectedInputDeviceId,
                onSelect = onSelectInput
            )

            Spacer(Modifier.height(4.dp))
            Text("Output Destination (MASTER)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MixDeckColors.AccentAmber)
            DeviceRadioList(
                devices = state.outputDevices,
                selectedId = state.selectedOutputDeviceId,
                onSelect = onSelectOutput
            )
        }
    }
}

@Composable
private fun KitsShortcutCard(
    state: MixerUiState,
    onOpenKitManager: () -> Unit,
    onOpenPresets: () -> Unit
) {
    Surface(
        color = MixDeckColors.ChassisSurface,
        border = BorderStroke(1.dp, MixDeckColors.ControlBorder),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Kit: ${state.activeKitName} | Preset: ${state.activePresetName}", fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    text = "${state.savedKits.size} kits, ${state.customPresets.size} custom presets saved",
                    fontSize = 11.sp,
                    color = MixDeckColors.TextSecondary
                )
            }
            Spacer(Modifier.width(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(
                    onClick = onOpenPresets,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MixDeckColors.AccentAmber,
                        contentColor = MixDeckColors.ConsoleGround
                    ),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.height(44.dp)
                ) {
                    Text("Presets", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
                Button(
                    onClick = onOpenKitManager,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MixDeckColors.StripSurface,
                        contentColor = MixDeckColors.TextPrimary
                    ),
                    border = BorderStroke(1.dp, MixDeckColors.ControlBorder),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.height(44.dp)
                ) {
                    Text("Kits", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

@Composable
private fun DeviceRadioList(
    devices: List<AudioDeviceItem>,
    selectedId: Int,
    onSelect: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        devices.forEach { dev ->
            val selected = dev.id == selectedId
            Surface(
                color = if (selected) MixDeckColors.StripSurface else MixDeckColors.ConsoleGround,
                border = BorderStroke(1.dp, if (selected) MixDeckColors.AccentAmber else MixDeckColors.ControlBorder),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .clickable { onSelect(dev.id) }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = selected,
                        onClick = { onSelect(dev.id) },
                        colors = RadioButtonDefaults.colors(
                            selectedColor = MixDeckColors.AccentAmber,
                            unselectedColor = MixDeckColors.TextSecondary
                        )
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = dev.name,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = dev.typeLabel,
                            fontSize = 11.sp,
                            color = MixDeckColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (dev.isUsb) {
                        Icon(
                            Icons.Rounded.Usb,
                            contentDescription = "USB Audio",
                            tint = MixDeckColors.SoloCyan,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}
