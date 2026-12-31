package com.ornek.dsp

/** Yedekteki her anahtarın beklenen türünü denetler. */
object BackupRules {
    private val INTS = setOf("preamp", "comp", "ceiling", "balance", "bass", "virt", "mix_amount",
        "reverb") + listOf("cthr", "cratio", "catt", "crel", "cgain")
        .flatMap { key -> (0..2).map { "$key$it" } }
    private val BOOLEANS = setOf("auto", "limiter", "mix_on", "mix_bt", "deess", "comp_custom")
    private val STRINGS = setOf("gains", "mix", "my_names", "mix_names", "ab_A", "ab_B")

    /** Bilinmeyen anahtarlar yedekten kabul edilmez. */
    fun isValid(key: String, value: Any): Boolean = when {
        key in INTS -> value is Int
        key in BOOLEANS -> value is Boolean
        key in STRINGS || key.startsWith("my:") || key.startsWith("mix:") -> value is String
        else -> false
    }
}
