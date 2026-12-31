package com.ornek.dsp

import org.junit.Assert.*
import org.junit.Test

class AbSlotTest {
    @Test
    fun savedSettingComesBack() {
        val gains = IntArray(EqMath.CENTERS.size) { it % 5 - 2 }
        val back = AbSlot.decode(AbSlot(-3, gains, 2, true).encode())!!
        assertEquals(-3, back.preamp)
        assertEquals(2, back.comp)
        assertTrue(back.deEss)
        assertArrayEquals(gains, back.gains)
    }

    @Test
    fun emptyOrBrokenTextIsRejected() {
        assertNull(AbSlot.decode(null))
        assertNull(AbSlot.decode("x|y"))
    }

    @Test
    fun deEsserBandCoversSibilance() {
        assertEquals(5000f, Dynamics.CUTOFFS[Dynamics.DEESS_BAND - 1], 0f)
        assertEquals(9000f, Dynamics.CUTOFFS[Dynamics.DEESS_BAND], 0f)
        assertEquals(Dynamics.CUTOFFS.size, Dynamics.ATTACK.size)
        assertEquals(Dynamics.CUTOFFS.size, Dynamics.RELEASE.size)
    }
}
