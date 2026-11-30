package com.pranshulgg.recordmaster.core.editor

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt

/**
 * Overlap-add time stretch. Frames are moved, not resampled, so pitch is
 * preserved. This is intentionally small and deterministic; it is designed for
 * voice edits rather than music mastering.
 */
internal object TimeStretch {

    private const val WINDOW = 1_024

    fun stretch(
        input: ShortArray,
        channels: Int,
        speed: Float,
        targetFrames: Int
    ): ShortArray {
        require(channels > 0) { "Channel count must be positive" }
        require(speed.isFinite() && speed > 0f) { "Speed must be positive and finite" }
        require(targetFrames >= 0) { "Target frame count must not be negative" }
        require(input.size % channels == 0) { "Input must contain complete frames" }

        val inputFrames = input.size / channels
        if (targetFrames == 0 || inputFrames == 0) return ShortArray(0)
        if (speed == 1f) {
            return input.copyOfRange(0, minOf(inputFrames, targetFrames) * channels)
        }

        val window = FloatArray(WINDOW) { index ->
            (0.5 - 0.5 * cos(2.0 * PI * index / (WINDOW - 1))).toFloat()
        }
        val overlap = WINDOW / 2
        val inputHop = maxOf(1, (overlap * speed).roundToInt())
        val accumulator = FloatArray(targetFrames * channels)
        val weights = FloatArray(targetFrames)

        var inputOffset = 0
        var outputOffset = 0
        while (outputOffset < targetFrames && inputOffset < inputFrames) {
            val count = minOf(WINDOW, inputFrames - inputOffset)
            for (frame in 0 until count) {
                val outFrame = outputOffset + frame
                if (outFrame >= targetFrames) break
                val weight = if (frame < window.size) window[frame] else 0f
                weights[outFrame] += weight
                val inBase = (inputOffset + frame) * channels
                val outBase = outFrame * channels
                for (channel in 0 until channels) {
                    accumulator[outBase + channel] += input[inBase + channel] * weight
                }
            }
            inputOffset += inputHop
            outputOffset += overlap
        }

        return ShortArray(targetFrames * channels) { index ->
            val frame = index / channels
            val weight = weights[frame]
            val sample = if (weight > 0f) accumulator[index] / weight else 0f
            sample.roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
    }
}
