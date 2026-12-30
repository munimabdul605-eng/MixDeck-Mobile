package id.mixdeck.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.mixdeck.app.model.MixerPreset
import id.mixdeck.app.model.builtInMixerPresets
import id.mixdeck.app.ui.theme.MixDeckColors

@Composable
fun MixerPresetSheet(
    activePresetName: String,
    customPresets: List<MixerPreset>,
    onDismiss: () -> Unit,
    onApplyPreset: (MixerPreset) -> Unit,
    onSavePreset: (String) -> Unit,
    onDeletePreset: (String) -> Unit
) {
    val cfg = LocalConfiguration.current
    val isShortLandscape = cfg.screenHeightDp < 500
    var newPresetName by remember { mutableStateOf("") }
    val builtIns = remember { builtInMixerPresets() }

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
                    verticalArrangement = Arrangement.spacedBy(if (isShortLandscape) 8.dp else 10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Mixer & Vocal Presets",
                                fontSize = if (isShortLandscape) 16.sp else 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = MixDeckColors.TextPrimary
                            )
                            Text(
                                text = "Active: $activePresetName",
                                fontSize = 12.sp,
                                color = MixDeckColors.AccentAmber,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Close presets",
                                tint = MixDeckColors.TextPrimary
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = newPresetName,
                            onValueChange = { newPresetName = it.take(28) },
                            label = { Text("New Preset Name", fontSize = 12.sp) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = MixDeckColors.TextPrimary,
                                unfocusedTextColor = MixDeckColors.TextPrimary,
                                focusedBorderColor = MixDeckColors.AccentAmber,
                                unfocusedBorderColor = MixDeckColors.ControlBorder
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("preset_name_input")
                        )
                        Button(
                            onClick = {
                                val target = newPresetName.trim().ifEmpty { "Preset ${customPresets.size + 1}" }
                                onSavePreset(target)
                                newPresetName = ""
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MixDeckColors.AccentAmber,
                                contentColor = MixDeckColors.ConsoleGround
                            ),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("btn_save_preset")
                        ) {
                            Text("Save", fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, softWrap = false)
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Built-in Presets (Ready to Use)",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MixDeckColors.TextSecondary
                        )
                        builtIns.forEach { preset ->
                            PresetRowCard(
                                preset = preset,
                                selected = activePresetName == preset.name,
                                tag = "preset_builtin_${preset.id}",
                                onApply = { onApplyPreset(preset) },
                                onDelete = null
                            )
                        }

                        Text(
                            text = "Your Saved Presets",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MixDeckColors.TextSecondary,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                        if (customPresets.isEmpty()) {
                            Surface(
                                color = MixDeckColors.ConsoleGround,
                                border = BorderStroke(1.dp, MixDeckColors.ControlBorder),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "No custom presets saved yet. Tune any channel DSP and tap Save above.",
                                    fontSize = 12.sp,
                                    color = MixDeckColors.TextSecondary,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        } else {
                            customPresets.forEach { preset ->
                                PresetRowCard(
                                    preset = preset,
                                    selected = activePresetName == preset.name,
                                    tag = "preset_custom_${preset.id}",
                                    onApply = { onApplyPreset(preset) },
                                    onDelete = preset.fileName?.let { fn -> { onDeletePreset(fn) } }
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
private fun PresetRowCard(
    preset: MixerPreset,
    selected: Boolean,
    tag: String,
    onApply: () -> Unit,
    onDelete: (() -> Unit)?
) {
    Surface(
        onClick = onApply,
        color = MixDeckColors.StripSurface,
        border = BorderStroke(1.dp, if (selected) MixDeckColors.AccentAmber else MixDeckColors.ControlBorder),
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = preset.name,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) MixDeckColors.AccentAmber else MixDeckColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = preset.summary,
                    fontSize = 11.sp,
                    color = MixDeckColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (onDelete != null) {
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("btn_delete_${preset.id}")
                ) {
                    Icon(
                        Icons.Rounded.Delete,
                        contentDescription = "Delete preset ${preset.name}",
                        tint = MixDeckColors.TextSecondary
                    )
                }
            }
        }
    }
}
