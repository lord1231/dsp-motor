package com.ornek.dsp

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.*

class MainActivity : Activity() {
    private val gains = FloatArray(DspService.FREQS.size)
    private var running = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33)
            requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 1)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 120, 48, 48)
        }
        listOf("Bas", "Alt orta", "Orta", "Üst orta", "Tiz").forEachIndexed { i, name ->
            val label = TextView(this).apply { text = "$name: 0 dB" }
            val bar = SeekBar(this).apply { max = 24; progress = 12 }
            bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar, p: Int, user: Boolean) {
                    gains[i] = (p - 12).toFloat()
                    label.text = "$name: ${p - 12} dB"
                    if (running) send()
                }
                override fun onStartTrackingTouch(s: SeekBar) {}
                override fun onStopTrackingTouch(s: SeekBar) {}
            })
            root.addView(label)
            root.addView(bar)
        }
        root.addView(Button(this).apply {
            text = "Başlat"
            setOnClickListener { running = true; send() }
        })
        root.addView(Button(this).apply {
            text = "Durdur"
            setOnClickListener {
                running = false
                stopService(Intent(this@MainActivity, DspService::class.java))
            }
        })
        setContentView(root)
    }

    private fun send() {
        startForegroundService(Intent(this, DspService::class.java).putExtra("gains", gains))
    }
}
