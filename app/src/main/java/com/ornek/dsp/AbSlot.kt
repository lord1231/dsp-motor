package com.ornek.dsp

/** A/B karşılaştırması için saklanan ses ayarı. */
class AbSlot(val preamp: Int, val gains: IntArray, val comp: Int, val deEss: Boolean) {
    fun encode() = "$preamp|$comp|$deEss|${EqMath.encode(gains)}"

    companion object {
        val NAMES = listOf("A", "B")

        fun decode(text: String?): AbSlot? {
            val parts = text?.split("|", limit = 4) ?: return null
            if (parts.size != 4) return null
            val preamp = parts[0].toIntOrNull() ?: return null
            val comp = parts[1].toIntOrNull() ?: return null
            return AbSlot(preamp, EqMath.decode(parts[3]), comp, parts[2] == "true")
        }
    }
}
