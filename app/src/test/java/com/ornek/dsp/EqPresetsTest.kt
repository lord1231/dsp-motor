package com.ornek.dsp

import org.junit.Assert.*
import org.junit.Test

class EqPresetsTest {
    @Test
    fun everyPresetHasThirtyThreeValidBands() {
        assertEquals(15, EqPresets.ALL.size)
        EqPresets.ALL.forEach { preset ->
            assertEquals(preset.id, 33, preset.gains.size)
            assertTrue(preset.gains.all { it in -EqMath.LIMIT..EqMath.LIMIT })
            assertTrue(preset.name.isNotBlank())
            assertTrue(preset.description.isNotBlank())
        }
    }

    @Test
    fun presetIdsAreUnique() {
        val ids = EqPresets.ALL.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test
    fun flatPresetIsZeroGainOnEveryBand() {
        val flat = EqPresets.ALL.single { it.id == "flat" }
        assertArrayEquals(IntArray(EqMath.CENTERS.size), flat.gains)
        assertEquals(0, flat.preamp)
    }

    @Test
    fun currentPresetDetectionUsesArrayContentsAndPreamp() {
        EqPresets.ALL.forEach { preset ->
            assertEquals(
                preset.id,
                EqPresets.detectCurrentPreset(preset.gains.copyOf(), preset.preamp)
            )
        }
    }

    @Test
    fun customValuesDoNotMatchPreset() {
        val custom = IntArray(EqMath.CENTERS.size)
        custom[10] = 1
        assertNull(EqPresets.detectCurrentPreset(custom, 0))
    }
}
