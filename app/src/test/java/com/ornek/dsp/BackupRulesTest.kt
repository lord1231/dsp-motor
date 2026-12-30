package com.ornek.dsp

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupRulesTest {
    @Test
    fun acceptsExpectedTypes() {
        assertTrue(BackupRules.isValid("preamp", -3))
        assertTrue(BackupRules.isValid("limiter", true))
        assertTrue(BackupRules.isValid("my:Araba", "0|1,2"))
    }

    @Test
    fun rejectsWrongTypes() {
        assertFalse(BackupRules.isValid("preamp", "abc"))
        assertFalse(BackupRules.isValid("limiter", 1))
        assertFalse(BackupRules.isValid("gains", 5))
    }
}
