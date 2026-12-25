package com.pranshulgg.recordmaster.core.updates

/**
 * Converts GitHub release-note Markdown into clean, readable plain text for
 * display in the update sheet (no raw Markdown markers or syntax).
 */
object ReleaseNotesFormatter {

    private val IMAGES = Regex("(?m)^[ \\t]*!\\[[^\\]]*\\]\\([^)]+\\)[ \\t]*(?:\\n|$)")
    private val TOP_VERSION_HEADING = Regex("^#[ \t]+Flambo[ \t]+\\S+[^\n]*(?:\n|$)")
    private val HEADING_MARKERS = Regex("(?m)^[ \t]*#{1,6}[ \t]+")
    private val LINKS = Regex("\\[([^\\]]+)\\]\\(([^)]+)\\)")
    private val LIST_MARKERS = Regex("(?m)^([ \t]*)[*-][ \t]+")
    private val EMPHASIS = Regex("[*_`]+")
    private val LINK_SENTINEL = Regex("\u0000(\\d+)\u0000")
    private val EXTRA_BLANK_LINES = Regex("\n{3,}")

    /**
     * Strips Markdown formatting and returns view-mode text suitable for a
     * plain `Text` composable. Blank input returns an empty string.
     */
    fun toViewMode(rawMarkdown: String): String {
        var text = rawMarkdown.replace("\r\n", "\n").replace("\r", "\n").trim()
        if (text.isEmpty()) return ""

        // Hero images belong on GitHub, not in the plain-text update sheet.
        text = IMAGES.replace(text, "").trimStart()

        // The update sheet already shows the version, so drop the duplicate top title.
        text = TOP_VERSION_HEADING.replaceFirst(text, "")

        // Protect URLs before emphasis stripping so underscores in links survive.
        val urls = mutableListOf<String>()
        text = LINKS.replace(text) { match ->
            val index = urls.size
            urls.add(match.groupValues[2])
            match.groupValues[1] + " (" + "\u0000" + index + "\u0000" + ")"
        }

        text = HEADING_MARKERS.replace(text, "")
        // Convert list bullets before stripping '*' as an emphasis character.
        text = LIST_MARKERS.replace(text, "$1• ")
        text = EMPHASIS.replace(text, "")
        text = LINK_SENTINEL.replace(text) { match ->
            urls[match.groupValues[1].toInt()]
        }

        val trimmedLines = text.lines().joinToString("\n") { it.trimEnd() }.trim()
        return EXTRA_BLANK_LINES.replace(trimmedLines, "\n\n")
    }
}
