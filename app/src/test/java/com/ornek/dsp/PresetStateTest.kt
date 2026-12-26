package com.ornek.dsp

import org.junit.Assert.*
import org.junit.Test

class PresetStateTest {
    // Servisin okuduğu biçimden (metin) aynı 33 kazanç geri gelmeli
    @Test fun everyPresetSurvivesStorageFormat() {
        EqPresets.ALL.forEach {
            assertTrue(it.id, PresetState.isValid(it))
            assertArrayEquals(it.gains, EqMath.decode(EqMath.encode(it.gains)))
        }
    }

    @Test fun invalidPresetsAreRejected() {
        assertFalse(PresetState.isValid(EqPreset("a", "a", "a", IntArray(5))))
        assertFalse(PresetState.isValid(EqPreset("b", "b", "b", IntArray(33) { 13 })))
    }
}
