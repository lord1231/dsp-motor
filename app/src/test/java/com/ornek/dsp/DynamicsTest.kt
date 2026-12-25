package com.ornek.dsp

import org.junit.Assert.*
import org.junit.Test

class DynamicsTest {
    @Test fun offDoesNothingAndBadValuesAreSafe() {
        assertFalse(Dynamics.comp(0).on)
        assertFalse(Dynamics.comp(9).on)
        assertEquals(-1f, Dynamics.ceiling(9), 0f)
        assertTrue(Dynamics.comp(2).ratio > Dynamics.comp(1).ratio)
    }
}
