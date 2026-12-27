package com.example.haptics

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.example.R
import com.example.data.BuiltInPreset
import com.example.data.PatternCategory
import kotlin.math.roundToInt
import kotlin.math.roundToLong

enum class HardwareCapability {
    FULL_AMPLITUDE,
    BASIC_VIBRATOR,
    NO_MOTOR
}

class VibrationEngine(context: Context) {

    private val appContext = context.applicationContext

    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val manager = appContext.getSystemService(VibratorManager::class.java)
        manager?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    val capability: HardwareCapability = when {
        vibrator == null || !vibrator.hasVibrator() -> HardwareCapability.NO_MOTOR
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && vibrator.hasAmplitudeControl() ->
            HardwareCapability.FULL_AMPLITUDE
        else -> HardwareCapability.BASIC_VIBRATOR
    }

    fun startSpeedMode(
        speedHz: Float,
        intensityPercent: Int,
        continuous: Boolean
    ) {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return

        val clampedIntensity = intensityPercent.coerceIn(10, 100)
        val amplitude = ((clampedIntensity / 100f) * 255f).roundToInt().coerceIn(1, 255)

        if (continuous) {
            val timings = longArrayOf(1200L)
            val amplitudes = intArrayOf(amplitude)
            vibrateWaveform(v, timings, amplitudes, repeatIndex = 0)
            return
        }

        val clampedHz = speedHz.coerceIn(0.5f, 16f)
        val periodMs = (1000f / clampedHz).roundToLong().coerceIn(60L, 2000L)
        // Duty cycle scales smoothly so fast speeds feel crisp and slow speeds feel distinct
        val dutyRatio = when {
            clampedHz <= 2f -> 0.40f
            clampedHz <= 6f -> 0.45f
            clampedHz <= 11f -> 0.50f
            else -> 0.55f
        }
        val onMs = (periodMs * dutyRatio).roundToLong().coerceAtLeast(24L)
        val offMs = (periodMs - onMs).coerceAtLeast(24L)

        val timings = longArrayOf(onMs, offMs)
        val amplitudes = intArrayOf(amplitude, 0)
        vibrateWaveform(v, timings, amplitudes, repeatIndex = 0)
    }

    fun playPattern(
        durationsMs: List<Long>,
        amplitudes: List<Int>,
        speedMultiplier: Float = 1f,
        repeatLoop: Boolean = true
    ) {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        val count = minOf(durationsMs.size, amplitudes.size)
        if (count == 0) return

        val safeSpeed = speedMultiplier.coerceIn(0.25f, 4f)
        val scaledTimings = LongArray(count) { i ->
            (durationsMs[i] / safeSpeed).roundToLong().coerceIn(15L, 10000L)
        }
        val clampedAmps = IntArray(count) { i ->
            amplitudes[i].coerceIn(0, 255)
        }

        val repeatIndex = if (repeatLoop) 0 else -1
        vibrateWaveform(v, scaledTimings, clampedAmps, repeatIndex)
    }

    fun startManualPress(intensityPercent: Int = 85) {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        val amplitude = ((intensityPercent.coerceIn(15, 100) / 100f) * 255f).roundToInt().coerceIn(1, 255)
        vibrateWaveform(v, longArrayOf(5000L), intArrayOf(amplitude), repeatIndex = 0)
    }

    fun playShortClick() {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            v.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            v.vibrate(VibrationEffect.createOneShot(25L, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            @Suppress("DEPRECATION")
            v.vibrate(25L)
        }
    }

    fun stop() {
        try {
            vibrator?.cancel()
        } catch (_: SecurityException) {
            // Gracefully ignore if device blocks cancel in restricted state
        }
    }

    private fun vibrateWaveform(
        v: Vibrator,
        timings: LongArray,
        amplitudes: IntArray,
        repeatIndex: Int
    ) {
        try {
            v.cancel()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val safeAmplitudes = if (v.hasAmplitudeControl()) {
                    amplitudes
                } else {
                    IntArray(amplitudes.size) { i ->
                        if (amplitudes[i] > 0) VibrationEffect.DEFAULT_AMPLITUDE else 0
                    }
                }
                val effect = VibrationEffect.createWaveform(timings, safeAmplitudes, repeatIndex)
                v.vibrate(effect)
            } else {
                // Legacy API 24-25 expects [delay, vibrate, sleep, vibrate, ...]
                val legacyList = mutableListOf<Long>()
                var expectingVibrate = false // index 0 is initial delay
                legacyList.add(0L)
                for (i in timings.indices) {
                    val isVibrate = amplitudes[i] > 0
                    if (isVibrate != expectingVibrate) {
                        legacyList.add(timings[i])
                        expectingVibrate = !expectingVibrate
                    } else {
                        val lastIdx = legacyList.lastIndex
                        legacyList[lastIdx] = legacyList[lastIdx] + timings[i]
                    }
                }
                @Suppress("DEPRECATION")
                v.vibrate(legacyList.toLongArray(), repeatIndex)
            }
        } catch (_: Exception) {
            // Ignore hardware vibration failures on emulators or restricted devices
        }
    }

    companion object {
        val builtInPresets: List<BuiltInPreset> = listOf(
            BuiltInPreset(
                key = "heartbeat",
                titleResId = R.string.preset_heartbeat,
                category = PatternCategory.RHYTHM,
                durationsMs = listOf(110L, 120L, 140L, 580L),
                amplitudes = listOf(220, 0, 175, 0),
                repeatLoop = true
            ),
            BuiltInPreset(
                key = "ocean_wave",
                titleResId = R.string.preset_wave,
                category = PatternCategory.RELAX,
                durationsMs = listOf(180L, 220L, 260L, 220L, 180L, 260L),
                amplitudes = listOf(70, 140, 235, 160, 85, 0),
                repeatLoop = true
            ),
            BuiltInPreset(
                key = "steady_pulse",
                titleResId = R.string.preset_pulse,
                category = PatternCategory.MASSAGE,
                durationsMs = listOf(220L, 160L),
                amplitudes = listOf(215, 0),
                repeatLoop = true
            ),
            BuiltInPreset(
                key = "sos",
                titleResId = R.string.preset_sos,
                category = PatternCategory.ALERT,
                durationsMs = listOf(
                    120L, 100L, 120L, 100L, 120L, 260L,
                    340L, 120L, 340L, 120L, 340L, 260L,
                    120L, 100L, 120L, 100L, 120L, 600L
                ),
                amplitudes = listOf(
                    240, 0, 240, 0, 240, 0,
                    255, 0, 255, 0, 255, 0,
                    240, 0, 240, 0, 240, 0
                ),
                repeatLoop = true
            ),
            BuiltInPreset(
                key = "raindrops",
                titleResId = R.string.preset_rain,
                category = PatternCategory.RELAX,
                durationsMs = listOf(45L, 140L, 60L, 220L, 40L, 90L, 55L, 310L),
                amplitudes = listOf(130, 0, 180, 0, 110, 0, 160, 0),
                repeatLoop = true
            ),
            BuiltInPreset(
                key = "cascade",
                titleResId = R.string.preset_cascade,
                category = PatternCategory.MASSAGE,
                durationsMs = listOf(240L, 180L, 160L, 120L, 100L, 80L, 70L, 60L, 240L),
                amplitudes = listOf(120, 0, 165, 0, 210, 0, 255, 0, 0),
                repeatLoop = true
            )
        )
    }
}
