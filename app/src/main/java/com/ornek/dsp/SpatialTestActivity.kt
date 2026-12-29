package com.ornek.dsp

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView

class SpatialTestActivity : Activity() {
    private lateinit var status: TextView
    private var azimuth = 0f
    private var elevation = 0f
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(28, 32, 28, 24) }
        status = TextView(this).apply { textSize = 18f; gravity = Gravity.CENTER; text = "HRTF motoru başlatılıyor…" }
        root.addView(status)
        val spatial = SpatialAudioProcessor(this)
        status.text = if (spatial.initialized) "HRTF hazır – kulaklık binaural işlemci kullanılabilir"
                      else "HRTF verisi veya native motor bulunamadı. Ses işleme devre dışı."
        addSlider(root, "Azimut", -180, 180) { azimuth = it.toFloat(); spatial.setPosition(azimuth, elevation) }
        addSlider(root, "Elevasyon", -45, 45) { elevation = it.toFloat(); spatial.setPosition(azimuth, elevation) }
        val note = TextView(this).apply {
            text = "Bu ekran motor durumunu ve kaynak konumunu kontrol eder. Test tonu oynatma, gerçek PCM çıkış hattı doğrulamasından sonra etkinleştirilecektir."
            textSize = 14f
        }
        root.addView(note)
        setContentView(root)
    }
    private fun addSlider(root: LinearLayout, title: String, min: Int, max: Int, changed: (Int) -> Unit) {
        root.addView(TextView(this).apply { text = "$title: 0°"; textSize = 16f })
        root.addView(SeekBar(this).apply {
            this.max = max - min; progress = -min
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    val value = progress + min
                    (root.getChildAt(root.childCount - 1 - 1) as? TextView)?.text = "$title: $value°"
                    changed(value)
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        })
    }
}
