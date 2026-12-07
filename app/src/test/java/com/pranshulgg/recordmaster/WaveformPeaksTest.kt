package com.pranshulgg.recordmaster

import com.pranshulgg.recordmaster.core.audio.WavAudio
import com.pranshulgg.recordmaster.core.editor.WaveformPeaks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileOutputStream

/** Pure JVM checks for editor waveform peak extraction. */
class WaveformPeaksTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun peaksReflectPerBarAmplitude() {
        val frames = ShortArray(1_000) { index ->
            if (index < 500) 16_000.toShort() else 4_000.toShort()
        }
        val file = temporaryFolder.newFile("peaks.wav")
        file.writeBytes(ByteArray(44))
        FileOutputStream(file, true).use { output ->
            for (sample in frames) {
                val value = sample.toInt() and 0xFFFF
                output.write(value and 0xFF)
                output.write((value shr 8) and 0xFF)
            }
        }
        WavAudio.writeHeader(file, frames.size * 2L, 1_000, 1)

        val peaks = WaveformPeaks.fromWav(file, 2)

        assertEquals(2, peaks.size)
        assertTrue(peaks[0] > 0.4f)
        assertTrue(peaks[1] < 0.2f)
    }
}
