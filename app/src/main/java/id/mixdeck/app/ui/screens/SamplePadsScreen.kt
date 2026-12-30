package id.mixdeck.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.mixdeck.app.model.ImportStatus
import id.mixdeck.app.model.MixerUiState
import id.mixdeck.app.model.PadColorPreset
import id.mixdeck.app.model.PadPlayMode
import id.mixdeck.app.model.PadState
import id.mixdeck.app.model.SavedKitSummary
import id.mixdeck.app.ui.components.LabeledSlider
import id.mixdeck.app.ui.components.TactileToggleButton
import id.mixdeck.app.ui.theme.MixDeckColors
import id.mixdeck.app.ui.theme.TabularReadoutStyle

@Composable
fun SamplePadsScreen(
    state: MixerUiState,
    onSelectBank: (Int) -> Unit,
    onToggleEditMode: () -> Unit,
    onOpenKitManager: () -> Unit,
    onStopAll: () -> Unit,
    onPadDown: (Int) -> Unit,
    onPadUp: (Int) -> Unit,
    onOpenPadEditor: (Int) -> Unit,
    onDismissImportError: () -> Unit
) {
    val bankLabels = listOf("A", "B", "C", "D")
    val bankOffset = state.selectedPadBank * 16
    val bankPads = state.pads.subList(bankOffset, bankOffset + 16)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MixDeckColors.ConsoleGround)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Bank & Kit Toolbar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            bankLabels.forEachIndexed { idx, label ->
                TactileToggleButton(
                    label = "Bank $label",
                    active = state.selectedPadBank == idx,
                    activeBg = MixDeckColors.AccentAmber,
                    activeFg = MixDeckColors.ConsoleGround,
                    onClick = { onSelectBank(idx) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                onClick = onOpenKitManager,
                color = MixDeckColors.ChassisSurface,
                border = BorderStroke(1.dp, MixDeckColors.ControlBorder),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Kit: ${state.activeKitName}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MixDeckColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.Rounded.Save,
                        contentDescription = "Manage Kits",
                        tint = MixDeckColors.AccentAmber,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Button(
                onClick = onToggleEditMode,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (state.padEditMode) MixDeckColors.SoloCyan else MixDeckColors.StripSurface,
                    contentColor = if (state.padEditMode) MixDeckColors.ConsoleGround else MixDeckColors.TextPrimary
                ),
                border = BorderStroke(1.dp, if (state.padEditMode) MixDeckColors.SoloCyan else MixDeckColors.ControlBorder),
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 12.dp),
                modifier = Modifier.height(44.dp)
            ) {
                Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (state.padEditMode) "Editing" else "Edit", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }

            Button(
                onClick = onStopAll,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MixDeckColors.MuteRed,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 10.dp),
                modifier = Modifier.height(44.dp)
            ) {
                Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(2.dp))
                Text("Stop", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        // Import Loading / Error Banner (R-27)
        when (val status = state.importStatus) {
            is ImportStatus.Loading -> {
                Surface(
                    color = MixDeckColors.ChassisSurface,
                    border = BorderStroke(1.dp, MixDeckColors.AccentAmber),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(status.targetLabel, fontSize = 12.sp, color = MixDeckColors.TextPrimary)
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth(),
                            color = MixDeckColors.AccentAmber,
                            trackColor = MixDeckColors.StripSurface
                        )
                    }
                }
            }
            is ImportStatus.Error -> {
                Surface(
                    color = MixDeckColors.MuteRed,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = status.message,
                            color = Color.White,
                            fontSize = 12.sp,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onDismissImportError) {
                            Icon(Icons.Rounded.Close, contentDescription = "Dismiss error", tint = Color.White)
                        }
                    }
                }
            }
            ImportStatus.Idle -> Unit
        }

        // 4x4 Sample Pad Matrix
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            for (row in 0 until 4) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    for (col in 0 until 4) {
                        val pad = bankPads[row * 4 + col]
                        val isActive = ((state.telemetry.activePadsMask ushr pad.index) and 1L) == 1L
                        SamplePadTile(
                            pad = pad,
                            isPlaying = isActive,
                            editMode = state.padEditMode,
                            onDown = { onPadDown(pad.index) },
                            onUp = { onPadUp(pad.index) },
                            onEdit = { onOpenPadEditor(pad.index) },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SamplePadTile(
    pad: PadState,
    isPlaying: Boolean,
    editMode: Boolean,
    onDown: () -> Unit,
    onUp: () -> Unit,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier
) {
    val preset = PadColorPreset.fromId(pad.colorId)
    val bgColor = if (pad.hasAudio) Color(preset.bgHex) else MixDeckColors.ChassisSurface
    val fgColor = if (pad.hasAudio) Color(preset.fgHex) else MixDeckColors.TextSecondary
    val borderColor = when {
        isPlaying -> Color.White
        editMode -> MixDeckColors.SoloCyan
        pad.hasAudio -> bgColor
        else -> MixDeckColors.ControlBorder
    }

    val gestureMod = if (editMode || !pad.hasAudio) {
        Modifier.clickable { onEdit() }
    } else {
        Modifier.pointerInput(pad.index, pad.mode) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                onDown()
                waitForUpOrCancellation()
                onUp()
            }
        }
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(bgColor)
            .border(if (isPlaying) 2.5.dp else 1.dp, borderColor, RoundedCornerShape(10.dp))
            .then(gestureMod)
            .padding(8.dp)
    ) {
        if (!pad.hasAudio) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Assign pad ${pad.index + 1}",
                    tint = MixDeckColors.TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Load",
                    fontSize = 11.sp,
                    color = MixDeckColors.TextSecondary
                )
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = pad.mode.shortLabel,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = fgColor.copy(alpha = 0.85f)
                    )
                    if (pad.chokeGroup > 0) {
                        Text(
                            text = "C${pad.chokeGroup}",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = fgColor
                        )
                    }
                }
                Text(
                    text = pad.label.ifBlank { "Pad ${pad.index + 1}" },
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = fgColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (isPlaying) "PLAYING" else if (editMode) "TAP EDIT" else "${(pad.volume * 100).toInt()}%",
                    style = TabularReadoutStyle.copy(
                        fontSize = 10.sp,
                        color = fgColor.copy(alpha = 0.85f)
                    )
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PadEditorSheet(
    pad: PadState,
    onDismiss: () -> Unit,
    onPickFile: (Int) -> Unit,
    onUpdateMeta: (label: String?, colorId: String?, volume: Float?, mode: PadPlayMode?, chokeGroup: Int?) -> Unit,
    onClearPad: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var labelText by remember(pad.index, pad.label) { mutableStateOf(pad.label) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MixDeckColors.ChassisSurface,
        contentColor = MixDeckColors.TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Pad ${pad.index + 1} Settings",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close pad editor", tint = MixDeckColors.TextPrimary)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = { onPickFile(pad.index) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MixDeckColors.AccentAmber,
                        contentColor = MixDeckColors.ConsoleGround
                    ),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Import Audio", fontWeight = FontWeight.Bold)
                }
                if (pad.hasAudio) {
                    Button(
                        onClick = {
                            onClearPad()
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MixDeckColors.MuteRed,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Clear pad", modifier = Modifier.size(18.dp))
                    }
                }
            }

            OutlinedTextField(
                value = labelText,
                onValueChange = {
                    labelText = it.take(18)
                    onUpdateMeta(labelText, null, null, null, null)
                },
                label = { Text("Pad Label") },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = MixDeckColors.TextPrimary,
                    unfocusedTextColor = MixDeckColors.TextPrimary,
                    focusedBorderColor = MixDeckColors.AccentAmber,
                    unfocusedBorderColor = MixDeckColors.ControlBorder,
                    focusedLabelColor = MixDeckColors.AccentAmber,
                    unfocusedLabelColor = MixDeckColors.TextSecondary
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Text("Pad Color", fontSize = 12.sp, color = MixDeckColors.TextSecondary, fontWeight = FontWeight.Medium)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PadColorPreset.entries.forEach { preset ->
                    val selected = pad.colorId == preset.id
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(preset.bgHex))
                            .border(
                                width = if (selected) 2.5.dp else 1.dp,
                                color = if (selected) Color.White else MixDeckColors.ControlBorder,
                                shape = RoundedCornerShape(6.dp)
                            )
                            .clickable { onUpdateMeta(null, preset.id, null, null, null) }
                    )
                }
            }

            LabeledSlider(
                label = "Pad Volume",
                valueText = "${(pad.volume * 100).toInt()}%",
                value = pad.volume,
                valueRange = 0f..1.5f,
                onValueChange = { v -> onUpdateMeta(null, null, v, null, null) }
            )

            Text("Play Mode", fontSize = 12.sp, color = MixDeckColors.TextSecondary, fontWeight = FontWeight.Medium)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                PadPlayMode.entries.forEach { m ->
                    TactileToggleButton(
                        label = m.fullLabel,
                        active = pad.mode == m,
                        activeBg = MixDeckColors.AccentAmber,
                        activeFg = MixDeckColors.ConsoleGround,
                        onClick = { onUpdateMeta(null, null, null, m, null) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Text("Choke Group (stops other pads in same group)", fontSize = 12.sp, color = MixDeckColors.TextSecondary)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                (0..4).forEach { grp ->
                    TactileToggleButton(
                        label = if (grp == 0) "Off" else "G$grp",
                        active = pad.chokeGroup == grp,
                        activeBg = MixDeckColors.SoloCyan,
                        activeFg = MixDeckColors.ConsoleGround,
                        onClick = { onUpdateMeta(null, null, null, null, grp) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
fun KitManagerDialog(
    activeKitName: String,
    savedKits: List<SavedKitSummary>,
    onDismiss: () -> Unit,
    onSaveKit: (String) -> Unit,
    onLoadKit: (String) -> Unit,
    onDeleteKit: (String) -> Unit,
    onRestoreStarter: () -> Unit
) {
    var kitNameInput by remember { mutableStateOf(activeKitName) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MixDeckColors.ChassisSurface,
        titleContentColor = MixDeckColors.TextPrimary,
        textContentColor = MixDeckColors.TextPrimary,
        title = { Text("Sample Kit Presets", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = kitNameInput,
                    onValueChange = { kitNameInput = it.take(28) },
                    label = { Text("Kit Name") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = MixDeckColors.TextPrimary,
                        unfocusedTextColor = MixDeckColors.TextPrimary,
                        focusedBorderColor = MixDeckColors.AccentAmber,
                        unfocusedBorderColor = MixDeckColors.ControlBorder
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { onSaveKit(kitNameInput) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MixDeckColors.AccentAmber,
                            contentColor = MixDeckColors.ConsoleGround
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                    ) {
                        Text("Save Current", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                    Button(
                        onClick = onRestoreStarter,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MixDeckColors.StripSurface,
                            contentColor = MixDeckColors.TextPrimary
                        ),
                        border = BorderStroke(1.dp, MixDeckColors.ControlBorder),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                    ) {
                        Text("Starter Kit", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }

                if (savedKits.isEmpty()) {
                    Surface(
                        color = MixDeckColors.ConsoleGround,
                        border = BorderStroke(1.dp, MixDeckColors.ControlBorder),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No custom kits saved yet. Enter a name above and tap Save Current.",
                            fontSize = 12.sp,
                            color = MixDeckColors.TextSecondary,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(savedKits, key = { it.fileName }) { kit ->
                            Surface(
                                color = MixDeckColors.StripSurface,
                                border = BorderStroke(1.dp, MixDeckColors.ControlBorder),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable { onLoadKit(kit.fileName) }
                                    ) {
                                        Text(kit.name, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                        Text(
                                            text = "${kit.assignedPads} active pads",
                                            fontSize = 11.sp,
                                            color = MixDeckColors.TextSecondary
                                        )
                                    }
                                    TextButton(onClick = { onLoadKit(kit.fileName) }) {
                                        Text("Load", color = MixDeckColors.AccentAmber)
                                    }
                                    IconButton(onClick = { onDeleteKit(kit.fileName) }) {
                                        Icon(
                                            Icons.Rounded.Delete,
                                            contentDescription = "Delete ${kit.name}",
                                            tint = MixDeckColors.TextSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = MixDeckColors.AccentAmber)
            }
        }
    )
}
