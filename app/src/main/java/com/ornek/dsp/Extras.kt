package com.ornek.dsp

import kotlin.math.ln
import kotlin.math.roundToInt

/** Android'e bağlı olmayan ek hesaplar. */
object Extras {
    val SLEEP = listOf(0, 15, 30, 60, 90)

    /** balance: -10 (sol) .. 10 (sağ). Karşı kanal kısılır. Dönen: sol dB, sağ dB. */
    fun balance(balance: Int): Pair<Float, Float> {
        val b = balance.coerceIn(-10, 10)
        return Pair(if (b > 0) -1.5f * b else 0f, if (b < 0) 1.5f * b else 0f)
    }

    /** AutoEQ "GraphicEQ: 20 -5.1; 21 -5.0; ..." satırını 33 banda çevirir; geçersizse null. */
    fun parseAutoEq(text: String): IntArray? {
        val line = text.lineSequence().firstOrNull { it.trim().startsWith("GraphicEQ:") } ?: return null
        val points = line.substringAfter(":").split(";").mapNotNull {
            val p = it.trim().split(Regex("\\s+"))
            val f = p.getOrNull(0)?.toFloatOrNull()
            val g = p.getOrNull(1)?.toFloatOrNull()
            if (f != null && g != null && f > 0 && g.isFinite()) f to g else null
        }.sortedBy { it.first }
        if (points.size < 2) return null
        return IntArray(EqMath.CENTERS.size) { i ->
            val f = EqMath.CENTERS[i]
            val hi = points.indexOfFirst { it.first >= f }
            val db = when (hi) {
                -1 -> points.last().second
                0 -> points.first().second
                else -> {
                    val (f0, g0) = points[hi - 1]
                    val (f1, g1) = points[hi]
                    if (f1 == f0) g1 else g0 + (g1 - g0) * (ln(f / f0) / ln(f1 / f0))
                }
            }
            db.roundToInt().coerceIn(-EqMath.LIMIT, EqMath.LIMIT)
        }
    }
}
