package com.ornek.dsp

import org.junit.Assert.*
import org.junit.Test

class UpdaterTest {
    @Test
    fun onlyHigherBuildIsAnUpdate() {
        assertTrue(Updater.isNewer("v150", 149))
        assertFalse(Updater.isNewer("v150", 150))
        assertFalse(Updater.isNewer("abc", 2))
    }
}
