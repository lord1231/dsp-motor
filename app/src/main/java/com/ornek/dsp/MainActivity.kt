package com.ornek.dsp

import android.app.Activity
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.*

class MainActivity : Activity() {
    private lateinit var prefs: SharedPreferences
    private var tab = 0
    private var scroll: ScrollView? = null
    private var bandScroll: HorizontalScrollView? = null
    private val tabs = listOf("Ana ekran", "33 Bant", "Presetler", "Headroom", "Sistem")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("eq", MODE_PRIVATE)
        tab = savedInstanceState?.getInt("tab") ?: 0
        window.statusBarColor = Ui.BG
        window.navigationBarColor = Ui.BG
        if (Build.VERSION.SDK_INT >= 33)
            requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 1)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("tab", tab)
    }

    override fun onResume() {
        super.onResume()
        show(tab)
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun gains() = EqMath.decode(prefs.getString("gains", null))
    private fun preamp() = prefs.getInt("preamp", 0)
    private fun activePreset() = EqPresets.detectCurrentPreset(gains(), preamp())
        ?.let { id -> EqPresets.ALL.first { it.id == id } }

    private fun show(next: Int) {
        // Aynı sekme yenilenirken kaydırma konumu korunur
        val y = if (next == tab) scroll?.scrollY ?: 0 else 0
        val x = if (next == tab) bandScroll?.scrollX ?: 0 else 0
        tab = next
        bandScroll = null
        val page = column().apply { setPadding(dp(16), dp(16), dp(16), dp(16)) }
        page.addView(text(tabs[tab], 22f, Ui.TEXT).apply { gravity = Gravity.CENTER })
        when (tab) {
            0 -> dashboard(page)
            1 -> equalizer(page)
            2 -> presets(page)
            3 -> headroom(page)
            else -> system(page)
        }
        val sv = ScrollView(this).apply { addView(page) }
        scroll = sv
        val root = column().apply { setBackgroundColor(Ui.BG) }
        root.addView(sv, LinearLayout.LayoutParams(-1, 0, 1f))
        val nav = LinearLayout(this)
        tabs.forEachIndexed { i, name ->
            val t = text(name, 12f, if (i == tab) Ui.ACCENT else Ui.DIM)
            t.gravity = Gravity.CENTER
            t.setPadding(0, dp(16), 0, dp(16))
            t.setOnClickListener { show(i) }
            nav.addView(t, LinearLayout.LayoutParams(0, -2, 1f))
        }
        root.addView(nav)
        setContentView(root)
        sv.post { sv.scrollTo(0, y); bandScroll?.scrollTo(x, 0) }
    }

    private fun dashboard(p: LinearLayout) {
        val c = card(p, "DSP servis durumu")
        c.addView(Switch(this).apply {
            text = if (DspService.active) "AÇIK (efekt etkin)" else "KAPALI"
            setTextColor(if (DspService.active) Ui.ACCENT else Ui.DIM)
            isChecked = DspService.active
            setOnCheckedChangeListener { _, on -> if (on) start() else stop() }
        })
        val a = card(p, "Aktif preset")
        a.addView(text(activePreset()?.name ?: "Özel ayar", 20f, Ui.TEXT))
        a.setOnClickListener { show(2) }
        val k = card(p, "Preamp (yukarı/aşağı sürükleyin)")
        k.addView(Knob(this, preamp()) {
            prefs.edit().putInt("preamp", it).apply()
            update()
        }, LinearLayout.LayoutParams(-1, dp(190)))
        val d = card(p, "Dinamik işlem")
        row(d, "Kompresör", Dynamics.LEVELS[prefs.getInt("comp", 0).coerceIn(0, 2)])
        row(d, "Sınırlayıcı", if (prefs.getBoolean("limiter", true))
            Dynamics.CEILINGS[prefs.getInt("ceiling", 0).coerceIn(0, 2)] else "Kapalı")
    }

    private fun equalizer(p: LinearLayout) {
        val g = gains()
        val curve = Curve(this, g)
        card(p, "Ayar eğrisi").addView(curve, LinearLayout.LayoutParams(-1, dp(110)))
        val bands = LinearLayout(this)
        EqFrequencyRegions.ALL.forEach { region ->
            val group = column()
            group.addView(text(region.name, 13f, Ui.ACCENT).apply { setPadding(dp(8), 0, dp(8), dp(6)) })
            val line = LinearLayout(this)
            region.bandIndices().forEach { i ->
                val col = column()
                val db = text("%+d".format(g[i]), 12f, Ui.TEXT).apply { gravity = Gravity.CENTER }
                col.addView(db)
                col.addView(VSlider(this, g[i]) {
                    g[i] = it
                    db.text = "%+d".format(it)
                    curve.invalidate()
                    prefs.edit().putString("gains", EqMath.encode(g)).apply()
                    update()
                }, LinearLayout.LayoutParams(dp(46), dp(260)))
                val f = EqMath.CENTERS[i]
                val label = if (f >= 1000) "${f / 1000}k" else "$f"
                col.addView(text(label.replace(".0", ""), 11f, Ui.DIM).apply { gravity = Gravity.CENTER })
                line.addView(col)
            }
            group.addView(line)
            bands.addView(group)
        }
        bandScroll = HorizontalScrollView(this).apply { addView(bands) }
        card(p, "Bandı yukarı/aşağı, listeyi yana kaydırın").addView(bandScroll)
        button(p, "Tüm bantları 0 dB yap") {
            prefs.edit().remove("gains").apply()
            update()
            show(1)
        }
        button(p, "EQ ve preamp sıfırla") {
            prefs.edit().remove("gains").remove("preamp").apply()
            update()
            show(1)
        }
    }

    private fun presets(p: LinearLayout) {
        val active = activePreset()?.id
        EqPresets.ALL.forEachIndexed { n, preset ->
            val on = preset.id == active
            val mark = if (on) "   ✓ AKTİF" else ""
            val t = text("${n + 1}. ${preset.name}$mark", 17f, if (on) Ui.ACCENT else Ui.TEXT)
            t.background = box(if (on) Ui.ACCENT else Ui.LINE)
            t.setPadding(dp(14), dp(14), dp(14), dp(14))
            t.setOnClickListener {
                if (PresetState.isValid(preset)) {
                    prefs.edit().putString("gains", EqMath.encode(preset.gains))
                        .putInt("preamp", preset.preamp).apply()
                    update()
                    show(2)
                }
            }
            p.addView(t, spaced())
        }
    }

    private fun headroom(p: LinearLayout) {
        val auto = prefs.getBoolean("auto", true)
        val boost = maxOf(0, gains().maxOrNull() ?: 0)
        val c = card(p, "Hesaplanan giriş kazancı")
        row(c, "Preamp", "%+d dB".format(preamp()))
        row(c, "En yüksek EQ yükseltmesi", "+$boost dB")
        row(c, "Headroom telafisi", if (auto) "-$boost dB" else "Kapalı")
        row(c, "Son giriş kazancı", "${EqMath.inputGain(preamp(), gains(), auto).toInt()} dB")
        toggle(card(p, "Otomatik headroom"), "Açık", "auto")
        p.addView(text("Sürgü değerlerinden hesaplanır; canlı ses ölçümü değildir.", 12f, Ui.DIM), spaced())
    }

    private fun system(p: LinearLayout) {
        val s = card(p, "Ses motoru")
        row(s, "Motor", "Android DynamicsProcessing")
        row(s, "Efekt", if (DspService.active) "Etkin" else "Kapalı")
        row(s, "Ses ölçümü", "Yapılmıyor")
        val d = card(p, "Kompresör ve sınırlayıcı")
        cycle(d, "Kompresör", "comp", Dynamics.LEVELS)
        toggle(d, "Sınırlayıcı", "limiter")
        cycle(d, "Sınırlayıcı tavanı", "ceiling", Dynamics.CEILINGS)
        val f = card(p, "Henüz yok")
        row(f, "Crossover (HPF / LPF)", "Uygulamaya bağlı değil")
        row(f, "Zaman hizalama", "Uygulamaya bağlı değil")
    }

    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

    private fun text(s: String, size: Float, color: Int) = TextView(this).apply {
        text = s
        textSize = size
        setTextColor(color)
    }

    private fun box(stroke: Int) = GradientDrawable().apply {
        setColor(Ui.CARD)
        cornerRadius = dp(10).toFloat()
        setStroke(dp(1), stroke)
    }

    private fun spaced() = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) }

    private fun card(parent: LinearLayout, title: String): LinearLayout {
        val c = column()
        c.background = box(Ui.LINE)
        c.setPadding(dp(14), dp(12), dp(14), dp(12))
        c.addView(text(title, 13f, Ui.DIM))
        parent.addView(c, spaced())
        return c
    }

    private fun row(parent: LinearLayout, name: String, value: String) {
        val line = LinearLayout(this).apply { setPadding(0, dp(8), 0, 0) }
        line.addView(text(name, 14f, Ui.TEXT), LinearLayout.LayoutParams(0, -2, 1f))
        line.addView(text(value, 14f, Ui.ACCENT))
        parent.addView(line)
    }

    private fun button(parent: LinearLayout, name: String, action: () -> Unit) {
        val b = text(name, 15f, Ui.TEXT)
        b.gravity = Gravity.CENTER
        b.background = box(Ui.LINE)
        b.setPadding(dp(12), dp(14), dp(12), dp(14))
        b.setOnClickListener { action() }
        parent.addView(b, spaced())
    }

    private fun cycle(parent: LinearLayout, name: String, key: String, options: List<String>) {
        val current = prefs.getInt(key, 0).coerceIn(0, options.size - 1)
        button(parent, "$name: ${options[current]}") {
            prefs.edit().putInt(key, (current + 1) % options.size).apply()
            update()
            show(tab)
        }
    }

    private fun toggle(parent: LinearLayout, name: String, key: String) {
        parent.addView(Switch(this).apply {
            text = name
            setTextColor(Ui.TEXT)
            isChecked = prefs.getBoolean(key, true)
            setOnCheckedChangeListener { _, on ->
                prefs.edit().putBoolean(key, on).apply()
                update()
                show(tab)
            }
        })
    }

    private fun update() {
        if (DspService.active) startForegroundService(Intent(this, DspService::class.java))
    }

    private fun start() {
        startForegroundService(Intent(this, DspService::class.java))
        later()
    }

    private fun stop() {
        stopService(Intent(this, DspService::class.java))
        later()
    }

    private fun later() {
        window.decorView.postDelayed({ show(tab) }, 400)
    }
}
