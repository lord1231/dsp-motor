package com.ornek.dsp

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.widget.*
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread
import kotlin.math.roundToInt

/** AutoEq (Jaakko Pasanen, MIT lisansı) kulaklık profillerini arar ve uygular. */
class AutoEqActivity : Activity() {
    private val base = "https://raw.githubusercontent.com/jaakkopasanen/AutoEq/master/results"
    private lateinit var status: TextView
    private lateinit var results: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(40, 96, 40, 96)
        val input = EditText(this)
        input.hint = "Kulaklık modeli, örn. WH-1000XM5"
        input.isSingleLine = true
        status = TextView(this)
        status.text = "Binlerce kulaklık profili. İnternet gerekir. Kaynak: AutoEq, Jaakko Pasanen (MIT)."
        results = LinearLayout(this)
        results.orientation = LinearLayout.VERTICAL
        val search = Button(this)
        search.text = "Ara"
        search.setOnClickListener { search(input.text.toString().trim()) }
        root.addView(input)
        root.addView(search)
        root.addView(status)
        root.addView(results)
        setContentView(ScrollView(this).apply { addView(root) })
    }

    private fun download(url: String): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 15000
        connection.readTimeout = 15000
        try {
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    // Liste bir gün boyunca telefonda saklanır
    private fun index(): String {
        val file = File(cacheDir, "autoeq.md")
        if (file.exists() && System.currentTimeMillis() - file.lastModified() < 86_400_000) {
            return file.readText()
        }
        return download("$base/INDEX.md").also { file.writeText(it) }
    }

    private fun background(work: () -> Unit) {
        status.text = "Yükleniyor..."
        thread {
            try {
                work()
            } catch (e: Exception) {
                runOnUiThread { status.text = "İndirilemedi. İnternet bağlantısını kontrol edin." }
            }
        }
    }

    private fun search(query: String) {
        if (query.length < 2) {
            status.text = "En az 2 harf yazın"
            return
        }
        results.removeAllViews()
        background {
            val words = query.split(" ").filter { it.isNotEmpty() }
            // Satır biçimi: - [ad](./yol) by kaynak
            val found = index().lineSequence().mapNotNull { line ->
                val middle = line.indexOf("](./")
                val end = line.lastIndexOf(") by ")
                if (!line.startsWith("- [") || middle < 0 || end < middle) return@mapNotNull null
                val name = line.substring(3, middle)
                if (!words.all { name.contains(it, ignoreCase = true) }) return@mapNotNull null
                Triple(name, line.substring(middle + 4, end), line.substring(end + 5))
            }.take(40).toList()
            runOnUiThread {
                results.removeAllViews()
                status.text = if (found.isEmpty()) "Bulunamadı"
                    else "${found.size} sonuç. Yüklemek için dokunun."
                found.forEach { (name, path, source) ->
                    val button = Button(this)
                    button.text = "$name\n$source"
                    button.isAllCaps = false
                    button.setOnClickListener { load(name, path, source) }
                    results.addView(button)
                }
            }
        }
    }

    private fun load(name: String, path: String, source: String) {
        background {
            val file = path.substringAfterLast('/')
            val gains = Extras.parseAutoEq(download("$base/$path/$file%20GraphicEQ.txt"))
            runOnUiThread {
                if (gains == null) {
                    status.text = "Profil okunamadı"
                } else {
                    status.text = "Nereye yüklensin?"
                    choose(name, source, gains)
                }
            }
        }
    }

    private fun choose(name: String, source: String, gains: IntArray) {
        val mix = toMixer(gains)
        val summary = Mix.NAMES.indices.joinToString("\n") { "${Mix.NAMES[it]}: ${mix[it] * 0.5f} dB" }
        AlertDialog.Builder(this)
            .setTitle(name)
            .setMessage("Ölçüm kaynağı: $source\n\nMikser karşılığı (yaklaşık):\n$summary")
            .setPositiveButton("Miksere yükle") { _, _ ->
                // Çift uygulama olmasın diye 33 bant EQ düzleştirilir
                prefs().edit().remove("gains").putInt("preamp", 0)
                    .putString("mix", mix.joinToString(",")).putInt("mix_amount", 100)
                    .putBoolean("mix_on", true).putBoolean("mix_bt", false).apply()
                done("$name miksere yüklendi")
            }
            .setNeutralButton("33 bant EQ (daha hassas)") { _, _ ->
                prefs().edit().putString("gains", EqMath.encode(gains)).remove("mix")
                    .putInt("preamp", 0).putBoolean("mix_on", false).apply()
                done("$name 33 bant EQ'ya yüklendi")
            }
            .setNegativeButton("Vazgeç", null)
            .show()
    }

    // Her mikser kanalı = o aralıktaki bantların ortalaması (yarım dB)
    private fun toMixer(gains: IntArray) = IntArray(Mix.NAMES.size) { channel ->
        val bands = gains.indices.filter { Mix.channel(EqMath.CENTERS[it]) == channel }
        (bands.map { gains[it] }.average() * 2).roundToInt().coerceIn(-Mix.STEPS, Mix.STEPS)
    }

    private fun prefs() = getSharedPreferences("eq", MODE_PRIVATE)

    private fun done(message: String) {
        if (DspService.active) startForegroundService(Intent(this, DspService::class.java))
        status.text = message
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }
}
