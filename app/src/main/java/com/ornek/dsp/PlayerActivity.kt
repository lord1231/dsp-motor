package com.ornek.dsp

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.*

class PlayerActivity : Activity() {
    private class Control(val key: String, val label: String, val min: Int, val max: Int,
                          val start: Int, val show: (Int) -> String)

    private val controls: List<Control> = buildList {
        add(Control("mix", "Yankı miktarı", 0, 100, 0) { "%$it" })
        add(Control("rt", "Yankı süresi", 2, 60, 12) { "${it / 10f} sn" })
        add(Control("pre", "Ön gecikme", 0, 200, 20) { "$it ms" })
        add(Control("diff", "Yayılma", 0, 100, 60) { "%$it" })
        listOf("Bas", "Orta", "Tiz").forEachIndexed { b, name ->
            add(Control("thr$b", "$name eşik", -48, 0, 0) { "$it dB" })
            add(Control("ratio$b", "$name oran", 1, 10, 1) { "$it:1" })
            add(Control("att$b", "$name atak", 1, 100, 10) { "$it ms" })
            add(Control("rel$b", "$name bırakma", 20, 500, 120) { "$it ms" })
            add(Control("gain$b", "$name kazanç", 0, 12, 0) { "$it dB" })
        }
    }
    private val values = HashMap<String, Int>()
    private var uri: Uri? = null
    private var player: FilePlayer? = null
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("player", MODE_PRIVATE)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 96, 48, 96)
        }
        status = TextView(this).apply { text = "Dosya seçilmedi"; textSize = 16f }
        root.addView(status)
        root.addView(button("Müzik dosyası seç") {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("audio/*"), 1)
        })
        root.addView(button("Çal") { play() })
        root.addView(button("Durdur") { stopPlayer() })
        root.addView(TextView(this).apply {
            text = "Genel ekolayzır açıksa bu sese de uygulanır."
        })
        controls.forEach { c ->
            values[c.key] = prefs.getInt(c.key, c.start).coerceIn(c.min, c.max)
            val label = TextView(this).apply { setPadding(0, 32, 0, 0) }
            fun show() { label.text = "${c.label}: ${c.show(values.getValue(c.key))}" }
            show()
            val bar = SeekBar(this)
            bar.max = c.max - c.min
            bar.progress = values.getValue(c.key) - c.min
            bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar, p: Int, user: Boolean) {
                    values[c.key] = p + c.min
                    show()
                    prefs.edit().putInt(c.key, p + c.min).apply()
                    player?.settings = ChainSettings(HashMap(values))
                }
                override fun onStartTrackingTouch(s: SeekBar) {}
                override fun onStopTrackingTouch(s: SeekBar) {}
            })
            root.addView(label)
            root.addView(bar)
        }
        setContentView(ScrollView(this).apply { addView(root) })
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != 1 || resultCode != RESULT_OK) return
        stopPlayer()
        uri = data?.data
        status.text = "Dosya hazır"
    }

    private fun play() {
        val file = uri ?: run { status.text = "Önce dosya seçin"; return }
        stopPlayer()
        var created: FilePlayer? = null
        created = FilePlayer(applicationContext, file, ChainSettings(HashMap(values))) { error ->
            runOnUiThread {
                if (player === created) {
                    player = null
                    status.text = error ?: "Bitti"
                }
            }
        }
        player = created
        status.text = "Çalıyor"
        created.start()
    }

    private fun stopPlayer() {
        player?.finish()
        player = null
        status.text = if (uri == null) "Dosya seçilmedi" else "Durduruldu"
    }

    override fun onStop() {
        stopPlayer()
        super.onStop()
    }

    private fun button(name: String, action: () -> Unit) = Button(this).apply {
        text = name
        isAllCaps = false
        setOnClickListener { action() }
    }
}
