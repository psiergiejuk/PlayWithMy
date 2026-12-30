package com.playwithmy.app.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Version comparison for auto-update — must be robust to "v", "2.0" and suffixes like "-beta1". */
class AppVersionTest {

    @Test
    fun parsesVersionWithPrefixAndSuffix() {
        assertEquals(listOf(2, 0, 0), AppVersion.parse("v2.0.0"))
        assertEquals(listOf(2, 0, 0), AppVersion.parse("2.0.0"))
        assertEquals(listOf(2, 0), AppVersion.parse("v2.0"))
        assertEquals(listOf(2, 0, 1), AppVersion.parse("v2.0.1-beta1"))
        assertEquals(emptyList<Int>(), AppVersion.parse(null))
        assertEquals(emptyList<Int>(), AppVersion.parse("abc"))
    }

    @Test
    fun newerVersionIsDetected() {
        assertTrue(AppVersion.isNewer("v2.0.1", "v2.0.0"))
        assertTrue(AppVersion.isNewer("v2.1.0", "v2.0.9"))
        assertTrue(AppVersion.isNewer("v3.0.0", "v2.99.99"))
        assertTrue(AppVersion.isNewer("v2.0.0", "1.9.7"))
        assertTrue(AppVersion.isNewer("v2.0", "v1.9.7"))
    }

    @Test
    fun sameOrOlderVersionIsNotAnUpdate() {
        assertFalse(AppVersion.isNewer("v2.0.0", "v2.0.0"))
        assertFalse(AppVersion.isNewer("v1.9.7", "v2.0.0"))
        assertFalse(AppVersion.isNewer("v1.9.2", "v1.9.7"))
        assertFalse(AppVersion.isNewer(null, "v2.0.0"))
        assertFalse(AppVersion.isNewer("", "v2.0.0"))
        assertFalse(AppVersion.isNewer("nonsense", "v2.0.0"))
    }

    @Test
    fun missingSegmentsCountAsZero() {
        assertTrue(AppVersion.isNewer("v2.0.1", "v2.0"))
        assertFalse(AppVersion.isNewer("v2.0", "v2.0.0"))
        assertTrue(AppVersion.isNewer("v2.0.0", "v1.9.7"))
    }

    @Test
    fun prettyStripsPrefix() {
        assertEquals("2.0.0", AppVersion.pretty("v2.0.0"))
        assertEquals("1.9.7", AppVersion.pretty("1.9.7"))
        assertEquals("?", AppVersion.pretty(null))
    }
}
