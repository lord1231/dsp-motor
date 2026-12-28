package com.ornek.dsp

import android.app.Activity
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout

class MainActivity : Activity() {
    private lateinit var prefs: SharedPreferences
    private lateinit var premiumUi: PremiumUi

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("eq", MODE_PRIVATE)
        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 1)
        }
        premiumUi = PremiumUi(
            activity = this,
            prefs = prefs,
            isServiceRunning = { DspService.active },
            onStart = {
                val wasOff = !DspService.active
                startForegroundService(Intent(this, DspService::class.java))
                // Servis hemen açılmaz; ekranı biraz sonra yenile
                if (wasOff) refreshLater()
            },
            onStop = {
                stopService(Intent(this, DspService::class.java))
                refreshLater()
            }
        )
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        val top = LinearLayout(this)
        fun topButton(label: String, action: () -> Unit) {
            val b = Button(this)
            b.text = label
            b.isAllCaps = false
            b.textSize = 12f
            b.setOnClickListener { action() }
            top.addView(b, LinearLayout.LayoutParams(0, -2, 1f))
        }
        topButton("Mikser") { startActivity(Intent(this, MixerActivity::class.java)) }
        topButton("Ekler") { startActivity(Intent(this, ExtrasActivity::class.java)) }
        topButton("Bluetooth") { Bt.show(this) }
        topButton("Hakkında") { About.show(this) }
        root.addView(top)
        root.addView(Spectrum(this),
            LinearLayout.LayoutParams(-1, (110 * resources.displayMetrics.density).toInt()))
        root.addView(premiumUi.create(), LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        // Ekran her yeniden çizildiğinde seçili düğmeleri işaretle
        root.viewTreeObserver.addOnGlobalLayoutListener { mark(root) }
    }

    override fun onResume() {
        super.onResume()
        if (::premiumUi.isInitialized) premiumUi.refresh()
    }

    private fun refreshLater() {
        window.decorView.postDelayed({ premiumUi.refresh() }, 500)
    }

    private fun mark(view: View) {
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) mark(view.getChildAt(i))
        }
        if (view !is Button) return
        if (view.foreground == null) {
            val ripple = TypedValue()
            theme.resolveAttribute(android.R.attr.selectableItemBackground, ripple, true)
            view.foreground = getDrawable(ripple.resourceId)
        }
        val label = view.text.toString().removePrefix("✓ ")
        val on = when (label) {
            "START DSP" -> DspService.active
            "STOP DSP" -> !DspService.active
            else -> {
                val preset = EqPresets.ALL.firstOrNull { it.name.uppercase() == label } ?: return
                preset.id == EqPresets.detectCurrentPreset(
                    EqMath.decode(prefs.getString("gains", null)), prefs.getInt("preamp", 0))
            }
        }
        if (view.tag == on) return  // değişmediyse yeniden çizme
        view.tag = on
        view.text = if (on) "✓ $label" else label
        view.setTextColor(if (on) Color.rgb(11, 13, 17) else Color.rgb(242, 245, 249))
        view.background = GradientDrawable().apply {
            cornerRadius = 10 * resources.displayMetrics.density
            setColor(if (on) Color.rgb(0, 229, 255) else Color.rgb(38, 44, 54))
        }
    }
}
