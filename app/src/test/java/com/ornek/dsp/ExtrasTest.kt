package com.ornek.dsp

import org.junit.Assert.*
import org.junit.Test

class ExtrasTest {
    @Test fun balanceAttenuatesOtherSide() {
        assertEquals(Pair(-15f, 0f), Extras.balance(10))
        assertEquals(Pair(0f, -3f), Extras.balance(-2))
    }

    @Test fun autoEqIsParsedAndClamped() {
        val g = Extras.parseAutoEq("GraphicEQ: 20 -4; 20000 -4")!!
        assertEquals(33, g.size)
        assertTrue(g.all { it == -4 })
        assertEquals(12, Extras.parseAutoEq("GraphicEQ: 20 40; 20000 40")!![0])
        assertNull(Extras.parseAutoEq("merhaba"))
    }
}
