package com.example.ui

import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.BuiltInPreset
import com.example.data.PatternCategory
import com.example.data.PatternConstraints
import com.example.data.PatternRepository
import com.example.data.PatternStep
import com.example.data.VibrationPattern
import com.example.haptics.HardwareCapability
import com.example.haptics.VibrationEngine
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import kotlin.math.roundToLong

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface PlaybackSource {
    data object Idle : PlaybackSource
    data object LiveMotor : PlaybackSource
    data class Preset(val key: String) : PlaybackSource
    data object StudioPreview : PlaybackSource
    data class SavedPattern(val patternId: String) : PlaybackSource
}

enum class LibraryFilter {
    ALL,
    FAVORITES,
    RELAX,
    MASSAGE,
    RHYTHM,
    ALERT,
    CUSTOM
}

enum class StudioEvent {
    SAVED,
    UPDATED,
    DELETED,
    MAX_STEPS_REACHED,
    EMPTY_PATTERN,
    ERROR_GENERIC
}

data class MotorControlState(
    val speedHz: Float = 4.0f,
    val intensityPercent: Int = 80,
    val continuousMode: Boolean = false,
    val hardwareCapability: HardwareCapability = HardwareCapability.FULL_AMPLITUDE
)

data class StudioDraftState(
    val editingPatternId: String? = null,
    val editingFavorite: Boolean = false,
    val name: String = "",
    val category: PatternCategory = PatternCategory.CUSTOM,
    val speedMultiplier: Float = 1.0f,
    val repeatLoop: Boolean = true,
    val defaultIntensityPercent: Int = 85,
    val steps: List<PatternStep> = defaultStarterSteps(),
    val isRecording: Boolean = false,
    val isPadPressed: Boolean = false,
    val isSaving: Boolean = false
) {
    val totalDurationMs: Long get() = steps.sumOf { it.durationMs }
    val hasActivePulse: Boolean get() = steps.any { !it.isPause }
}

private fun defaultStarterSteps(): List<PatternStep> = listOf(
    PatternStep(id = 1L, durationMs = 180L, amplitude = 210),
    PatternStep(id = 2L, durationMs = 140L, amplitude = 0),
    PatternStep(id = 3L, durationMs = 320L, amplitude = 255),
    PatternStep(id = 4L, durationMs = 260L, amplitude = 0)
)

class VibrationViewModel(
    private val repository: PatternRepository,
    private val vibrationEngine: VibrationEngine,
    private val currentUserId: String
) : ViewModel() {

    val savedPatternsState: StateFlow<UiState<List<VibrationPattern>>> =
        repository.observePatterns(currentUserId)
            .map<List<VibrationPattern>, UiState<List<VibrationPattern>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing patterns", rootError)
                emit(UiState.Error(rootError.message ?: "Desenler yüklenemedi"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    private val _motorState = MutableStateFlow(
        MotorControlState(hardwareCapability = vibrationEngine.capability)
    )
    val motorState: StateFlow<MotorControlState> = _motorState.asStateFlow()

    private val _playbackSource = MutableStateFlow<PlaybackSource>(PlaybackSource.Idle)
    val playbackSource: StateFlow<PlaybackSource> = _playbackSource.asStateFlow()

    private val _playheadStepIndex = MutableStateFlow(-1)
    val playheadStepIndex: StateFlow<Int> = _playheadStepIndex.asStateFlow()

    private val _studioDraft = MutableStateFlow(StudioDraftState())
    val studioDraft: StateFlow<StudioDraftState> = _studioDraft.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _libraryFilter = MutableStateFlow(LibraryFilter.ALL)
    val libraryFilter: StateFlow<LibraryFilter> = _libraryFilter.asStateFlow()

    private val _events = MutableSharedFlow<StudioEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<StudioEvent> = _events.asSharedFlow()

    private var playheadJob: Job? = null
    private var nextStepId: Long = 100L
    private var lastTouchEventTimestampMs: Long? = null

    // --- Live Motor Controls ---

    fun toggleLiveMotor() {
        if (_playbackSource.value is PlaybackSource.LiveMotor) {
            stopAllPlayback()
        } else {
            startLiveMotor()
        }
    }

    fun startLiveMotor() {
        cancelPlayhead()
        val state = _motorState.value
        _playbackSource.value = PlaybackSource.LiveMotor
        vibrationEngine.startSpeedMode(
            speedHz = state.speedHz,
            intensityPercent = state.intensityPercent,
            continuous = state.continuousMode
        )
    }

    fun updateSpeedHz(newSpeedHz: Float) {
        val clamped = newSpeedHz.coerceIn(0.5f, 16f)
        _motorState.update { it.copy(speedHz = clamped, continuousMode = false) }
        if (_playbackSource.value is PlaybackSource.LiveMotor) {
            startLiveMotor()
        }
    }

    fun updateIntensityPercent(percent: Int) {
        val clamped = percent.coerceIn(15, 100)
        _motorState.update { it.copy(intensityPercent = clamped) }
        if (_playbackSource.value is PlaybackSource.LiveMotor) {
            startLiveMotor()
        }
    }

    fun setContinuousMode(enabled: Boolean) {
        _motorState.update { it.copy(continuousMode = enabled) }
        if (_playbackSource.value is PlaybackSource.LiveMotor) {
            startLiveMotor()
        }
    }

    fun togglePreset(preset: BuiltInPreset) {
        val current = _playbackSource.value
        if (current is PlaybackSource.Preset && current.key == preset.key) {
            stopAllPlayback()
            return
        }
        val intensityScale = _motorState.value.intensityPercent / 100f
        val scaledAmps = preset.amplitudes.map { amp ->
            if (amp <= 0) 0 else (amp * intensityScale).roundToInt().coerceIn(25, 255)
        }
        _playbackSource.value = PlaybackSource.Preset(preset.key)
        vibrationEngine.playPattern(
            durationsMs = preset.durationsMs,
            amplitudes = scaledAmps,
            speedMultiplier = 1f,
            repeatLoop = preset.repeatLoop
        )
        launchPlayhead(preset.durationsMs, 1f, preset.repeatLoop)
    }

    // --- Studio Tap-to-Record & Step Editor ---

    fun toggleRecording() {
        val currentlyRecording = _studioDraft.value.isRecording
        if (currentlyRecording) {
            stopRecording()
        } else {
            stopAllPlayback()
            lastTouchEventTimestampMs = null
            _studioDraft.update {
                it.copy(
                    isRecording = true,
                    isPadPressed = false,
                    steps = emptyList()
                )
            }
        }
    }

    fun stopRecording() {
        vibrationEngine.stop()
        lastTouchEventTimestampMs = null
        _studioDraft.update {
            it.copy(isRecording = false, isPadPressed = false)
        }
    }

    fun onRecordPadPressDown() {
        val draft = _studioDraft.value
        val now = SystemClock.elapsedRealtime()

        if (!draft.isRecording) {
            stopAllPlayback()
            lastTouchEventTimestampMs = now
            _studioDraft.update {
                it.copy(
                    isRecording = true,
                    isPadPressed = true,
                    steps = emptyList()
                )
            }
            vibrationEngine.startManualPress(draft.defaultIntensityPercent)
            return
        }

        if (draft.steps.size >= PatternConstraints.MAX_STEPS) {
            _events.tryEmit(StudioEvent.MAX_STEPS_REACHED)
            stopRecording()
            return
        }

        val previousRelease = lastTouchEventTimestampMs
        val updatedSteps = draft.steps.toMutableList()
        if (previousRelease != null && updatedSteps.isNotEmpty() && updatedSteps.size < PatternConstraints.MAX_STEPS) {
            val pauseMs = (now - previousRelease).coerceIn(
                PatternConstraints.MIN_STEP_DURATION_MS,
                PatternConstraints.MAX_STEP_DURATION_MS
            )
            updatedSteps.add(PatternStep(id = nextStepId++, durationMs = pauseMs, amplitude = 0))
        }
        lastTouchEventTimestampMs = now
        _studioDraft.update { it.copy(steps = updatedSteps, isPadPressed = true) }
        vibrationEngine.startManualPress(draft.defaultIntensityPercent)
    }

    fun onRecordPadRelease() {
        val draft = _studioDraft.value
        vibrationEngine.stop()
        if (!draft.isRecording || !draft.isPadPressed) {
            _studioDraft.update { it.copy(isPadPressed = false) }
            return
        }

        val now = SystemClock.elapsedRealtime()
        val pressStart = lastTouchEventTimestampMs ?: now
        val pressMs = (now - pressStart).coerceIn(
            35L,
            PatternConstraints.MAX_STEP_DURATION_MS
        )
        lastTouchEventTimestampMs = now

        val amp = ((draft.defaultIntensityPercent / 100f) * 255f).roundToInt().coerceIn(25, 255)
        if (draft.steps.size < PatternConstraints.MAX_STEPS) {
            val newStep = PatternStep(id = nextStepId++, durationMs = pressMs, amplitude = amp)
            _studioDraft.update {
                it.copy(
                    steps = it.steps + newStep,
                    isPadPressed = false
                )
            }
        } else {
            _studioDraft.update { it.copy(isPadPressed = false) }
            _events.tryEmit(StudioEvent.MAX_STEPS_REACHED)
        }
    }

    fun addStudioStep(isPause: Boolean) {
        val draft = _studioDraft.value
        if (draft.steps.size >= PatternConstraints.MAX_STEPS) {
            _events.tryEmit(StudioEvent.MAX_STEPS_REACHED)
            return
        }
        val amp = if (isPause) {
            0
        } else {
            ((draft.defaultIntensityPercent / 100f) * 255f).roundToInt().coerceIn(30, 255)
        }
        val duration = if (isPause) 150L else 220L
        _studioDraft.update {
            it.copy(
                steps = it.steps + PatternStep(id = nextStepId++, durationMs = duration, amplitude = amp)
            )
        }
        if (!isPause) vibrationEngine.playShortClick()
    }

    fun updateStudioStep(stepId: Long, durationMs: Long, amplitude: Int) {
        val clampedDur = durationMs.coerceIn(
            PatternConstraints.MIN_STEP_DURATION_MS,
            PatternConstraints.MAX_STEP_DURATION_MS
        )
        val clampedAmp = amplitude.coerceIn(
            PatternConstraints.MIN_AMPLITUDE,
            PatternConstraints.MAX_AMPLITUDE
        )
        _studioDraft.update { draft ->
            draft.copy(
                steps = draft.steps.map { step ->
                    if (step.id == stepId) {
                        step.copy(durationMs = clampedDur, amplitude = clampedAmp)
                    } else {
                        step
                    }
                }
            )
        }
    }

    fun removeStudioStep(stepId: Long) {
        _studioDraft.update { draft ->
            draft.copy(steps = draft.steps.filterNot { it.id == stepId })
        }
    }

    fun clearStudioSteps() {
        stopRecording()
        if (_playbackSource.value is PlaybackSource.StudioPreview) {
            stopAllPlayback()
        }
        _studioDraft.update { it.copy(steps = emptyList()) }
    }

    fun startNewDraft() {
        stopRecording()
        if (_playbackSource.value is PlaybackSource.StudioPreview) {
            stopAllPlayback()
        }
        _studioDraft.value = StudioDraftState()
    }

    fun updateDraftMeta(
        name: String? = null,
        category: PatternCategory? = null,
        speedMultiplier: Float? = null,
        repeatLoop: Boolean? = null,
        defaultIntensityPercent: Int? = null
    ) {
        _studioDraft.update { draft ->
            draft.copy(
                name = name ?: draft.name,
                category = category ?: draft.category,
                speedMultiplier = speedMultiplier?.coerceIn(0.25f, 4f) ?: draft.speedMultiplier,
                repeatLoop = repeatLoop ?: draft.repeatLoop,
                defaultIntensityPercent = defaultIntensityPercent?.coerceIn(15, 100)
                    ?: draft.defaultIntensityPercent
            )
        }
        if (_playbackSource.value is PlaybackSource.StudioPreview) {
            playStudioPreview()
        }
    }

    fun toggleStudioPreview() {
        if (_playbackSource.value is PlaybackSource.StudioPreview) {
            stopAllPlayback()
        } else {
            playStudioPreview()
        }
    }

    private fun playStudioPreview() {
        stopRecording()
        val draft = _studioDraft.value
        if (draft.steps.isEmpty()) {
            _events.tryEmit(StudioEvent.EMPTY_PATTERN)
            return
        }
        val durations = draft.steps.map { it.durationMs }
        val amplitudes = draft.steps.map { it.amplitude }
        _playbackSource.value = PlaybackSource.StudioPreview
        vibrationEngine.playPattern(
            durationsMs = durations,
            amplitudes = amplitudes,
            speedMultiplier = draft.speedMultiplier,
            repeatLoop = draft.repeatLoop
        )
        launchPlayhead(durations, draft.speedMultiplier, draft.repeatLoop)
    }

    fun loadPatternIntoStudio(pattern: VibrationPattern) {
        stopAllPlayback()
        stopRecording()
        val loadedSteps = pattern.toSteps().map { step ->
            step.copy(id = nextStepId++)
        }
        _studioDraft.value = StudioDraftState(
            editingPatternId = pattern.id,
            editingFavorite = pattern.favorite,
            name = pattern.name,
            category = pattern.resolvedCategory(),
            speedMultiplier = pattern.speedMultiplier.toFloat().coerceIn(0.25f, 4f),
            repeatLoop = pattern.repeatLoop,
            steps = loadedSteps
        )
    }

    fun saveStudioPattern(
        name: String,
        category: PatternCategory,
        onSavedSuccess: () -> Unit
    ) {
        val draft = _studioDraft.value
        if (draft.steps.isEmpty() || !draft.hasActivePulse) {
            _events.tryEmit(StudioEvent.EMPTY_PATTERN)
            return
        }
        val cleanName = name.trim()
        if (cleanName.length !in PatternConstraints.MIN_NAME_LENGTH..PatternConstraints.MAX_NAME_LENGTH) {
            return
        }

        _studioDraft.update { it.copy(name = cleanName, category = category, isSaving = true) }

        viewModelScope.launch {
            val editingId = draft.editingPatternId
            val result = if (editingId == null) {
                repository.createPattern(
                    userId = currentUserId,
                    name = cleanName,
                    category = category,
                    speedMultiplier = draft.speedMultiplier.toDouble(),
                    repeatLoop = draft.repeatLoop,
                    steps = draft.steps
                ).map { Unit }
            } else {
                repository.updatePattern(
                    userId = currentUserId,
                    patternId = editingId,
                    name = cleanName,
                    category = category,
                    speedMultiplier = draft.speedMultiplier.toDouble(),
                    repeatLoop = draft.repeatLoop,
                    favorite = draft.editingFavorite,
                    steps = draft.steps
                )
            }

            _studioDraft.update { it.copy(isSaving = false) }
            if (result.isSuccess) {
                _events.tryEmit(if (editingId == null) StudioEvent.SAVED else StudioEvent.UPDATED)
                onSavedSuccess()
            } else {
                _events.tryEmit(StudioEvent.ERROR_GENERIC)
            }
        }
    }

    // --- Saved Patterns Library ---

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun updateLibraryFilter(filter: LibraryFilter) {
        _libraryFilter.value = filter
    }

    fun toggleSavedPatternPlayback(pattern: VibrationPattern) {
        val current = _playbackSource.value
        if (current is PlaybackSource.SavedPattern && current.patternId == pattern.id) {
            stopAllPlayback()
            return
        }
        val steps = pattern.toSteps()
        if (steps.isEmpty()) return

        val durations = steps.map { it.durationMs }
        val amplitudes = steps.map { it.amplitude }
        val speed = pattern.speedMultiplier.toFloat().coerceIn(0.25f, 4f)

        _playbackSource.value = PlaybackSource.SavedPattern(pattern.id)
        vibrationEngine.playPattern(
            durationsMs = durations,
            amplitudes = amplitudes,
            speedMultiplier = speed,
            repeatLoop = pattern.repeatLoop
        )
        launchPlayhead(durations, speed, pattern.repeatLoop)
    }

    fun toggleFavorite(pattern: VibrationPattern) {
        if (pattern.id.isBlank()) return
        viewModelScope.launch {
            val result = repository.toggleFavorite(
                userId = currentUserId,
                patternId = pattern.id,
                favorite = !pattern.favorite
            )
            if (result.isFailure) {
                _events.tryEmit(StudioEvent.ERROR_GENERIC)
            }
        }
    }

    fun deletePattern(pattern: VibrationPattern) {
        if (pattern.id.isBlank()) return
        val current = _playbackSource.value
        if (current is PlaybackSource.SavedPattern && current.patternId == pattern.id) {
            stopAllPlayback()
        }
        if (_studioDraft.value.editingPatternId == pattern.id) {
            _studioDraft.update { it.copy(editingPatternId = null, editingFavorite = false) }
        }
        viewModelScope.launch {
            val result = repository.deletePattern(currentUserId, pattern.id)
            if (result.isSuccess) {
                _events.tryEmit(StudioEvent.DELETED)
            } else {
                _events.tryEmit(StudioEvent.ERROR_GENERIC)
            }
        }
    }

    // --- Playback & Lifecycle ---

    fun stopAllPlayback() {
        cancelPlayhead()
        vibrationEngine.stop()
        _playbackSource.value = PlaybackSource.Idle
        _playheadStepIndex.value = -1
    }

    private fun launchPlayhead(
        durationsMs: List<Long>,
        speedMultiplier: Float,
        repeatLoop: Boolean
    ) {
        cancelPlayhead()
        val safeSpeed = speedMultiplier.coerceIn(0.25f, 4f)
        playheadJob = viewModelScope.launch {
            do {
                for (index in durationsMs.indices) {
                    if (!isActive) return@launch
                    _playheadStepIndex.value = index
                    val stepDelay = (durationsMs[index] / safeSpeed).roundToLong().coerceAtLeast(15L)
                    delay(stepDelay)
                }
            } while (repeatLoop && isActive)

            if (isActive) {
                _playheadStepIndex.value = -1
                _playbackSource.value = PlaybackSource.Idle
            }
        }
    }

    private fun cancelPlayhead() {
        playheadJob?.cancel()
        playheadJob = null
        _playheadStepIndex.value = -1
    }

    override fun onCleared() {
        super.onCleared()
        stopAllPlayback()
    }

    private companion object {
        const val TAG = "VibrationVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
