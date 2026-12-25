package com.ornek.dsp

/** 3 bantlı kompresör ve sınırlayıcı ayarları. */
object Dynamics {
    val CUTOFFS = floatArrayOf(200f, 2000f, 20000f)
    val ATTACK = floatArrayOf(30f, 15f, 5f)
    val RELEASE = floatArrayOf(150f, 120f, 80f)
    val LEVELS = listOf("Kapalı", "Hafif", "Güçlü")
    val CEILINGS = listOf("-1 dB", "-3 dB", "-6 dB")

    data class Comp(val on: Boolean, val ratio: Float, val threshold: Float, val makeup: Float)

    fun comp(level: Int) = when (level) {
        1 -> Comp(true, 2f, -18f, 2f)
        2 -> Comp(true, 4f, -24f, 4f)
        else -> Comp(false, 1f, 0f, 0f)
    }

    fun ceiling(index: Int) = floatArrayOf(-1f, -3f, -6f).getOrElse(index) { -1f }
}
