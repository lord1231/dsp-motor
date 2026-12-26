package com.ornek.dsp

import org.junit.Assert.*
import org.junit.Test

class EqFrequencyRegionsTest {
    @Test fun definesEightNamedRegions() {
        assertEquals(8, EqFrequencyRegions.ALL.size)
        assertEquals("Sub Bass", EqFrequencyRegions.ALL.first().name)
        assertEquals("Air", EqFrequencyRegions.ALL.last().name)
    }

    @Test fun everyExistingEqBandAppearsExactlyOnce() {
        val indices = EqFrequencyRegions.ALL.flatMap { it.bandIndices() }
        assertEquals(EqMath.CENTERS.size, indices.size)
        assertEquals(EqMath.CENTERS.indices.toList(), indices.sorted())
        assertEquals(indices.size, indices.toSet().size)
    }

    @Test fun regionDescriptionsAndRangesArePresent() {
        EqFrequencyRegions.ALL.forEach { region ->
            assertTrue(region.name.isNotBlank())
            assertTrue(region.rangeLabel.isNotBlank())
            assertTrue(region.character.isNotBlank())
            assertTrue(region.bandIndices().isNotEmpty())
        }
    }
}
