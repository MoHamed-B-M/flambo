package com.pranshulgg.recordmaster.core.updates

/** Stable, filesystem-safe names for downloaded update APKs. */
object UpdateFileNames {

    fun apk(abi: String, version: String): String {
        val safeAbi = abi.replace(Regex("[^A-Za-z0-9_-]"), "_")
            .trim('_')
            .ifBlank { "universal" }
        val safeVersion = version.replace(Regex("[^A-Za-z0-9._-]"), "_")
            .trim('_')
            .ifBlank { "update" }
        return "Flambo-$safeAbi-$safeVersion.apk"
    }
}
