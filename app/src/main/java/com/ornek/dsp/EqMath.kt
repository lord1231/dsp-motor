package com.ornek.dsp

import kotlin.math.pow

/** Android'e bağlı olmayan, test edilebilir hesaplar. */
object EqMath {
    const val LIMIT = 12

    // 1/3 oktav merkez frekansları (33 bant)
    val CENTERS = floatArrayOf(
        12.5f, 16f, 20f, 25f, 31.5f, 40f, 50f, 63f, 80f, 100f, 125f, 160f, 200f, 250f, 315f,
        400f, 500f, 630f, 800f, 1000f, 1250f, 1600f, 2000f, 2500f, 3150f, 4000f, 5000f,
        6300f, 8000f, 10000f, 12500f, 16000f, 20000f)

    /** DynamicsProcessing her bandın üst kesim frekansını ister. */
    fun cutoff(i: Int): Float = CENTERS[i] * 2f.pow(1f / 6f)

    /** Otomatik headroom: en yüksek bant yükseltmesi kadar giriş kısılır. */
    fun inputGain(preamp: Int, gains: IntArray, auto: Boolean): Float {
        val boost = if (auto) maxOf(0, gains.maxOrNull() ?: 0) else 0
        return (preamp - boost).toFloat()
    }

    fun encode(gains: IntArray): String = gains.joinToString(",")

    fun decode(text: String?): IntArray {
        val parts = text?.split(",") ?: emptyList()
        return IntArray(CENTERS.size) {
            (parts.getOrNull(it)?.toIntOrNull() ?: 0).coerceIn(-LIMIT, LIMIT)
        }
    }
}
