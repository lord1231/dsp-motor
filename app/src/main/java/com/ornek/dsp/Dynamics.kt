package com.ornek.dsp

/** 3 bantlı kompresör (üst bant de-esser için bölünür) ve sınırlayıcı ayarları. */
object Dynamics {
    val CUTOFFS = floatArrayOf(200f, 2000f, 5000f, 9000f, 20000f)
    val ATTACK = floatArrayOf(30f, 15f, 5f, 5f, 5f)
    val RELEASE = floatArrayOf(150f, 120f, 80f, 80f, 80f)
    val LEVELS = listOf("Kapalı", "Hafif", "Güçlü")
    val CEILINGS = listOf("-1 dB", "-3 dB", "-6 dB")

    data class Comp(val on: Boolean, val ratio: Float, val threshold: Float, val makeup: Float)

    fun comp(level: Int) = when (level) {
        1 -> Comp(true, 2f, -18f, 2f)
        2 -> Comp(true, 4f, -24f, 4f)
        else -> Comp(false, 1f, 0f, 0f)
    }

    /** "s" seslerinin yoğunlaştığı 5-9 kHz bandı. */
    const val DEESS_BAND = 3
    val DEESS = Comp(true, 4f, -30f, 0f)

    val GROUPS = listOf("Bas", "Orta", "Tiz")
    val REVERBS = listOf("Kapalı", "Küçük oda", "Orta oda", "Büyük oda",
        "Orta salon", "Büyük salon", "Plaka")

    /** 5 işlemci bandı 3 ayar grubuna bağlanır: 2 kHz üstünün hepsi Tiz. */
    fun group(band: Int) = minOf(band, GROUPS.lastIndex)

    fun ceiling(index: Int) = floatArrayOf(-1f, -3f, -6f).getOrElse(index) { -1f }
}
