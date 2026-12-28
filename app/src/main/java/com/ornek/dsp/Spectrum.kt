package com.ornek.dsp

import android.app.Activity
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.media.audiofx.Visualizer
import android.view.View
import kotlin.math.hypot
import kotlin.math.ln

/** Çalan sesin 16 kanallı hareketli göstergesi. Ses kaydetmez, saklamaz. */
class Spectrum(private val activity: Activity) : View(activity) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val names = listOf("50", "100", "150", "200", "300", "400", "600", "800",
        "1.2k", "1.6k", "2.4k", "3.2k", "4.8k", "7k", "10k", "15k")

    // Her kanalın üst sınırı (Hz); son kanal kalanını alır
    private val upper = floatArrayOf(70f, 120f, 170f, 250f, 350f, 500f, 700f, 1000f,
        1400f, 2000f, 2800f, 4000f, 6000f, 8500f, 12000f)
    private val levels = FloatArray(names.size)
    private val d = resources.displayMetrics.density
    private var visualizer: Visualizer? = null
    private var error = ""

    private fun allowed() = activity.checkSelfPermission("android.permission.RECORD_AUDIO") ==
        PackageManager.PERMISSION_GRANTED

    init {
        setBackgroundColor(Color.rgb(11, 13, 17))
        setOnClickListener {
            if (allowed()) start()
            else activity.requestPermissions(arrayOf("android.permission.RECORD_AUDIO"), 3)
        }
    }

    private fun start() {
        if (visualizer != null || !allowed()) return
        var created: Visualizer? = null
        try {
            // Oturum 0 = genel ses çıkışı
            val v = Visualizer(0)
            created = v
            v.captureSize = Visualizer.getCaptureSizeRange()[1]
            v.setDataCaptureListener(object : Visualizer.OnDataCaptureListener {
                override fun onWaveFormDataCapture(v: Visualizer, wave: ByteArray, rate: Int) {}
                override fun onFftDataCapture(v: Visualizer, fft: ByteArray, rate: Int) =
                    update(fft, rate / 1000f)
            }, Visualizer.getMaxCaptureRate(), false, true)
            v.enabled = true
            visualizer = v
            error = ""
        } catch (e: RuntimeException) {
            created?.release()
            error = "Bu telefonda ses göstergesi açılamadı"
        }
        invalidate()
    }

    private fun channel(hz: Float): Int {
        val i = upper.indexOfFirst { hz <= it }
        return if (i < 0) upper.size else i
    }

    private fun update(fft: ByteArray, sampleRate: Float) {
        val peaks = FloatArray(levels.size)
        for (k in 1 until fft.size / 2) {
            val magnitude = hypot(fft[2 * k].toFloat(), fft[2 * k + 1].toFloat())
            val band = channel(k * sampleRate / fft.size)
            peaks[band] = maxOf(peaks[band], magnitude)
        }
        for (i in levels.indices) {
            val level = (ln(1f + peaks[i]) / ln(182f)).coerceIn(0f, 1f)
            levels[i] = maxOf(level, levels[i] * 0.85f)
        }
        invalidate()
    }

    private fun stop() {
        visualizer?.release()
        visualizer = null
        levels.fill(0f)
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (hasWindowFocus) start()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility == VISIBLE) start() else stop()
    }

    override fun onDetachedFromWindow() {
        stop()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        paint.textAlign = Paint.Align.CENTER
        if (visualizer == null) {
            paint.color = Color.WHITE
            paint.textSize = 14 * d
            val text = error.ifEmpty { "Hareketli mix için dokunun (ses izni gerekir)" }
            canvas.drawText(text, width / 2f, height / 2f, paint)
            return
        }
        val w = width.toFloat() / levels.size
        val bottom = height - 16 * d
        paint.textSize = 8 * d
        for (i in levels.indices) {
            val bars = (levels[i] * 12).toInt()
            for (b in 0 until 12) {
                paint.color = when {
                    b >= bars -> Color.rgb(32, 38, 46)
                    b >= 10 -> Color.rgb(255, 92, 92)
                    b >= 8 -> Color.rgb(245, 165, 36)
                    else -> Color.rgb(0, 229, 255)
                }
                val y = bottom - (b + 1) * bottom / 12
                canvas.drawRect(i * w + 2 * d, y + d, (i + 1) * w - 2 * d, y + bottom / 12 - d, paint)
            }
            paint.color = Color.LTGRAY
            canvas.drawText(names[i], i * w + w / 2, height - 4 * d, paint)
        }
    }
}
