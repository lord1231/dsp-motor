package com.ornek.dsp

/** 8 kanallı mikser katmanı. Değerler yarım dB adımdır (-24..24 = -12..+12 dB). */
object Mix {
    const val STEPS = 24
    val NAMES = listOf("Sub", "Kick", "Bas", "Gövde", "Orta", "Vokal", "Netlik", "Hava")
    private val UPPER = floatArrayOf(40f, 100f, 200f, 500f, 1250f, 3150f, 6300f)

    fun channel(hz: Float): Int = UPPER.indexOfFirst { hz <= it }.let { if (it < 0) 7 else it }

    fun decode(text: String?): IntArray {
        val parts = text?.split(",") ?: emptyList()
        return IntArray(NAMES.size) {
            (parts.getOrNull(it)?.toIntOrNull() ?: 0).coerceIn(-STEPS, STEPS)
        }
    }

    /** 33 bant EQ + mikser. amount: mikser yoğunluğu yüzdesi. */
    fun combine(gains: IntArray, mix: IntArray, amount: Int): FloatArray =
        FloatArray(gains.size) {
            val extra = mix[channel(EqMath.CENTERS[it])] * 0.5f * amount.coerceIn(0, 150) / 100f
            (gains[it] + extra).coerceIn(-EqMath.LIMIT.toFloat(), EqMath.LIMIT.toFloat())
        }

    fun inputGain(preamp: Int, total: FloatArray, auto: Boolean): Float =
        preamp - if (auto) maxOf(0f, total.maxOrNull() ?: 0f) else 0f
}
