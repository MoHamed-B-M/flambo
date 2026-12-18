package com.pranshulgg.recordmaster.core.record

import java.util.Locale

/**
 * Chooses the next recording number from the titles that already exist.
 *
 * The counter is derived from the recordings themselves instead of being
 * incremented blindly, so deleting a recording no longer leaves a permanent
 * gap (the old behaviour produced e.g. User_003 with no User_002).
 */
object RecordingNameCounter {

    /**
     * Returns the smallest positive number not already used by a recording.
     * With no existing recordings this is 1 (rendered as User_001).
     */
    fun nextRecordingCounter(existing: List<String>, prefix: String, pattern: String): Int {
        val used = HashSet<Int>()

        // Primary: default {prefix}_{counter} naming (e.g. User_001).
        val legacy = Regex("^${Regex.escape(prefix)}_(\\d+)$", RegexOption.IGNORE_CASE)
        for (name in existing) {
            legacy.matchEntire(name.trim())?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { used += it }
        }

        // Custom naming patterns: if {counter} is present, try to extract its slot.
        if (used.isEmpty() && pattern.contains("{counter}", ignoreCase = true)) {
            patternToCounterRegex(pattern, prefix)?.let { rx ->
                for (name in existing) {
                    rx.matchEntire(name.trim())?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { used += it }
                }
            }
        }

        var n = 1
        while (n in used) n++
        return n
    }

    private fun patternToCounterRegex(pattern: String, prefix: String): Regex? {
        val tokenRegex = Regex("\\{[^}]+\\}")
        var out = "^"
        var last = 0
        var hasCounter = false
        for (match in tokenRegex.findAll(pattern)) {
            out += Regex.escape(pattern.substring(last, match.range.first))
            val token = match.value.lowercase(Locale.US)
            out += when (token) {
                "{counter}" -> {
                    hasCounter = true
                    "(\\d+)"
                }
                "{prefix}" -> Regex.escape(prefix)
                "{custom_name}", "{custom}" -> ".*"
                "{datetime}" -> "\\d{4}-\\d{2}-\\d{2}_\\d{2}-\\d{2}-\\d{2}"
                "{date}" -> "\\d{4}-\\d{2}-\\d{2}"
                "{time}" -> "\\d{2}-\\d{2}-\\d{2}"
                "{year}" -> "\\d{4}"
                "{month}", "{day}" -> "\\d{2}"
                "{weekday}" -> "[A-Za-z]{3,}"
                "{timestamp}" -> "\\d+"
                else -> ".*"
            }
            last = match.range.last + 1
        }
        out += Regex.escape(pattern.substring(last))
        out += "$"
        if (!hasCounter) return null
        return runCatching { Regex(out, RegexOption.IGNORE_CASE) }.getOrNull()
    }
}
