package com.pranshulgg.recordmaster

import com.pranshulgg.recordmaster.core.record.RecordingNameCounter
import org.junit.Assert.assertEquals
import org.junit.Test

class RecordingNameCounterTest {

    private fun next(existing: List<String>, prefix: String = "User", pattern: String = "{prefix}_{counter}"): Int =
        RecordingNameCounter.nextRecordingCounter(existing, prefix, pattern)

    @Test
    fun startsAtOneWhenNoRecordingsExist() {
        assertEquals(1, next(emptyList()))
    }

    @Test
    fun usesSmallestAvailableNumberAndFillsGaps() {
        assertEquals(1, next(listOf("User_002", "User_003")))
        assertEquals(2, next(listOf("User_001", "User_003")))
        assertEquals(4, next(listOf("User_001", "User_002", "User_003")))
    }

    @Test
    fun ignoresUnrelatedNamesAndUsesPrefixMatches() {
        assertEquals(1, next(listOf("Meeting_010", "Voice note")))
        assertEquals(3, next(listOf("User_001", "User_002", "Meeting_010")))
    }

    @Test
    fun respectsCustomPrefix() {
        assertEquals(2, next(listOf("Note_001"), prefix = "Note"))
        assertEquals(1, next(listOf("User_001"), prefix = "Note"))
    }
}
