package id.mixdeck.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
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
import id.mixdeck.app.BuildConfig
import id.mixdeck.app.audio.ExternalMusicApp
import id.mixdeck.app.model.AudioDeviceItem
import id.mixdeck.app.model.BufferProfile
import id.mixdeck.app.model.MixerUiState
import id.mixdeck.app.model.UpdateStatus
import id.mixdeck.app.ui.theme.MixDeckColors
import id.mixdeck.app.ui.theme.TabularReadoutStyle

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
    onSelectBufferProfile: (BufferProfile) -> Unit = {},
    onOpenKitManager: () -> Unit,
    onOpenPresets: () -> Unit,
    onCheckAppUpdate: () -> Unit = {},
    onDownloadAppUpdate: () -> Unit = {},
    onInstallAppUpdate: (String) -> Unit = {},
    onDismissUpdateError: () -> Unit = {}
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
                BufferLatencyCard(state, onSelectBufferProfile)
                KitsShortcutCard(state, onOpenKitManager, onOpenPresets)
                AppUpdateCard(
                    state = state,
                    onCheckAppUpdate = onCheckAppUpdate,
                    onDownloadAppUpdate = onDownloadAppUpdate,
                    onInstallAppUpdate = onInstallAppUpdate,
                    onDismissUpdateError = onDismissUpdateError
                )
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
            BufferLatencyCard(state, onSelectBufferProfile)
            DeviceRoutingCard(state, onRefreshDevices, onSelectInput, onSelectOutput)
            KitsShortcutCard(state, onOpenKitManager, onOpenPresets)
            AppUpdateCard(
                state = state,
                onCheckAppUpdate = onCheckAppUpdate,
                onDownloadAppUpdate = onDownloadAppUpdate,
                onInstallAppUpdate = onInstallAppUpdate,
                onDismissUpdateError = onDismissUpdateError
            )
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
private fun BufferLatencyCard(
    state: MixerUiState,
    onSelectBufferProfile: (BufferProfile) -> Unit
) {
    val t = state.telemetry
    Surface(
        color = MixDeckColors.ChassisSurface,
        border = BorderStroke(1.dp, MixDeckColors.ControlBorder),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("card_buffer_latency")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Buffer Size & Latency", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Text(
                text = "Auto menyesuaikan USB OTG, kabel, dan Bluetooth. Pilih 1x untuk latensi terendah; naikkan jika suara pecah.",
                fontSize = 11.sp,
                color = MixDeckColors.TextSecondary
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                BufferProfile.entries.forEach { profile ->
                    val selected = state.bufferProfile == profile
                    Button(
                        onClick = { onSelectBufferProfile(profile) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (selected) MixDeckColors.AccentAmber else MixDeckColors.StripSurface,
                            contentColor = if (selected) MixDeckColors.ConsoleGround else MixDeckColors.TextPrimary
                        ),
                        border = BorderStroke(
                            1.dp,
                            if (selected) MixDeckColors.AccentAmber else MixDeckColors.ControlBorder
                        ),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 4.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .testTag("buf_profile_${profile.name}")
                    ) {
                        Text(
                            text = profile.shortLabel,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            Text(
                text = if (!t.isRunning) {
                    "Engine berhenti. Nyalakan engine untuk membaca jalur AAudio, ukuran buffer aktual, dan latensi in/out."
                } else {
                    val inPart = if (t.inputLatencyMs > 0f) " · In ${"%.1f".format(t.inputLatencyMs)} ms" else ""
                    "${t.audioApiLabel} · ${t.sharingLabel} · ${t.performanceLabel} · Buf ${t.bufferSizeFrames}/${t.bufferCapacityFrames}f (burst ${t.framesPerBurst}f) · Out ${"%.1f".format(t.estimatedLatencyMs)} ms$inPart · XRun ${t.xrunCount}"
                },
                style = TabularReadoutStyle.copy(
                    fontSize = 11.sp,
                    color = MixDeckColors.TextPrimary
                )
            )

            if (t.isRunning && (!t.isLowLatencyPath || !t.isExclusivePath)) {
                Text(
                    text = "Perangkat membuka output di mode ${t.sharingLabel}/${t.performanceLabel}. Di Samsung/Android, matikan Dolby Atmos atau SoundAlive untuk memangkas latensi headset & USB OTG.",
                    fontSize = 11.sp,
                    color = MixDeckColors.AccentAmber
                )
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
private fun AppUpdateCard(
    state: MixerUiState,
    onCheckAppUpdate: () -> Unit,
    onDownloadAppUpdate: () -> Unit,
    onInstallAppUpdate: (String) -> Unit,
    onDismissUpdateError: () -> Unit
) {
    val upd = state.appUpdate
    Surface(
        color = MixDeckColors.ChassisSurface,
        border = BorderStroke(
            1.dp,
            when (upd.status) {
                UpdateStatus.AVAILABLE -> MixDeckColors.AccentAmber
                UpdateStatus.READY_TO_INSTALL -> MixDeckColors.MeterGreen
                UpdateStatus.ERROR -> MixDeckColors.MuteRed
                else -> MixDeckColors.ControlBorder
            }
        ),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("card_app_update")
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
                    Text("Pembaruan Aplikasi", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text(
                        text = "Versi terpasang: v${BuildConfig.VERSION_NAME}",
                        fontSize = 12.sp,
                        color = MixDeckColors.TextSecondary
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.SystemUpdateAlt,
                    contentDescription = null,
                    tint = if (upd.status == UpdateStatus.READY_TO_INSTALL) {
                        MixDeckColors.MeterGreen
                    } else if (upd.status == UpdateStatus.AVAILABLE) {
                        MixDeckColors.AccentAmber
                    } else {
                        MixDeckColors.TextSecondary
                    },
                    modifier = Modifier.size(20.dp)
                )
            }

            when (upd.status) {
                UpdateStatus.IDLE -> {
                    Text(
                        text = "Cek rilis resmi MixDeck langsung dari aplikasi.",
                        fontSize = 12.sp,
                        color = MixDeckColors.TextSecondary
                    )
                    Button(
                        onClick = onCheckAppUpdate,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MixDeckColors.StripSurface,
                            contentColor = MixDeckColors.TextPrimary
                        ),
                        border = BorderStroke(1.dp, MixDeckColors.ControlBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("btn_check_update")
                    ) {
                        Text("Cek Update", fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }

                UpdateStatus.CHECKING -> {
                    LinearProgressIndicator(
                        color = MixDeckColors.AccentAmber,
                        trackColor = MixDeckColors.StripSurface,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "Memeriksa rilis terbaru...",
                        fontSize = 12.sp,
                        color = MixDeckColors.TextSecondary
                    )
                }

                UpdateStatus.UP_TO_DATE -> {
                    Surface(
                        color = MixDeckColors.StripSurface,
                        border = BorderStroke(1.dp, MixDeckColors.MeterGreen),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Aplikasi sudah memakai versi terbaru (v${BuildConfig.VERSION_NAME}).",
                            fontSize = 12.sp,
                            color = MixDeckColors.MeterGreen,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                    OutlinedButton(
                        onClick = onCheckAppUpdate,
                        border = BorderStroke(1.dp, MixDeckColors.ControlBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("btn_check_update")
                    ) {
                        Text("Cek Lagi", color = MixDeckColors.TextPrimary, maxLines = 1)
                    }
                }

                UpdateStatus.AVAILABLE -> {
                    val sizeLabel = if (upd.apkSizeBytes > 0L) {
                        " (${"%.1f".format(upd.apkSizeBytes / (1024f * 1024f))} MB)"
                    } else {
                        ""
                    }
                    Text(
                        text = "Tersedia versi baru v${upd.availableVersion ?: ""}$sizeLabel",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MixDeckColors.AccentAmber
                    )
                    if (upd.releaseNotes.isNotBlank()) {
                        Text(
                            text = upd.releaseNotes,
                            fontSize = 11.sp,
                            color = MixDeckColors.TextSecondary,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onDownloadAppUpdate,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MixDeckColors.AccentAmber,
                                contentColor = MixDeckColors.ConsoleGround
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("btn_download_update")
                        ) {
                            Text("Unduh Update", fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onCheckAppUpdate,
                            border = BorderStroke(1.dp, MixDeckColors.ControlBorder),
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        ) {
                            Text("Muat Ulang", color = MixDeckColors.TextPrimary, maxLines = 1)
                        }
                    }
                }

                UpdateStatus.DOWNLOADING -> {
                    LinearProgressIndicator(
                        progress = { (upd.downloadProgress / 100f).coerceIn(0f, 1f) },
                        color = MixDeckColors.AccentAmber,
                        trackColor = MixDeckColors.StripSurface,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "Mengunduh APK v${upd.availableVersion ?: ""} (${upd.downloadProgress}%)",
                        fontSize = 12.sp,
                        color = MixDeckColors.TextPrimary
                    )
                }

                UpdateStatus.READY_TO_INSTALL -> {
                    Text(
                        text = "Paket APK v${upd.availableVersion ?: ""} siap dipasang.",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MixDeckColors.MeterGreen
                    )
                    Button(
                        onClick = { upd.downloadedApkPath?.let(onInstallAppUpdate) },
                        enabled = !upd.downloadedApkPath.isNullOrBlank(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MixDeckColors.MeterGreen,
                            contentColor = MixDeckColors.ConsoleGround
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("btn_install_update")
                    ) {
                        Text("Pasang Sekarang", fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }

                UpdateStatus.ERROR -> {
                    Surface(
                        color = MixDeckColors.StripSurface,
                        border = BorderStroke(1.dp, MixDeckColors.MuteRed),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = upd.errorMessage ?: "Gagal memeriksa pembaruan.",
                            fontSize = 12.sp,
                            color = MixDeckColors.MuteRed,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                if (upd.downloadUrl != null && upd.availableVersion != null) {
                                    onDownloadAppUpdate()
                                } else {
                                    onCheckAppUpdate()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MixDeckColors.StripSurface,
                                contentColor = MixDeckColors.TextPrimary
                            ),
                            border = BorderStroke(1.dp, MixDeckColors.ControlBorder),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("btn_retry_update")
                        ) {
                            Text("Coba Lagi", fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onDismissUpdateError,
                            border = BorderStroke(1.dp, MixDeckColors.ControlBorder),
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        ) {
                            Text("Tutup", color = MixDeckColors.TextPrimary, maxLines = 1)
                        }
                    }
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
