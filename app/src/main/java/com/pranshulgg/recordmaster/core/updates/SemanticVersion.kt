package com.pranshulgg.recordmaster.core.updates

/**
 * Minimal semantic-version value used to compare GitHub release tags with
 * [com.pranshulgg.recordmaster.BuildConfig.VERSION_NAME].
 *
 * Build metadata (`+14`) is ignored. Versions without a numeric core (for
 * example `beta-latest`) are not parseable and are handled by [isNewerThan].
 */
data class SemanticVersion(
    val major: Long,
    val minor: Long,
    val patch: Long,
    val prerelease: List<String> = emptyList(),
) : Comparable<SemanticVersion> {

    override fun compareTo(other: SemanticVersion): Int {
        compareValues(major, other.major).takeIf { it != 0 }?.let { return it }
        compareValues(minor, other.minor).takeIf { it != 0 }?.let { return it }
        compareValues(patch, other.patch).takeIf { it != 0 }?.let { return it }

        return when {
            prerelease.isEmpty() && other.prerelease.isEmpty() -> 0
            prerelease.isEmpty() -> 1
            other.prerelease.isEmpty() -> -1
            else -> comparePrereleaseIdentifiers(other.prerelease)
        }
    }

    private fun comparePrereleaseIdentifiers(other: List<String>): Int {
        for (index in 0 until minOf(prerelease.size, other.size)) {
            val left = prerelease[index]
            val right = other[index]
            val leftNumber = left.toLongOrNull()
            val rightNumber = right.toLongOrNull()
            val comparison = when {
                leftNumber != null && rightNumber != null -> leftNumber.compareTo(rightNumber)
                leftNumber != null -> -1
                rightNumber != null -> 1
                else -> left.compareTo(right, ignoreCase = true)
            }
            if (comparison != 0) return comparison
        }
        return prerelease.size.compareTo(other.size)
    }

    companion object {
        private val VERSION_REGEX = Regex("""^[vV]?(\d+)(?:\.(\d+))?(?:\.(\d+))?(?:[-+](.*))?$""")

        fun parse(raw: String?): SemanticVersion? {
            if (raw.isNullOrBlank()) return null
            val match = VERSION_REGEX.matchEntire(raw.trim()) ?: return null
            val major = match.groupValues[1].toLongOrNull() ?: return null
            val minor = match.groupValues[2].ifBlank { "0" }.toLongOrNull() ?: return null
            val patch = match.groupValues[3].ifBlank { "0" }.toLongOrNull() ?: return null

            val suffix = match.groupValues[4]
            if (suffix.isBlank()) return SemanticVersion(major, minor, patch)

            // SemVer prerelease comes before '+'; build metadata is not compared.
            val prereleasePart = suffix.substringBefore('+').removePrefix("-")
            val identifiers = prereleasePart
                .split('.')
                .filter { it.isNotBlank() }
            return SemanticVersion(major, minor, patch, identifiers)
        }

        /** True when [candidate] represents a newer version than [current]. */
        fun isNewerThan(candidate: String, current: String): Boolean {
            val parsedCandidate = parse(candidate)
            val parsedCurrent = parse(current)
            return when {
                parsedCandidate != null && parsedCurrent != null -> parsedCandidate > parsedCurrent
                parsedCandidate != null -> true
                parsedCurrent != null -> false
                else -> !candidate.equals(current, ignoreCase = true)
            }
        }
    }
}
