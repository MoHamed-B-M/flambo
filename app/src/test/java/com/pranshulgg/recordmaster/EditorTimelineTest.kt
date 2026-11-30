package com.pranshulgg.recordmaster

import com.pranshulgg.recordmaster.core.editor.EditHistory
import com.pranshulgg.recordmaster.core.editor.EditSession
import com.pranshulgg.recordmaster.core.editor.EditSource
import com.pranshulgg.recordmaster.core.editor.EditTimeline
import com.pranshulgg.recordmaster.core.editor.TimelineClip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Pure JVM checks for the non-destructive edit timeline. */
class EditorTimelineTest {

    private fun session(durations: List<Long>): EditSession {
        val source = EditSource(
            id = "a",
            displayName = "a.wav",
            file = File("a.wav"),
            sampleRate = 48_000,
            channels = 1,
            durationMs = durations.sum()
        )
        var cursor = 0L
        val clips = durations.mapIndexed { index, duration ->
            TimelineClip(
                id = "c$index",
                sourceId = source.id,
                startMs = cursor,
                sourceInMs = 0L,
                durationMs = duration
            ).also { cursor += duration }
        }
        return EditSession(sources = listOf(source), clips = clips)
    }

    @Test
    fun trimMovesSourceInPointAndShortensDuration() {
        val result = EditTimeline.trim(session(listOf(10_000L)), "c0", 2_000L, 8_000L)

        assertEquals(6_000L, EditTimeline.durationMs(result))
        assertEquals(2_000L, result.clips.single().sourceInMs)
        assertEquals(0L, result.clips.single().startMs)
    }

    @Test
    fun cutAcrossClipsRemovesRangeAndClosesGap() {
        val result = EditTimeline.cut(session(listOf(10_000L, 5_000L)), 8_000L, 12_000L)

        assertEquals(13_000L, EditTimeline.durationMs(result))
        assertEquals(listOf(0L, 8_000L, 10_000L), result.clips.map { it.startMs })
        assertEquals(listOf(8_000L, 2_000L, 3_000L), result.clips.map { it.durationMs })
        assertEquals(listOf(0L, 8_000L, 2_000L), result.clips.map { it.sourceInMs })
    }

    @Test
    fun insertSplitsTheContainingClipAndUsesTheRequestedSourceSpan() {
        val base = session(listOf(10_000L))
        val second = EditSource("b", "b.wav", File("b.wav"), 48_000, 1, 4_000L)
        val withSecondSource = base.copy(sources = base.sources + second)

        val result = EditTimeline.insert(withSecondSource, 4_000L, "b", 1_000L, 3_000L)

        assertEquals(12_000L, EditTimeline.durationMs(result))
        assertEquals(listOf(4_000L, 2_000L, 6_000L), result.clips.map { it.durationMs })
        assertEquals("c0", result.clips[0].id)
        assertEquals("clip_b_4000", result.clips[1].id)
        assertEquals(1_000L, result.clips[1].sourceInMs)
        assertEquals("b", result.clips[1].sourceId)
        assertEquals(4_000L, result.clips[2].sourceInMs)
    }

    @Test
    fun appendRemapsSourcesAndConcatenatesClips() {
        val result = EditTimeline.append(session(listOf(1_000L, 2_000L)), session(listOf(500L)))

        assertEquals(2, result.sources.size)
        assertEquals("merged_a", result.sources[1].id)
        assertEquals(3_500L, EditTimeline.durationMs(result))
        assertEquals(listOf(0L, 1_000L, 3_000L), result.clips.map { it.startMs })
        assertEquals("merged_a", result.clips[2].sourceId)
    }

    @Test
    fun setSpeedPreservesConsumedSourceSpan() {
        val fast = EditTimeline.setSpeed(session(listOf(10_000L)), "c0", 2f)

        assertEquals(5_000L, EditTimeline.durationMs(fast))
        assertEquals(2f, fast.clips.single().speed)

        // The 10 s source span is retained when the factor changes to 1.5x.
        val adjusted = EditTimeline.setSpeed(fast, "c0", 1.5f)
        assertEquals(6_666L, EditTimeline.durationMs(adjusted))
        assertEquals(1.5f, adjusted.clips.single().speed)
    }

    @Test
    fun gainIsStoredPerClipAndAtMasterLevel() {
        val base = session(listOf(1_000L))
        val clipGain = EditTimeline.setGain(base, "c0", -3.5f)
        val masterGain = EditTimeline.setMasterGain(clipGain, 2f)

        assertEquals(-3.5f, masterGain.clips.single().gainDb, 0f)
        assertEquals(2f, masterGain.output.masterGainDb, 0f)

        var rejected = false
        try {
            EditTimeline.setGain(base, "c0", 30f)
        } catch (_: IllegalArgumentException) {
            rejected = true
        }
        assertTrue(rejected)
    }

    @Test
    fun historyUndoesRedoesAndTruncatesFutureOnNewCommit() {
        val initial = session(listOf(10_000L))
        val history = EditHistory(initial)
        val trimmed = EditTimeline.trim(initial, "c0", 1_000L, 9_000L)
        val cut = EditTimeline.cut(trimmed, 2_000L, 3_000L)

        history.commit(trimmed)
        history.commit(cut)
        assertEquals(cut, history.current)

        assertEquals(trimmed, history.undo())
        assertEquals(initial, history.undo())
        assertNull(history.undo())
        assertEquals(trimmed, history.redo())

        val gained = EditTimeline.setGain(trimmed, "c0", 3f)
        history.commit(gained)
        assertFalse(history.canRedo)
        assertEquals(gained, history.current)
    }

    @Test
    fun validateRejectsClipsThatRunPastTheirSource() {
        val base = session(listOf(1_000L))
        val invalid = base.copy(
            clips = listOf(
                TimelineClip("bad", "a", 0L, 900L, 2_000L)
            )
        )

        var rejected = false
        try {
            EditTimeline.validate(invalid)
        } catch (_: IllegalArgumentException) {
            rejected = true
        }
        assertTrue(rejected)
    }
}
