package com.ornek.dsp

import org.junit.Assert.*
import org.junit.Test

class CompPresetsTest {
    @Test
    fun everyValueFitsItsSlider() {
        val ranges = mapOf("cthr" to -48..0, "cratio" to 1..10, "catt" to 1..100,
            "crel" to 20..500, "cgain" to 0..12)
        CompPresets.ALL.forEach { preset ->
            val values = preset.values()
            assertEquals(15, values.size)
            values.forEach { (key, v) ->
                assertTrue("${preset.name} $key", v in ranges.getValue(key.dropLast(1)))
                assertTrue(BackupRules.isValid(key, v))
            }
        }
    }
}
