package com.ornek.dsp

/** Hazır 3 bant kompresör ayarları. Her bant: eşik, oran, atak, bırakma, kazanç. */
object CompPresets {
    class Preset(val name: String, val low: IntArray, val mid: IntArray, val high: IntArray) {
        fun values(): Map<String, Int> = listOf(low, mid, high).flatMapIndexed { band, v ->
            listOf("cthr", "cratio", "catt", "crel", "cgain").mapIndexed { i, key -> "$key$band" to v[i] }
        }.toMap()
    }

    private fun b(vararg v: Int) = v

    val ALL = listOf(
        Preset("Müzik (dengeli)", b(-18, 2, 30, 150, 1), b(-18, 2, 15, 120, 1), b(-20, 2, 5, 80, 1)),
        Preset("Pop", b(-20, 3, 25, 140, 2), b(-18, 2, 12, 110, 2), b(-22, 3, 4, 80, 2)),
        Preset("Rock", b(-20, 4, 35, 180, 2), b(-16, 2, 20, 130, 1), b(-20, 2, 8, 90, 2)),
        Preset("Elektronik / Hip-Hop", b(-22, 4, 20, 120, 3), b(-16, 2, 15, 100, 1), b(-20, 3, 3, 70, 2)),
        Preset("Akustik / Klasik", b(-14, 2, 40, 300, 0), b(-14, 2, 30, 250, 0), b(-16, 2, 10, 200, 0)),
        Preset("Bas kontrolü", b(-26, 5, 15, 160, 2), b(-10, 1, 10, 120, 0), b(-10, 1, 10, 120, 0)),
        Preset("Vokal netliği", b(-16, 2, 30, 150, 0), b(-24, 3, 10, 120, 4), b(-22, 2, 5, 90, 2)),
        Preset("Konuşma / Podcast", b(-30, 4, 20, 150, 0), b(-26, 4, 5, 100, 5), b(-26, 3, 3, 80, 2)),
        Preset("Video / Film", b(-24, 3, 25, 200, 2), b(-24, 3, 10, 150, 4), b(-24, 2, 5, 120, 2)),
        Preset("Gece dinleme", b(-34, 6, 10, 250, 3), b(-30, 4, 8, 200, 4), b(-30, 4, 3, 150, 3))
    )
}
