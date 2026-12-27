package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.BuiltInPreset
import com.example.data.PatternStep
import com.example.haptics.HardwareCapability
import com.example.haptics.VibrationEngine
import com.example.ui.components.PulseOrbDial
import com.example.ui.components.WaveformTimelineCanvas
import com.example.ui.components.categoryLabel
import java.util.Locale
import kotlin.math.roundToInt

private data class SpeedPresetOption(
    val labelResId: Int,
    val speedHz: Float,
    val testTag: String
)

private val SpeedPresets = listOf(
    SpeedPresetOption(R.string.motor_speed_very_slow, 1.0f, "speed_preset_very_slow"),
    SpeedPresetOption(R.string.motor_speed_slow, 2.5f, "speed_preset_slow"),
    SpeedPresetOption(R.string.motor_speed_medium, 5.0f, "speed_preset_medium"),
    SpeedPresetOption(R.string.motor_speed_fast, 9.0f, "speed_preset_fast"),
    SpeedPresetOption(R.string.motor_speed_turbo, 14.0f, "speed_preset_turbo")
)

@Composable
fun MotorScreen(
    motorState: MotorControlState,
    playbackSource: PlaybackSource,
    playheadStepIndex: Int,
    onToggleMotor: () -> Unit,
    onSpeedChange: (Float) -> Unit,
    onIntensityChange: (Int) -> Unit,
    onContinuousModeChange: (Boolean) -> Unit,
    onTogglePreset: (BuiltInPreset) -> Unit,
    modifier: Modifier = Modifier
) {
    val isLiveMotorActive = playbackSource is PlaybackSource.LiveMotor
    val isAnyActive = playbackSource !is PlaybackSource.Idle

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            item(key = "hardware_badge") {
                HardwareStatusPill(capability = motorState.hardwareCapability)
            }

            item(key = "orb_console") {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (isLiveMotorActive) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        }
                    ),
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (isAnyActive) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Vibration,
                                        contentDescription = null,
                                        tint = if (isAnyActive) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = stringResource(
                                            if (isAnyActive) R.string.motor_status_active
                                            else R.string.motor_status_idle
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isAnyActive) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                            }

                            Text(
                                text = if (motorState.continuousMode) {
                                    "∞  •  %${motorState.intensityPercent}"
                                } else {
                                    String.format(
                                        Locale.US,
                                        "%.1f Hz  •  %%%d",
                                        motorState.speedHz,
                                        motorState.intensityPercent
                                    )
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }

                        PulseOrbDial(
                            isActive = isLiveMotorActive,
                            speedHz = motorState.speedHz,
                            intensityPercent = motorState.intensityPercent,
                            continuousMode = motorState.continuousMode,
                            onToggle = onToggleMotor
                        )

                        // Pulse vs Continuous Mode selector
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            FilterChip(
                                selected = !motorState.continuousMode,
                                onClick = { onContinuousModeChange(false) },
                                label = {
                                    Text(
                                        text = stringResource(R.string.motor_pulse_mode),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.GraphicEq,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    selectedLeadingIconColor = MaterialTheme.colorScheme.primary
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("mode_pulse_chip")
                            )

                            FilterChip(
                                selected = motorState.continuousMode,
                                onClick = { onContinuousModeChange(true) },
                                label = {
                                    Text(
                                        text = stringResource(R.string.motor_continuous_mode),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Waves,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    selectedLeadingIconColor = MaterialTheme.colorScheme.secondary
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("mode_continuous_chip")
                            )
                        }
                    }
                }
            }

            item(key = "speed_and_intensity_controls") {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Speed Header
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Speed,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = stringResource(R.string.motor_speed_label),
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                            Text(
                                text = if (motorState.continuousMode) {
                                    stringResource(R.string.motor_continuous_mode)
                                } else {
                                    String.format(Locale.US, "%.1f darbe/sn", motorState.speedHz)
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        // Quick speed chips
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SpeedPresets.forEach { preset ->
                                val selected = !motorState.continuousMode &&
                                    kotlin.math.abs(motorState.speedHz - preset.speedHz) < 0.45f
                                FilterChip(
                                    selected = selected,
                                    onClick = { onSpeedChange(preset.speedHz) },
                                    label = { Text(stringResource(preset.labelResId)) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag(preset.testTag)
                                )
                            }
                        }

                        // Continuous Speed Slider
                        Slider(
                            value = motorState.speedHz,
                            onValueChange = onSpeedChange,
                            valueRange = 0.5f..16f,
                            enabled = !motorState.continuousMode,
                            colors = SliderDefaults.colors(
                                thumbColor = MaterialTheme.colorScheme.primary,
                                activeTrackColor = MaterialTheme.colorScheme.primary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("motor_speed_slider")
                        )

                        Spacer(Modifier.height(2.dp))

                        // Intensity Header
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Bolt,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = stringResource(R.string.motor_intensity_label),
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                            Text(
                                text = "%${motorState.intensityPercent}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }

                        Slider(
                            value = motorState.intensityPercent.toFloat(),
                            onValueChange = { onIntensityChange(it.roundToInt()) },
                            valueRange = 15f..100f,
                            colors = SliderDefaults.colors(
                                thumbColor = MaterialTheme.colorScheme.secondary,
                                activeTrackColor = MaterialTheme.colorScheme.secondary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("motor_intensity_slider")
                        )
                    }
                }
            }

            item(key = "presets_header") {
                Text(
                    text = stringResource(R.string.motor_presets_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            item(key = "presets_grid") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    VibrationEngine.builtInPresets.chunked(2).forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            rowItems.forEach { preset ->
                                val isPlaying = playbackSource is PlaybackSource.Preset &&
                                    playbackSource.key == preset.key
                                PresetCard(
                                    preset = preset,
                                    isPlaying = isPlaying,
                                    activeStepIndex = if (isPlaying) playheadStepIndex else -1,
                                    onClick = { onTogglePreset(preset) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (rowItems.size == 1) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            item(key = "bottom_spacer") {
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun HardwareStatusPill(capability: HardwareCapability) {
    val textRes = when (capability) {
        HardwareCapability.FULL_AMPLITUDE -> R.string.motor_hardware_supported
        HardwareCapability.BASIC_VIBRATOR -> R.string.motor_hardware_basic
        HardwareCapability.NO_MOTOR -> R.string.motor_hardware_missing
    }
    val containerColor = when (capability) {
        HardwareCapability.FULL_AMPLITUDE -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
        HardwareCapability.BASIC_VIBRATOR -> MaterialTheme.colorScheme.surfaceContainerHigh
        HardwareCapability.NO_MOTOR -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f)
    }
    val contentColor = when (capability) {
        HardwareCapability.FULL_AMPLITUDE -> MaterialTheme.colorScheme.secondary
        HardwareCapability.BASIC_VIBRATOR -> MaterialTheme.colorScheme.onSurfaceVariant
        HardwareCapability.NO_MOTOR -> MaterialTheme.colorScheme.tertiary
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Vibration,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = stringResource(textRes),
                style = MaterialTheme.typography.bodySmall,
                color = contentColor
            )
        }
    }
}

@Composable
private fun PresetCard(
    preset: BuiltInPreset,
    isPlaying: Boolean,
    activeStepIndex: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val steps = remember(preset) {
        preset.durationsMs.zip(preset.amplitudes).mapIndexed { index, (dur, amp) ->
            PatternStep(id = index.toLong(), durationMs = dur, amplitude = amp)
        }
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = if (isPlaying) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        border = BorderStroke(
            width = if (isPlaying) 1.5.dp else 1.dp,
            color = if (isPlaying) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        modifier = modifier.testTag("preset_card_${preset.key}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = categoryLabel(preset.category),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isPlaying) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                    contentDescription = stringResource(
                        if (isPlaying) R.string.saved_stop else R.string.saved_play
                    ),
                    tint = if (isPlaying) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    modifier = Modifier.size(20.dp)
                )
            }

            Text(
                text = stringResource(preset.titleResId),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            WaveformTimelineCanvas(
                steps = steps,
                activeStepIndex = activeStepIndex,
                modifier = Modifier.height(34.dp)
            )
        }
    }
}
