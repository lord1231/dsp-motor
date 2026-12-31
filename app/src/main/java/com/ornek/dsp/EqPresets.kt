package com.ornek.dsp

/**
 * 33 bant grafik EQ için hazır kazanç profilleri.
 * Sıra EqMath.CENTERS ile aynıdır. Tablodaki değerler STRENGTH ile çarpılır.
 */
data class EqPreset(
    val id: String,
    val name: String,
    val description: String,
    val gains: IntArray,
    val preamp: Int = 0
)

object EqPresets {
    /** Preset gücü: 1 = eski hafif hali, 2 = iki kat. */
    const val STRENGTH = 2

    private fun preset(id: String, name: String, description: String, vararg gains: Int): EqPreset {
        require(gains.size == EqMath.CENTERS.size) {
            "$name must define exactly ${EqMath.CENTERS.size} EQ bands"
        }
        val scaled = IntArray(gains.size) {
            (gains[it] * STRENGTH).coerceIn(-EqMath.LIMIT, EqMath.LIMIT)
        }
        return EqPreset(id, name, description, scaled, 0)
    }

    val ALL: List<EqPreset> = listOf(
        preset("flat", "Flat", "Referans düz yanıt; bütün bantlar 0 dB.",
            0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0),
        preset("natural", "Natural", "Hafif ve dengeli ton düzenlemesi.",
            0,0,1,1,1,1,1,1,1,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,1,1,1,1,0,0,0,0),
        preset("analog_warm", "Analog Sıcak", "Dolgun bas, yumuşatılmış sertlik ve hafif parlaklık.",
            0,0,0,0,0,1,1,1,1,1,1,1,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,-1,-1,0,1,1,0),
        preset("bass_boost", "Bass Boost", "Kontrollü bas vurgusu ve dengeli üst frekanslar.",
            0,1,2,3,3,4,4,4,3,3,2,2,1,1,0,0,-1,-1,-1,0,0,0,0,0,0,0,0,0,1,1,1,1,1),
        preset("deep_bass", "Deep Bass", "Alt bas bölgesine odaklanan profil.",
            1,2,3,4,4,4,3,2,1,0,-1,-1,-1,-1,-1,-1,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0),
        preset("vocal", "Vocal", "Vokal gövdesi ve belirginliğini öne çıkarır.",
            -2,-2,-2,-2,-2,-2,-2,-1,-1,0,0,0,1,1,1,1,2,2,2,2,2,2,2,1,1,1,0,0,0,0,0,0,0),
        preset("clear_voice", "Clear Voice", "Konuşma anlaşılırlığı ve vokal netliği.",
            -3,-3,-3,-3,-2,-2,-2,-2,-1,-1,-1,0,0,1,1,2,2,3,3,3,3,2,2,1,1,0,0,0,0,0,0,0,0),
        preset("pop", "Pop", "Bas ve tizleri öne çıkaran pop profili.",
            2,2,2,2,2,2,2,1,1,0,0,-1,-1,-1,-1,-1,-1,-1,0,0,1,1,2,2,2,2,2,2,2,2,1,1,1),
        preset("rock", "Rock", "Bas, gitar gövdesi ve presence bölgesini destekler.",
            3,3,3,3,3,3,2,2,1,0,0,-1,-1,-1,-1,0,1,1,1,1,1,2,2,2,2,2,2,1,1,1,1,1,1),
        preset("classical", "Classical", "Dengeli, hafif açık klasik müzik profili.",
            0,0,0,1,1,1,1,1,0,0,0,0,0,0,0,0,0,0,0,0,0,0,1,1,1,1,1,1,1,1,1,0,0),
        preset("jazz", "Jazz", "Sıcak alt frekanslar ve yumuşak üst detay.",
            1,1,1,1,1,1,1,1,0,0,-1,-1,-1,0,1,1,1,1,0,0,0,1,1,1,1,1,1,1,1,1,0,0,0),
        preset("electronic", "Electronic", "Elektronik müzik için güçlü alt ve üst frekanslar.",
            2,2,3,3,3,3,3,2,1,0,-1,-1,-1,-1,-1,-1,0,0,1,1,2,2,2,2,2,2,2,2,2,2,2,1,1),
        preset("acoustic", "Acoustic", "Akustik enstrümanların doğal detaylarını destekler.",
            0,0,0,0,1,1,1,1,1,0,0,0,0,0,0,0,1,1,1,1,1,1,1,1,1,1,1,1,1,1,0,0,0),
        preset("hip_hop", "Hip-Hop", "Alt bas ve ritim gövdesini belirginleştirir.",
            2,3,3,4,4,4,3,3,2,1,0,-1,-1,-1,-1,-1,0,0,1,1,1,1,2,2,2,1,1,1,1,1,1,0,0),
        preset("loudness", "Loudness", "Düşük dinleme seviyeleri için bas ve tiz desteği.",
            2,2,2,2,2,2,1,1,0,-1,-1,-1,-1,-1,-1,0,0,0,0,0,0,0,1,1,1,1,1,1,1,1,1,1,1),
        preset("night", "Night", "Daha sakin dinleme için yumuşatılmış üst frekanslar.",
            0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,-1,-1,-1,-1,-1,-1,-1,-1)
    )

    /** Eşleşen preset kimliği; özel ayarda null. */
    fun detectCurrentPreset(currentGains: IntArray, currentPreamp: Int): String? =
        ALL.firstOrNull { preset ->
            preset.preamp == currentPreamp && preset.gains.contentEquals(currentGains)
        }?.id
}
