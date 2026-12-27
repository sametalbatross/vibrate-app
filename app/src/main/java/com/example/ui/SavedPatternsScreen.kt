package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Loop
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.PatternCategory
import com.example.data.VibrationPattern
import com.example.ui.components.WaveformTimelineCanvas
import com.example.ui.components.categoryLabel
import com.example.ui.components.formatDurationMs
import java.util.Locale

@Composable
fun SavedPatternsScreen(
    patternsState: UiState<List<VibrationPattern>>,
    searchQuery: String,
    selectedFilter: LibraryFilter,
    playbackSource: PlaybackSource,
    playheadStepIndex: Int,
    onSearchChange: (String) -> Unit,
    onFilterChange: (LibraryFilter) -> Unit,
    onTogglePlay: (VibrationPattern) -> Unit,
    onToggleFavorite: (VibrationPattern) -> Unit,
    onEditPattern: (VibrationPattern) -> Unit,
    onDeletePattern: (VibrationPattern) -> Unit,
    onCreateFirstClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var pendingDeletePattern by remember { mutableStateOf<VibrationPattern?>(null) }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        when (patternsState) {
            is UiState.Loading -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = stringResource(R.string.saved_loading),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            is UiState.Error -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 520.dp)
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = patternsState.message,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )
                }
            }

            is UiState.Success -> {
                val allPatterns = patternsState.data
                val filteredPatterns = remember(allPatterns, searchQuery, selectedFilter) {
                    allPatterns.filter { pattern ->
                        val matchesQuery = searchQuery.isBlank() ||
                            pattern.name.contains(searchQuery.trim(), ignoreCase = true)
                        val matchesFilter = when (selectedFilter) {
                            LibraryFilter.ALL -> true
                            LibraryFilter.FAVORITES -> pattern.favorite
                            LibraryFilter.RELAX -> pattern.resolvedCategory() == PatternCategory.RELAX
                            LibraryFilter.MASSAGE -> pattern.resolvedCategory() == PatternCategory.MASSAGE
                            LibraryFilter.RHYTHM -> pattern.resolvedCategory() == PatternCategory.RHYTHM
                            LibraryFilter.ALERT -> pattern.resolvedCategory() == PatternCategory.ALERT
                            LibraryFilter.CUSTOM -> pattern.resolvedCategory() == PatternCategory.CUSTOM
                        }
                        matchesQuery && matchesFilter
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 720.dp),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (allPatterns.isNotEmpty()) {
                        item(key = "search_and_filters") {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = searchQuery,
                                    onValueChange = onSearchChange,
                                    placeholder = { Text(stringResource(R.string.saved_search_hint)) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Search,
                                            contentDescription = null
                                        )
                                    },
                                    singleLine = true,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("saved_search_input")
                                )

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    LibraryFilter.entries.forEach { filter ->
                                        FilterChip(
                                            selected = selectedFilter == filter,
                                            onClick = { onFilterChange(filter) },
                                            label = { Text(libraryFilterLabel(filter)) },
                                            modifier = Modifier
                                                .height(48.dp)
                                                .testTag("library_filter_${filter.name}")
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (filteredPatterns.isEmpty()) {
                        item(key = "empty_state") {
                            EmptyLibraryCard(
                                hasAnyPatterns = allPatterns.isNotEmpty(),
                                onCreateFirstClick = onCreateFirstClick
                            )
                        }
                    } else {
                        items(
                            items = filteredPatterns,
                            key = { it.id.ifBlank { it.name } }
                        ) { pattern ->
                            val isPlaying = playbackSource is PlaybackSource.SavedPattern &&
                                playbackSource.patternId == pattern.id
                            SavedPatternCard(
                                pattern = pattern,
                                isPlaying = isPlaying,
                                activeStepIndex = if (isPlaying) playheadStepIndex else -1,
                                onTogglePlay = { onTogglePlay(pattern) },
                                onToggleFavorite = { onToggleFavorite(pattern) },
                                onEdit = { onEditPattern(pattern) },
                                onDelete = { pendingDeletePattern = pattern }
                            )
                        }
                    }

                    item(key = "saved_bottom_spacer") {
                        Spacer(Modifier.height(20.dp))
                    }
                }
            }
        }
    }

    pendingDeletePattern?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeletePattern = null },
            title = { Text(stringResource(R.string.saved_delete_confirm_title)) },
            text = { Text(stringResource(R.string.saved_delete_confirm_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        onDeletePattern(target)
                        pendingDeletePattern = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_delete_pattern_button")
                ) {
                    Text(stringResource(R.string.saved_delete))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingDeletePattern = null },
                    modifier = Modifier.testTag("cancel_delete_pattern_button")
                ) {
                    Text(stringResource(R.string.dialog_cancel))
                }
            }
        )
    }
}

@Composable
private fun SavedPatternCard(
    pattern: VibrationPattern,
    isPlaying: Boolean,
    activeStepIndex: Int,
    onTogglePlay: () -> Unit,
    onToggleFavorite: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val steps = remember(pattern.durationsMs, pattern.amplitudes) { pattern.toSteps() }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = if (isPlaying) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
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
        modifier = Modifier
            .fillMaxWidth()
            .testTag("saved_pattern_card_${pattern.id}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = pattern.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = categoryLabel(pattern.resolvedCategory()),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        Text(
                            text = "${formatDurationMs(pattern.totalDurationMs)} • ${
                                String.format(Locale.US, "%.1fx", pattern.speedMultiplier)
                            }",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (pattern.repeatLoop) {
                            Icon(
                                imageVector = Icons.Rounded.Loop,
                                contentDescription = stringResource(R.string.studio_loop_label),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }

                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier.testTag("favorite_pattern_${pattern.id}")
                ) {
                    Icon(
                        imageVector = if (pattern.favorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                        contentDescription = stringResource(R.string.saved_favorite),
                        tint = if (pattern.favorite) {
                            MaterialTheme.colorScheme.tertiary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }

            WaveformTimelineCanvas(
                steps = steps,
                activeStepIndex = activeStepIndex,
                modifier = Modifier.height(42.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalButton(
                    onClick = onTogglePlay,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("play_pattern_${pattern.id}")
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(
                            if (isPlaying) R.string.saved_stop else R.string.saved_play
                        )
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier.testTag("edit_pattern_${pattern.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = stringResource(R.string.saved_edit)
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("delete_pattern_${pattern.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = stringResource(R.string.saved_delete),
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyLibraryCard(
    hasAnyPatterns: Boolean,
    onCreateFirstClick: () -> Unit
) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_haptic_wave_hero_1798365031819)
    } else {
        null
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            AsyncImage(
                model = R.drawable.img_haptic_wave_hero_1798365031819,
                contentDescription = stringResource(R.string.auth_hero_desc),
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(16.dp))
            )

            Text(
                text = stringResource(R.string.saved_empty_title),
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center
            )

            Text(
                text = stringResource(R.string.saved_empty_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            if (!hasAnyPatterns) {
                Button(
                    onClick = onCreateFirstClick,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .height(50.dp)
                        .testTag("create_first_pattern_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.saved_create_first))
                }
            }
        }
    }
}

@Composable
private fun libraryFilterLabel(filter: LibraryFilter): String = when (filter) {
    LibraryFilter.ALL -> stringResource(R.string.category_all)
    LibraryFilter.FAVORITES -> stringResource(R.string.category_favorites)
    LibraryFilter.RELAX -> stringResource(R.string.category_relax)
    LibraryFilter.MASSAGE -> stringResource(R.string.category_massage)
    LibraryFilter.RHYTHM -> stringResource(R.string.category_rhythm)
    LibraryFilter.ALERT -> stringResource(R.string.category_alert)
    LibraryFilter.CUSTOM -> stringResource(R.string.category_custom)
}
