package com.ornek.dsp

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.widget.*

class MixerActivity : Activity() {
    private lateinit var prefs: SharedPreferences
    private lateinit var root: LinearLayout
    private var scroll: ScrollView? = null

    // Yarım dB adımları: Sub, Kick, Bas, Gövde, Orta, Vokal, Netlik, Hava
    private val codecs = listOf(
        "SBC" to "2,2,0,-2,0,2,1,2",
        "AAC" to "2,1,0,-1,0,1,0,1",
        "aptX" to "1,1,0,-1,0,0,0,1",
        "aptX HD" to "1,1,0,-1,0,0,0,0",
        "LDAC" to "1,0,0,0,0,0,0,0")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("eq", MODE_PRIVATE)
        build()
    }

    private fun build() {
        val y = scroll?.scrollY ?: 0
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 96, 48, 96)
        }
        text("Stüdyo mikser", 22f)
        text("Bu ayarlar 33 bant EQ'nun üstüne eklenir.", 13f)
        check("Mikser açık", "mix_on", false)
        check("Yalnızca Bluetooth bağlıyken uygula", "mix_bt", false)
        text("Codec'e göre hazır ayar (önce Bluetooth ekranından codec'e bakın)", 14f)
        codecs.forEach { (name, data) ->
            button("$name hazır ayarı") {
                prefs.edit().putString("mix", data).putInt("mix_amount", 100)
                    .putBoolean("mix_on", true).apply()
                update()
                build()
                Toast.makeText(this, "$name ayarı yüklendi", Toast.LENGTH_SHORT).show()
            }
        }
        val values = Mix.decode(prefs.getString("mix", null))
        Mix.NAMES.forEachIndexed { i, name ->
            slider(values[i] + Mix.STEPS, Mix.STEPS * 2, { "$name: ${(it - Mix.STEPS) * 0.5f} dB" }) {
                values[i] = it - Mix.STEPS
                prefs.edit().putString("mix", values.joinToString(",")).apply()
            }
        }
        slider(prefs.getInt("mix_amount", 100) / 5, 30, { "Yoğunluk: %${it * 5}" }) {
            prefs.edit().putInt("mix_amount", it * 5).apply()
        }
        button("Bu ayarı adlandırıp kaydet") { askName() }
        button("Mikseri sıfırla") {
            prefs.edit().remove("mix").remove("mix_amount").apply()
            update()
            build()
        }
        if (names().isNotEmpty()) text("Kayıtlarım (basılı tutunca silinir)", 16f)
        names().forEach { name ->
            button(name) { load(name) }.setOnLongClickListener { confirmDelete(name); true }
        }
        button("Geri") { finish() }
        val view = ScrollView(this).apply { addView(root) }
        scroll = view
        setContentView(view)
        view.post { view.scrollTo(0, y) }
    }

    private fun names() = prefs.getString("mix_names", "")!!.split("\n").filter { it.isNotEmpty() }

    private fun askName() {
        val input = EditText(this)
        AlertDialog.Builder(this).setTitle("Ayarın adı").setView(input)
            .setPositiveButton("Kaydet") { _, _ ->
                val name = input.text.toString().trim().replace("\n", " ")
                if (name.isNotEmpty()) {
                    val data = "${prefs.getInt("mix_amount", 100)}|${prefs.getString("mix", "")}"
                    prefs.edit().putString("mix:$name", data)
                        .putString("mix_names", (names() - name + name).joinToString("\n")).apply()
                    build()
                }
            }.setNegativeButton("Vazgeç", null).show()
    }

    private fun load(name: String) {
        val data = prefs.getString("mix:$name", null) ?: return
        prefs.edit().putInt("mix_amount", data.substringBefore("|").toIntOrNull() ?: 100)
            .putString("mix", data.substringAfter("|")).putBoolean("mix_on", true).apply()
        update()
        build()
        Toast.makeText(this, "$name yüklendi", Toast.LENGTH_SHORT).show()
    }

    private fun confirmDelete(name: String) {
        AlertDialog.Builder(this).setMessage("$name silinsin mi?")
            .setPositiveButton("Sil") { _, _ ->
                prefs.edit().remove("mix:$name")
                    .putString("mix_names", (names() - name).joinToString("\n")).apply()
                build()
            }.setNegativeButton("Vazgeç", null).show()
    }

    private fun update() {
        if (DspService.active) startForegroundService(Intent(this, DspService::class.java))
    }

    private fun text(s: String, size: Float): TextView {
        val t = TextView(this)
        t.text = s
        t.textSize = size
        t.setPadding(0, 24, 0, 8)
        root.addView(t)
        return t
    }

    private fun check(name: String, key: String, initial: Boolean) {
        val box = Switch(this)
        box.text = name
        box.isChecked = prefs.getBoolean(key, initial)
        box.setOnCheckedChangeListener { _, on ->
            prefs.edit().putBoolean(key, on).apply()
            update()
        }
        root.addView(box)
    }

    private fun button(name: String, action: () -> Unit): Button {
        val b = Button(this)
        b.text = name
        b.isAllCaps = false
        b.setOnClickListener { action() }
        root.addView(b)
        return b
    }

    private fun slider(start: Int, max: Int, label: (Int) -> String, save: (Int) -> Unit) {
        val title = text(label(start), 15f)
        val bar = SeekBar(this)
        bar.max = max
        bar.progress = start
        bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar, p: Int, user: Boolean) {
                title.text = label(p)
                save(p)
                update()
            }
            override fun onStartTrackingTouch(s: SeekBar) {}
            override fun onStopTrackingTouch(s: SeekBar) {}
        })
        root.addView(bar)
    }
}
