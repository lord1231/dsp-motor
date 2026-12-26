package com.ornek.dsp

import android.app.Activity
import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import android.os.Bundle
import android.widget.*

class MainActivity : Activity() {
    private lateinit var prefs: SharedPreferences
    private lateinit var status: TextView
    private lateinit var root: LinearLayout
    private val presetButtons = mutableListOf<Pair<EqPreset, Button>>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("eq", MODE_PRIVATE)
        if (Build.VERSION.SDK_INT >= 33)
            requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 1)
        build()
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun build() {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 96, 48, 96)
        }
        status = TextView(this).apply { textSize = 18f }
        root.addView(status)
        button("Başlat") { send() }
        button("Durdur") {
            stopService(Intent(this, DspService::class.java))
            later()
        }
        addPresetSelector()
        check("Otomatik headroom", "auto")
        check("Sınırlayıcı (limiter)", "limiter")
        cycle("Sınırlayıcı tavanı", "ceiling", Dynamics.CEILINGS)
        cycle("Kompresör", "comp", Dynamics.LEVELS)
        button("EQ sıfırla") {
            prefs.edit().remove("gains").remove("preamp").apply()
            build()
            update()
        }
        slider("Preamp", prefs.getInt("preamp", 0)) {
            prefs.edit().putInt("preamp", it).apply()
        }

        // Eight display groups organize the existing 33 sliders.
        // Gain storage and DSP band indices remain unchanged.
        val gains = EqMath.decode(prefs.getString("gains", null))
        EqFrequencyRegions.ALL.forEach { region ->
            root.addView(TextView(this).apply {
                text = "${region.name}  •  ${region.rangeLabel}"
                textSize = 20f
                setPadding(0, 28, 0, 4)
            })
            root.addView(TextView(this).apply {
                text = region.character
                textSize = 14f
                setPadding(0, 0, 0, 8)
            })
            region.bandIndices().forEach { i ->
                slider("${EqMath.CENTERS[i]} Hz", gains[i]) {
                    gains[i] = it
                    prefs.edit().putString("gains", EqMath.encode(gains)).apply()
                }
            }
        }
        setContentView(ScrollView(this).apply { addView(root) })
        refresh()
    }

    private fun addPresetSelector() {
        root.addView(TextView(this).apply {
            text = "Hazır EQ Presetleri"
            textSize = 20f
            setPadding(0, 28, 0, 4)
        })
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        presetButtons.clear()
        EqPresets.ALL.forEach { preset ->
            val b = Button(this)
            b.setOnClickListener {
                if (PresetState.isValid(preset)) {
                    prefs.edit()
                        .putString("gains", EqMath.encode(preset.gains))
                        .putInt("preamp", preset.preamp)
                        .apply()
                    build()
                    update()
                }
            }
            presetButtons.add(preset to b)
            row.addView(b)
        }
        root.addView(HorizontalScrollView(this).apply { addView(row) })
        markPreset()
    }

    // Eşleşen preset işaretlenir; hiçbiri eşleşmiyorsa ayar "özel"dir
    private fun markPreset() {
        val active = EqPresets.detectCurrentPreset(
            EqMath.decode(prefs.getString("gains", null)), prefs.getInt("preamp", 0))
        presetButtons.forEach { (preset, b) ->
            b.text = if (preset.id == active) "✓ ${preset.name}" else preset.name
        }
    }

    private fun button(name: String, action: () -> Unit) {
        root.addView(Button(this).apply {
            text = name
            setOnClickListener { action() }
        })
    }

    // Her dokunuşta bir sonraki seçeneğe geçer
    private fun cycle(name: String, key: String, options: List<String>) {
        val b = Button(this)
        fun current() = prefs.getInt(key, 0).coerceIn(0, options.size - 1)
        b.text = "$name: ${options[current()]}"
        b.setOnClickListener {
            val next = (current() + 1) % options.size
            prefs.edit().putInt(key, next).apply()
            b.text = "$name: ${options[next]}"
            update()
        }
        root.addView(b)
    }

    private fun check(name: String, key: String) {
        root.addView(CheckBox(this).apply {
            text = name
            isChecked = prefs.getBoolean(key, true)
            setOnCheckedChangeListener { _, on ->
                prefs.edit().putBoolean(key, on).apply()
                update()
            }
        })
    }

    private fun slider(name: String, start: Int, save: (Int) -> Unit) {
        val label = TextView(this).apply { text = "$name: $start dB" }
        val bar = SeekBar(this).apply {
            max = EqMath.LIMIT * 2
            progress = start + EqMath.LIMIT
        }
        bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar, p: Int, user: Boolean) {
                val db = p - EqMath.LIMIT
                label.text = "$name: $db dB"
                save(db)
                markPreset()
                update()
            }
            override fun onStartTrackingTouch(s: SeekBar) {}
            override fun onStopTrackingTouch(s: SeekBar) {}
        })
        root.addView(label)
        root.addView(bar)
    }

    private fun update() {
        if (DspService.active) send()
    }

    private fun send() {
        startForegroundService(Intent(this, DspService::class.java))
        later()
    }

    private fun later() {
        status.postDelayed({ refresh() }, 400)
    }

    private fun refresh() {
        status.text = if (DspService.active) "Durum: AÇIK" else "Durum: KAPALI"
    }
}
