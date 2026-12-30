package id.mixdeck.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.mixdeck.app.model.AudioDeviceItem
import id.mixdeck.app.model.MixerUiState
import id.mixdeck.app.ui.theme.MixDeckColors

@Composable
fun AudioRoutingScreen(
    state: MixerUiState,
    onRequestMicPermission: () -> Unit,
    onToggleEngine: () -> Unit,
    onToggleMicMonitor: (Boolean) -> Unit,
    onRefreshDevices: () -> Unit,
    onSelectInput: (Int) -> Unit,
    onSelectOutput: (Int) -> Unit,
    onOpenKitManager: () -> Unit
) {
    val hasUsbDevice = (state.inputDevices + state.outputDevices).any { it.isUsb }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MixDeckColors.ConsoleGround)
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Engine & Mic Permission Card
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
                            contentColor = if (state.telemetry.isRunning) androidx.compose.ui.graphics.Color.White else MixDeckColors.ConsoleGround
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
                            text = "Turn OFF when using phone speaker to prevent acoustic feedback howl.",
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

        // Input & Output Device Routing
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
                        modifier = Modifier.fillMaxWidth()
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

        // Kits & Session Shortcut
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
                    Text("Active Kit: ${state.activeKitName}", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text(
                        text = "${state.savedKits.size} saved custom kits on device",
                        fontSize = 12.sp,
                        color = MixDeckColors.TextSecondary
                    )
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
                    Text("Manage Kits", fontSize = 12.sp, fontWeight = FontWeight.Bold)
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
                        Text(dev.name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text(dev.typeLabel, fontSize = 11.sp, color = MixDeckColors.TextSecondary)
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
