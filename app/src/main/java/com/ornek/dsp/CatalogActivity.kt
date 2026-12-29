package com.ornek.dsp

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.View
import android.widget.*

/** mix: yarım dB, Sub..Hava. Üreticinin ayarı değil, bizim başlangıç önerimiz. */
class Device(val category: String, val name: String, val specs: String,
             val source: String, val mix: String)

private val DEVICES = listOf(
    Device("Kulaklık", "Sony WH-1000XM5",
        "Tip: kapalı, dinamik\nSürücü: 30 mm, neodim\nAğırlık: yaklaşık 250 g\n" +
            "Empedans (kablolu): 48 Ω açık, 16 Ω kapalı\nFrekans (kablolu): 4 Hz - 40 kHz\n" +
            "Bluetooth codec: SBC, AAC, LDAC", "Sony ürün sayfaları", "-2,-1,-2,-2,0,2,2,1"),
    Device("Araç hoparlörü", "Pioneer TS-A1670F",
        "16,5 cm, 3 yollu koaksiyel\nGüç: 70 W nominal, 320 W maks.\nFrekans: 37 Hz - 24 kHz\n" +
            "Hassasiyet: 87 dB\nEmpedans: 4 Ω", "Pioneer", "-6,2,3,-2,-1,1,1,1"),
    Device("Araç hoparlörü", "Pioneer TS-A1671F",
        "16,5 cm koaksiyel\nGüç: 70 W nominal, 320 W maks.\nFrekans: 37 Hz - 31 kHz\n" +
            "Hassasiyet: 91 dB\nEmpedans: 4 Ω", "Pioneer", "-6,2,2,-2,-1,1,0,0"),
    Device("Araç hoparlörü", "Pioneer TS-A1600C",
        "16,5 cm komponent\nGüç: 80 W nominal, 350 W maks.\nFrekans: 34 Hz - 49 kHz\n" +
            "Hassasiyet: 85 dB\nEmpedans: 4 Ω\nTweeter: 29 mm", "Pioneer", "-4,3,2,-2,0,1,1,0"))

/** Genel 2D çizim; gerçek ürünün tasarımı değildir. */
class DeviceIcon(context: Context, private val category: String) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(canvas: Canvas) {
        val x = width / 2f
        val y = height / 2f
        val r = minOf(x, y) * 0.75f
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = r / 8
        paint.color = Color.rgb(0, 156, 255)
        if (category == "Kulaklık") {
            canvas.drawArc(RectF(x - r, y - r, x + r, y + r), 180f, 180f, false, paint)
            paint.style = Paint.Style.FILL
            canvas.drawRoundRect(x - r * 1.15f, y, x - r * 0.6f, y + r * 0.85f, r / 5, r / 5, paint)
            canvas.drawRoundRect(x + r * 0.6f, y, x + r * 1.15f, y + r * 0.85f, r / 5, r / 5, paint)
        } else {
            canvas.drawCircle(x, y, r, paint)
            canvas.drawCircle(x, y, r * 0.65f, paint)
            paint.style = Paint.Style.FILL
            canvas.drawCircle(x, y, r * 0.25f, paint)
        }
    }
}

class CatalogActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val d = resources.displayMetrics.density
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setPadding((14 * d).toInt(), (32 * d).toInt(), (14 * d).toInt(), (24 * d).toInt())
        fun label(s: String, size: Float, color: Int) = TextView(this).apply {
            text = s
            textSize = size
            setTextColor(color)
        }
        root.addView(label("CİHAZ KATALOĞU", 22f, Color.WHITE))
        val autoEq = Button(this)
        autoEq.text = "Kulaklık ara (binlerce AutoEq profili)"
        autoEq.setOnClickListener { startActivity(Intent(this, AutoEqActivity::class.java)) }
        root.addView(autoEq)
        DEVICES.groupBy { it.category }.forEach { (category, list) ->
            root.addView(label(category, 16f, Color.rgb(0, 156, 255)))
            list.forEach { device ->
                val card = LinearLayout(this)
                card.background = GradientDrawable().apply {
                    setColor(Color.rgb(14, 26, 42))
                    cornerRadius = 10 * d
                }
                card.setPadding((8 * d).toInt(), (8 * d).toInt(), (8 * d).toInt(), (8 * d).toInt())
                card.addView(DeviceIcon(this, category),
                    LinearLayout.LayoutParams((64 * d).toInt(), (64 * d).toInt()))
                card.addView(label("${device.name}\nTeknik özellikler için dokunun", 15f, Color.WHITE))
                card.setOnClickListener { details(device) }
                root.addView(card, LinearLayout.LayoutParams(-1, -2).apply { topMargin = (8 * d).toInt() })
            }
        }
        root.addView(label("Araç teypleri ve araç markalarının ses sistemleri henüz eklenmedi. " +
            "Marka sistemleri model ve yıla göre değişir; cihazınızın tam adı gerekir.", 13f, Color.LTGRAY))
        setContentView(ScrollView(this).apply {
            setBackgroundColor(Color.rgb(6, 12, 22))
            addView(root)
        })
    }

    private fun details(device: Device) {
        AlertDialog.Builder(this)
            .setTitle(device.name)
            .setMessage("${device.specs}\n\nKaynak: ${device.source}\n\n" +
                "Mikser ayarı üreticiye ait değildir; dinleyerek düzeltin.")
            .setPositiveButton("Mikserde dene") { _, _ ->
                getSharedPreferences("eq", MODE_PRIVATE).edit().putString("mix", device.mix)
                    .putInt("mix_amount", 100).putBoolean("mix_on", true).apply()
                if (DspService.active) {
                    startForegroundService(Intent(this, DspService::class.java))
                }
                finish()
            }
            .setNegativeButton("Kapat", null)
            .show()
    }
}
