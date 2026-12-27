package com.ornek.dsp

import org.junit.Assert.*
import org.junit.Test

class MixTest {
    @Test fun everyChannelHasBands() {
        assertEquals((0..7).toSet(), EqMath.CENTERS.map { Mix.channel(it) }.toSet())
    }

    @Test fun halfStepsIntensityAndLimits() {
        val flat = IntArray(33)
        val mix = Mix.decode("3,0,0,0,0,0,0,99")
        assertEquals(1.5f, Mix.combine(flat, mix, 100)[0], 0f)
        assertEquals(0f, Mix.combine(flat, mix, 0)[0], 0f)
        assertEquals(12f, Mix.combine(IntArray(33) { 12 }, mix, 150)[32], 0f)
        assertEquals(-1.5f, Mix.inputGain(0, Mix.combine(flat, Mix.decode("3"), 100), true), 0f)
    }
}
