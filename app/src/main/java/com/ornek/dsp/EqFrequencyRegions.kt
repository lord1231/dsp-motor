package com.ornek.dsp

/**
 * Display-only frequency grouping for the existing 33-band EQ.
 * Does not change filter coefficients, saved gain values, or DSP service behavior.
 */
data class EqFrequencyRegion(
    val id: String,
    val name: String,
    val rangeLabel: String,
    val character: String,
    val minHz: Float,
    val maxHz: Float,
    val includeMin: Boolean = false
) {
    fun bandIndices(): List<Int> = EqMath.CENTERS.indices.filter { index ->
        val hz = EqMath.CENTERS[index]
        val aboveMin = if (includeMin) hz >= minHz else hz > minHz
        aboveMin && hz <= maxHz
    }
}

object EqFrequencyRegions {
    val ALL = listOf(
        EqFrequencyRegion("sub_bass", "Sub Bass", "12.5–60 Hz", "Derin bas", 12.5f, 60f, true),
        EqFrequencyRegion("bass", "Bass", "60–250 Hz", "Bas gövdesi", 60f, 250f),
        EqFrequencyRegion("low_mid", "Low Mid", "250–500 Hz", "Alt orta frekans", 250f, 500f),
        EqFrequencyRegion("midrange", "Midrange", "500 Hz–2 kHz", "Orta frekans", 500f, 2000f),
        EqFrequencyRegion("upper_mid", "Upper Mid", "2–4 kHz", "Vokal belirginliği", 2000f, 4000f),
        EqFrequencyRegion("presence", "Presence", "4–6 kHz", "Detay", 4000f, 6000f),
        EqFrequencyRegion("brilliance", "Brilliance", "6–12 kHz", "Parlaklık", 6000f, 12000f),
        EqFrequencyRegion("air", "Air", "12–20 kHz", "Hava hissi", 12000f, 20000f)
    )
}
