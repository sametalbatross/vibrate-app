package com.example.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Loop
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.PatternCategory
import com.example.data.PatternConstraints
import com.example.data.PatternStep
import com.example.ui.components.WaveformTimelineCanvas
import com.example.ui.components.categoryLabel
import com.example.ui.components.formatDurationMs
import java.util.Locale
import kotlin.math.roundToInt

private enum class StudioEditorMode {
    TAP_PAD,
    STEP_EDITOR
}

@Composable
fun StudioScreen(
    draft: StudioDraftState,
    playbackSource: PlaybackSource,
    playheadStepIndex: Int,
    onToggleRecording: () -> Unit,
    onPadPressDown: () -> Unit,
    onPadRelease: () -> Unit,
    onAddStep: (Boolean) -> Unit,
    onUpdateStep: (Long, Long, Int) -> Unit,
    onRemoveStep: (Long) -> Unit,
    onClearSteps: () -> Unit,
    onStartNewDraft: () -> Unit,
    onUpdateDraftMeta: (
        speedMultiplier: Float?,
        repeatLoop: Boolean?,
        defaultIntensityPercent: Int?
    ) -> Unit,
    onTogglePreview: () -> Unit,
    onSavePattern: (String, PatternCategory, () -> Unit) -> Unit,
    modifier: Modifier = Modifier
) {
    var editorMode by rememberSaveable { mutableStateOf(StudioEditorMode.TAP_PAD) }
    var showSaveDialog by rememberSaveable { mutableStateOf(false) }

    val isPreviewPlaying = playbackSource is PlaybackSource.StudioPreview

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (draft.editingPatternId != null) {
                item(key = "editing_banner") {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.studio_editing_badge),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                                Text(
                                    text = draft.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                            TextButton(
                                onClick = onStartNewDraft,
                                modifier = Modifier.testTag("studio_new_pattern_button")
                            ) {
                                Text(stringResource(R.string.studio_new_pattern))
                            }
                        }
                    }
                }
            }

            // Timeline Preview Card
            item(key = "timeline_card") {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = stringResource(R.string.studio_timeline_title),
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "${draft.steps.size} adım • ${formatDurationMs(draft.totalDurationMs)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                IconButton(
                                    onClick = onClearSteps,
                                    enabled = draft.steps.isNotEmpty(),
                                    modifier = Modifier.testTag("studio_clear_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = stringResource(R.string.studio_clear)
                                    )
                                }

                                FilledTonalButton(
                                    onClick = onTogglePreview,
                                    enabled = draft.steps.isNotEmpty(),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("studio_preview_button")
                                ) {
                                    Icon(
                                        imageVector = if (isPreviewPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(
                                            if (isPreviewPlaying) R.string.studio_preview_stop
                                            else R.string.studio_preview_play
                                        )
                                    )
                                }
                            }
                        }

                        if (draft.steps.isEmpty()) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = stringResource(R.string.studio_timeline_empty),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        } else {
                            WaveformTimelineCanvas(
                                steps = draft.steps,
                                activeStepIndex = if (isPreviewPlaying) playheadStepIndex else -1
                            )
                        }
                    }
                }
            }

            // Mode Switcher (Tap & Record vs Step Editor)
            item(key = "mode_selector") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FilterChip(
                        selected = editorMode == StudioEditorMode.TAP_PAD,
                        onClick = { editorMode = StudioEditorMode.TAP_PAD },
                        label = { Text(stringResource(R.string.studio_mode_tap)) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.TouchApp,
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
                            .testTag("studio_tab_tap")
                    )

                    FilterChip(
                        selected = editorMode == StudioEditorMode.STEP_EDITOR,
                        onClick = { editorMode = StudioEditorMode.STEP_EDITOR },
                        label = { Text(stringResource(R.string.studio_mode_steps)) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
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
                            .testTag("studio_tab_steps")
                    )
                }
            }

            if (editorMode == StudioEditorMode.TAP_PAD) {
                item(key = "tap_pad_section") {
                    TapRecordPadCard(
                        draft = draft,
                        onToggleRecording = onToggleRecording,
                        onPadPressDown = onPadPressDown,
                        onPadRelease = onPadRelease,
                        onIntensityChange = { intensity ->
                            onUpdateDraftMeta(null, null, intensity)
                        }
                    )
                }
            } else {
                item(key = "step_add_actions") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { onAddStep(false) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("studio_add_pulse_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.studio_add_pulse))
                        }

                        OutlinedButton(
                            onClick = { onAddStep(true) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("studio_add_pause_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Pause,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.studio_add_pause))
                        }
                    }
                }

                itemsIndexed(
                    items = draft.steps,
                    key = { _, step -> step.id }
                ) { index, step ->
                    StepEditorCard(
                        index = index,
                        step = step,
                        isPlayingStep = isPreviewPlaying && index == playheadStepIndex,
                        onUpdate = { dur, amp -> onUpdateStep(step.id, dur, amp) },
                        onDelete = { onRemoveStep(step.id) }
                    )
                }
            }

            // Playback Speed & Loop settings
            item(key = "playback_options") {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.studio_playback_speed),
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = String.format(Locale.US, "%.2fx", draft.speedMultiplier),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        Slider(
                            value = draft.speedMultiplier,
                            onValueChange = { onUpdateDraftMeta(it, null, null) },
                            valueRange = 0.5f..3.0f,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("studio_speed_slider")
                        )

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
                                    imageVector = Icons.Rounded.Loop,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = stringResource(R.string.studio_loop_label),
                                    style = MaterialTheme.typography.titleSmall
                                )
                            }
                            Switch(
                                checked = draft.repeatLoop,
                                onCheckedChange = { onUpdateDraftMeta(null, it, null) },
                                modifier = Modifier.testTag("studio_loop_switch")
                            )
                        }
                    }
                }
            }

            // Save Primary Button
            item(key = "save_cta") {
                Button(
                    onClick = { showSaveDialog = true },
                    enabled = draft.hasActivePulse && !draft.isSaving,
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .testTag("studio_save_pattern_button")
                ) {
                    if (draft.isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.5.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Save,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = stringResource(
                                if (draft.editingPatternId == null) R.string.studio_save_button
                                else R.string.studio_update_button
                            ),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }

            item(key = "studio_bottom_spacer") {
                Spacer(Modifier.height(20.dp))
            }
        }
    }

    if (showSaveDialog) {
        SavePatternDialog(
            initialName = draft.name,
            initialCategory = draft.category,
            isEditing = draft.editingPatternId != null,
            isSaving = draft.isSaving,
            onDismiss = { showSaveDialog = false },
            onConfirm = { name, category ->
                onSavePattern(name, category) {
                    showSaveDialog = false
                }
            }
        )
    }
}

@Composable
private fun TapRecordPadCard(
    draft: StudioDraftState,
    onToggleRecording: () -> Unit,
    onPadPressDown: () -> Unit,
    onPadRelease: () -> Unit,
    onIntensityChange: (Int) -> Unit
) {
    val padColor by animateColorAsState(
        targetValue = when {
            draft.isPadPressed -> MaterialTheme.colorScheme.primary
            draft.isRecording -> MaterialTheme.colorScheme.primaryContainer
            else -> MaterialTheme.colorScheme.surfaceContainerHigh
        },
        label = "padColor"
    )
    val padScale by animateFloatAsState(
        targetValue = if (draft.isPadPressed) 0.96f else 1f,
        label = "padScale"
    )

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.motor_intensity_label) + ": %${draft.defaultIntensityPercent}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary
                )

                FilledTonalButton(
                    onClick = onToggleRecording,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("studio_toggle_record_button")
                ) {
                    Icon(
                        imageVector = if (draft.isRecording) Icons.Rounded.Stop else Icons.Rounded.FiberManualRecord,
                        contentDescription = null,
                        tint = if (draft.isRecording) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(
                            if (draft.isRecording) R.string.studio_record_stop
                            else R.string.studio_record_start
                        )
                    )
                }
            }

            Slider(
                value = draft.defaultIntensityPercent.toFloat(),
                onValueChange = { onIntensityChange(it.roundToInt()) },
                valueRange = 20f..100f,
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.secondary,
                    activeTrackColor = MaterialTheme.colorScheme.secondary
                ),
                modifier = Modifier.fillMaxWidth()
            )

            // Live tactile capture pad
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = padColor,
                border = BorderStroke(
                    width = 2.dp,
                    color = if (draft.isRecording || draft.isPadPressed) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.outline
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp)
                    .scale(padScale)
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onPress = {
                                onPadPressDown()
                                try {
                                    tryAwaitRelease()
                                } finally {
                                    onPadRelease()
                                }
                            }
                        )
                    }
                    .testTag("studio_tap_record_pad")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = if (draft.isPadPressed) Icons.Rounded.GraphicEq else Icons.Rounded.TouchApp,
                        contentDescription = null,
                        tint = if (draft.isPadPressed) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        modifier = Modifier.size(44.dp)
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = stringResource(
                            if (draft.isPadPressed) R.string.studio_tap_pad_active
                            else R.string.studio_tap_pad_idle
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        color = if (draft.isPadPressed) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        textAlign = TextAlign.Center
                    )
                }
            }

            Text(
                text = stringResource(R.string.studio_tap_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun StepEditorCard(
    index: Int,
    step: PatternStep,
    isPlayingStep: Boolean,
    onUpdate: (Long, Int) -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (isPlayingStep) {
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        border = BorderStroke(
            width = if (isPlayingStep) 1.5.dp else 1.dp,
            color = if (isPlayingStep) {
                MaterialTheme.colorScheme.secondary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        color = if (step.isPause) {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        } else {
                            MaterialTheme.colorScheme.primaryContainer
                        },
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "#${index + 1}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (step.isPause) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Text(
                        text = stringResource(
                            if (step.isPause) R.string.studio_step_pause
                            else R.string.studio_step_vibrate
                        ),
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = "${step.durationMs} ms",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("studio_delete_step_${step.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.studio_delete_step),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Duration slider (30ms .. 2000ms)
            Slider(
                value = step.durationMs.toFloat().coerceIn(30f, 2000f),
                onValueChange = { onUpdate(it.roundToInt().toLong(), step.amplitude) },
                valueRange = 30f..2000f,
                modifier = Modifier.fillMaxWidth()
            )

            // Intensity slider for vibration steps
            if (!step.isPause) {
                val intensityPct = ((step.amplitude / 255f) * 100f).roundToInt().coerceIn(10, 100)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "%$intensityPct",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Slider(
                        value = step.amplitude.toFloat().coerceIn(25f, 255f),
                        onValueChange = { onUpdate(step.durationMs, it.roundToInt()) },
                        valueRange = 25f..255f,
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun SavePatternDialog(
    initialName: String,
    initialCategory: PatternCategory,
    isEditing: Boolean,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String, PatternCategory) -> Unit
) {
    var name by rememberSaveable(initialName) { mutableStateOf(initialName) }
    var selectedCategory by rememberSaveable(initialCategory) { mutableStateOf(initialCategory) }
    var showError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = {
            Text(
                text = stringResource(
                    if (isEditing) R.string.dialog_edit_title else R.string.dialog_save_title
                ),
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        if (it.length <= PatternConstraints.MAX_NAME_LENGTH) {
                            name = it
                            showError = false
                        }
                    },
                    label = { Text(stringResource(R.string.dialog_name_label)) },
                    placeholder = { Text(stringResource(R.string.dialog_name_placeholder)) },
                    singleLine = true,
                    isError = showError,
                    supportingText = if (showError) {
                        { Text(stringResource(R.string.dialog_name_error)) }
                    } else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("save_pattern_name_input")
                )

                Text(
                    text = stringResource(R.string.dialog_category_label),
                    style = MaterialTheme.typography.titleSmall
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PatternCategory.entries.forEach { category ->
                        FilterChip(
                            selected = selectedCategory == category,
                            onClick = { selectedCategory = category },
                            label = { Text(categoryLabel(category)) },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("save_category_${category.raw}")
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = name.trim()
                    if (trimmed.length !in PatternConstraints.MIN_NAME_LENGTH..PatternConstraints.MAX_NAME_LENGTH) {
                        showError = true
                    } else {
                        onConfirm(trimmed, selectedCategory)
                    }
                },
                enabled = !isSaving,
                modifier = Modifier.testTag("save_pattern_confirm_button")
            ) {
                Text(stringResource(R.string.dialog_save_confirm))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isSaving,
                modifier = Modifier.testTag("save_pattern_cancel_button")
            ) {
                Text(stringResource(R.string.dialog_cancel))
            }
        }
    )
}
