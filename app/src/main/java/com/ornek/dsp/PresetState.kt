package com.ornek.dsp

object PresetState {
    fun isValid(p: EqPreset): Boolean =
        p.gains.size == EqMath.CENTERS.size &&
            p.gains.all { it in -EqMath.LIMIT..EqMath.LIMIT } &&
            p.preamp in -EqMath.LIMIT..EqMath.LIMIT
}
