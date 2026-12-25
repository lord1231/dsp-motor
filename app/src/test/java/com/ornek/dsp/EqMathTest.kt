package com.ornek.dsp

import org.junit.Assert.*
import org.junit.Test

class EqMathTest {
    @Test fun bandsAre33AndAscending() {
        assertEquals(33, EqMath.CENTERS.size)
        for (i in 1 until 33) assertTrue(EqMath.cutoff(i) > EqMath.cutoff(i - 1))
    }

    @Test fun headroomFollowsLargestBoost() {
        val g = intArrayOf(-3, 8, 2)
        assertEquals(-10f, EqMath.inputGain(-2, g, true), 0f)
        assertEquals(-2f, EqMath.inputGain(-2, g, false), 0f)
        assertEquals(0f, EqMath.inputGain(0, intArrayOf(-5), true), 0f)
    }

    @Test fun decodeIsSafe() {
        val d = EqMath.decode("5,abc,99")
        assertEquals(33, d.size)
        assertArrayEquals(intArrayOf(5, 0, 12), d.copyOf(3))
        assertArrayEquals(d, EqMath.decode(EqMath.encode(d)))
    }
}
