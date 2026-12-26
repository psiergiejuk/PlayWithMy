package com.playwithmy.app.update

/**
 * Porównywanie wersji w stylu `2.0.0` / `v2.0.0` / `2.0.0-beta1`.
 * Wydzielone od Androida, żeby dało się to testować jednostkowo.
 */
object AppVersion {

    /** Zamienia "v2.0.0" / "2.0.0" / "v2.0" na listę liczb [2, 0, 0]. */
    fun parse(raw: String?): List<Int> {
        if (raw.isNullOrBlank()) return emptyList()
        val cleaned = raw.trim().removePrefix("v").removePrefix("V")
        // bierzemy tylko wiodący fragment numeryczny (2.0.0 z 2.0.0-beta1)
        val numeric = cleaned.takeWhile { it.isDigit() || it == '.' }
        if (numeric.isBlank()) return emptyList()
        return numeric.split('.').mapNotNull { part ->
            part.takeWhile { it.isDigit() }.toIntOrNull()
        }
    }

    /** true, gdy [remote] jest nowsza niż [current]. Porównanie po segmentach, brakujące = 0. */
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

    /** "v2.0.0" -> "2.0.0" (dla wyświetlania). */
    fun pretty(raw: String?): String =
        (raw ?: "").trim().removePrefix("v").removePrefix("V").ifBlank { "?" }
}
