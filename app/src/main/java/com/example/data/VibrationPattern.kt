package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class PatternCategory(val raw: String) {
    RELAX("RELAX"),
    MASSAGE("MASSAGE"),
    RHYTHM("RHYTHM"),
    ALERT("ALERT"),
    CUSTOM("CUSTOM");

    companion object {
        fun fromRaw(raw: String?): PatternCategory =
            entries.firstOrNull { it.raw == raw } ?: CUSTOM
    }
}

data class PatternStep(
    val id: Long,
    val durationMs: Long,
    val amplitude: Int // 0 = pause, 1..255 = active vibration strength
) {
    val isPause: Boolean get() = amplitude <= 0
}

@Keep
@IgnoreExtraProperties
data class VibrationPattern(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val category: String = PatternCategory.CUSTOM.raw,
    val speedMultiplier: Double = 1.0,
    val repeatLoop: Boolean = true,
    val favorite: Boolean = false,
    val durationsMs: List<Long> = emptyList(),
    val amplitudes: List<Long> = emptyList(),
    val totalDurationMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedCategory(): PatternCategory = PatternCategory.fromRaw(category)

    fun toSteps(): List<PatternStep> {
        val count = minOf(durationsMs.size, amplitudes.size)
        return List(count) { index ->
            PatternStep(
                id = index.toLong() + 1L,
                durationMs = durationsMs[index].coerceIn(10L, 10000L),
                amplitude = amplitudes[index].toInt().coerceIn(0, 255)
            )
        }
    }
}

data class BuiltInPreset(
    val key: String,
    val titleResId: Int,
    val category: PatternCategory,
    val durationsMs: List<Long>,
    val amplitudes: List<Int>,
    val repeatLoop: Boolean = true
)

object PatternConstraints {
    const val MIN_NAME_LENGTH = 1
    const val MAX_NAME_LENGTH = 60
    const val MIN_STEPS = 1
    const val MAX_STEPS = 64
    const val MIN_STEP_DURATION_MS = 10L
    const val MAX_STEP_DURATION_MS = 10000L
    const val MIN_TOTAL_DURATION_MS = 10L
    const val MAX_TOTAL_DURATION_MS = 600000L
    const val MIN_SPEED_MULTIPLIER = 0.25
    const val MAX_SPEED_MULTIPLIER = 4.0
    const val MIN_AMPLITUDE = 0
    const val MAX_AMPLITUDE = 255
}
