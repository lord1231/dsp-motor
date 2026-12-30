package com.ornek.dsp

import android.app.Activity
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.util.Locale
import kotlin.math.sin

class SpatialTestActivity : Activity() {
    private lateinit var processor: SpatialAudioProcessor
    private lateinit var status: TextView
    private lateinit var positionLabel: TextView
    private lateinit var directionView: DirectionView
    private lateinit var azimuth: SeekBar
    private lateinit var elevation: SeekBar

    private var azimuthDegrees = 0
    private var elevationDegrees = 0
    private var initialized = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(6, 12, 22)
        processor = SpatialAudioProcessor()
        buildUi()
        initializeEngine()
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 32, 36, 32)
            setBackgroundColor(Color.rgb(6, 12, 22))
        }

        root.addView(label("SPATIAL AUDIO / HRTF", 22f, Color.WHITE))
        root.addView(label("MIT KEMAR binaural headphone renderer", 13f, Color.rgb(0, 156, 255)))

        directionView = DirectionView()
        root.addView(directionView, LinearLayout.LayoutParams(-1, dp(230)))

        positionLabel = label("Azimut: 0°   Yükselti: 0°", 15f, Color.WHITE)
        root.addView(positionLabel)

        root.addView(label("Azimut (-180° / +180°)", 13f, Color.LTGRAY))
        azimuth = SeekBar(this).apply {
            max = 360
            progress = 180
        }
        root.addView(azimuth)

        root.addView(label("Yükselti (-45° / +45°)", 13f, Color.LTGRAY))
        elevation = SeekBar(this).apply {
            max = 90
            progress = 45
        }
        root.addView(elevation)

        azimuth.setOnSeekBarChangeListener(listener { value ->
            azimuthDegrees = value - 180
            updatePosition()
        })
        elevation.setOnSeekBarChangeListener(listener { value ->
            elevationDegrees = value - 45
            updatePosition()
        })

        val bypass = Switch(this).apply {
            text = "HRTF Bypass"
            setTextColor(Color.WHITE)
            setOnCheckedChangeListener { _, enabled ->
                processor.setBypass(enabled)
            }
        }
        root.addView(bypass)

        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        controls.addView(button("440 Hz") { runTest { processor.startTone() } },
            LinearLayout.LayoutParams(0, dp(52), 1f))
        controls.addView(button("Pink Noise") { runTest { processor.startPinkNoise() } },
            LinearLayout.LayoutParams(0, dp(52), 1f))
        controls.addView(button("Durdur") { processor.stop() },
            LinearLayout.LayoutParams(0, dp(52), 1f))
        root.addView(controls)

        status = label("SOFA verisi hazırlanıyor…", 13f, Color.LTGRAY)
        root.addView(status)
        root.addView(label(
            "Bu ekran yalnızca uygulamanın ürettiği test sinyalini işler. " +
                "Diğer uygulamaların sesine müdahale etmez. DSP servisi açıksa test sesi de " +
                "genel ses efektlerinden geçebilir.",
            12f, Color.rgb(143, 164, 188)
        ))
        root.addView(button("Geri") { finish() })

        setContentView(android.widget.ScrollView(this).apply { addView(root) })
    }

    private fun initializeEngine() {
        Thread({
            val result = try {
                processor.initialize(this)
            } catch (error: Exception) {
                runOnUiThread {
                    status.text = "HRTF başlatılamadı: ${error.message}"
                }
                false
            }

            runOnUiThread {
                initialized = result
                status.text = if (result) {
                    "HRTF hazır · 48 kHz · ${processor.run { true }.let { "SOFA" }}"
                } else {
                    "HRTF motoru yüklenemedi. Test çıkışı devre dışı."
                }
                updatePosition()
            }
        }, "HRTF-Init").start()
    }

    private fun updatePosition() {
        positionLabel.text = String.format(
            Locale.US, "Azimut: %d°   Yükselti: %d°",
            azimuthDegrees, elevationDegrees
        )
        directionView.setDirection(azimuthDegrees, elevationDegrees)
        if (!initialized) return

        status.text = "Yön filtresi güncelleniyor…"
        processor.setPosition(azimuthDegrees.toFloat(), elevationDegrees.toFloat()) { success ->
            runOnUiThread {
                status.text = if (success) {
                    "Aktif · filtre geçişi yumuşatılıyor"
                } else {
                    "Bu yön için HRIR yüklenemedi"
                }
            }
        }
    }

    private fun runTest(action: () -> Unit) {
        if (!initialized) {
            Toast.makeText(this, "HRTF motoru henüz hazır değil", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            processor.setPosition(azimuthDegrees.toFloat(), elevationDegrees.toFloat())
            action()
        } catch (error: Exception) {
            status.text = error.message ?: "Test başlatılamadı"
        }
    }

    private fun listener(change: (Int) -> Unit) =
        object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {
                if (fromUser) change(value)
            }
            override fun onStartTrackingTouch(bar: SeekBar) {}
            override fun onStopTrackingTouch(bar: SeekBar) {}
        }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private fun label(value: String, size: Float, color: Int) =
        TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            setPadding(0, dp(8), 0, dp(8))
        }

    private fun button(value: String, action: () -> Unit) =
        Button(this).apply {
            text = value
            isAllCaps = false
            setOnClickListener { action() }
        }

    override fun onPause() {
        processor.stop()
        super.onPause()
    }

    override fun onDestroy() {
        processor.close()
        super.onDestroy()
    }

    private inner class DirectionView : View(this@SpatialTestActivity) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private var az = 0
        private var el = 0

        fun setDirection(azimuth: Int, elevation: Int) {
            az = azimuth
            el = elevation
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f
            val cy = height / 2f
            val radius = minOf(width, height) * 0.34f

            paint.style = Paint.Style.STROKE
            paint.strokeWidth = dp(2).toFloat()
            paint.color = Color.rgb(52, 75, 104)
            canvas.drawCircle(cx, cy, radius, paint)
            canvas.drawLine(cx, cy - radius, cx, cy + radius, paint)
            canvas.drawLine(cx - radius, cy, cx + radius, cy, paint)

            paint.style = Paint.Style.FILL
            paint.color = Color.rgb(0, 156, 255)
            canvas.drawOval(
                cx - radius * 0.38f, cy - radius * 0.66f,
                cx + radius * 0.38f, cy + radius * 0.66f, paint
            )
            paint.color = Color.WHITE
            canvas.drawCircle(cx - radius * 0.43f, cy, radius * 0.16f, paint)
            canvas.drawCircle(cx + radius * 0.43f, cy, radius * 0.16f, paint)

            val radians = Math.toRadians(az.toDouble())
            val horizontal = sin(radians).toFloat()
            val vertical = -kotlin.math.cos(radians).toFloat()
            val elevationOffset = (el / 45f).coerceIn(-1f, 1f) * radius * 0.18f
            val sourceX = cx + horizontal * radius * 0.92f
            val sourceY = cy + vertical * radius * 0.92f - elevationOffset

            paint.color = Color.rgb(255, 176, 64)
            canvas.drawCircle(sourceX, sourceY, dp(9).toFloat(), paint)
            paint.color = Color.WHITE
            paint.textSize = dp(12).toFloat()
            paint.textAlign = Paint.Align.CENTER
            canvas.drawText("ÖN", cx, cy - radius - dp(10), paint)
            canvas.drawText("ARKA", cx, cy + radius + dp(20), paint)
        }
    }
}
