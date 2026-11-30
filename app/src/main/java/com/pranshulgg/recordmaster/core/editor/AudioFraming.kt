package com.pranshulgg.recordmaster.core.editor

import kotlin.math.ceil

/** Pure frame/time conversions shared by the PCM editor renderer. */
internal object AudioFraming {

    fun msToFrames(ms: Long, sampleRate: Int): Long =
        ceil(ms.toDouble() * sampleRate / 1_000.0).toLong().coerceAtLeast(0L)

    fun msToFrames(ms: Double, sampleRate: Int): Long =
        ceil(ms * sampleRate / 1_000.0).toLong().coerceAtLeast(0L)

    fun framesToMs(frames: Long, sampleRate: Int): Long =
        frames * 1_000L / sampleRate
}
