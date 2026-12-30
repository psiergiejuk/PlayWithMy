package com.playwithmy.app.update

/**
 * Version comparison in the style of `2.0.0` / `v2.0.0` / `2.0.0-beta1`.
 * Extracted from Android so it can be unit-tested.
 */
object AppVersion {

    /** Converts "v2.0.0" / "2.0.0" / "v2.0" to the list of numbers [2, 0, 0]. */
    fun parse(raw: String?): List<Int> {
        if (raw.isNullOrBlank()) return emptyList()
        val cleaned = raw.trim().removePrefix("v").removePrefix("V")
        // we take only the leading numeric fragment (2.0.0 from 2.0.0-beta1)
        val numeric = cleaned.takeWhile { it.isDigit() || it == '.' }
        if (numeric.isBlank()) return emptyList()
        return numeric.split('.').mapNotNull { part ->
            part.takeWhile { it.isDigit() }.toIntOrNull()
        }
    }

    /** true when [remote] is newer than [current]. Segment-by-segment comparison, missing = 0. */
    fun isNewer(remote: String?, current: String?): Boolean {
        val r = parse(remote)
        val c = parse(current)
        if (r.isEmpty()) return false
        val size = maxOf(r.size, c.size)
        for (i in 0 until size) {
            val rv = r.getOrElse(i) { 0 }
            val cv = c.getOrElse(i) { 0 }
            if (rv > cv) return true
            if (rv < cv) return false
        }
        return false
    }

    /** "v2.0.0" -> "2.0.0" (for display). */
    fun pretty(raw: String?): String =
        (raw ?: "").trim().removePrefix("v").removePrefix("V").ifBlank { "?" }
}
