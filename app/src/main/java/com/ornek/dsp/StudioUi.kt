package com.ornek.dsp

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.*
import kotlin.math.roundToInt

private val BG = Color.rgb(6, 12, 22)
private val CARD = Color.rgb(14, 26, 42)
private val LINE = Color.rgb(34, 54, 78)
private val BLUE = Color.rgb(0, 156, 255)
private val DIM = Color.rgb(143, 164, 188)
private val GREEN = Color.rgb(52, 211, 93)

/** Preamp döner düğmesi: yukarı/aşağı sürüklenir. */
class Dial(context: Context, private var value: Int, private val onChange: (Int) -> Unit) :
    View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val d = resources.displayMetrics.density
    private var startY = 0f
    private var startValue = 0

    override fun onDraw(canvas: Canvas) {
        val x = width / 2f
        val y = height / 2f
        val r = minOf(x, y) - 8 * d
        val box = RectF(x - r, y - r, x + r, y + r)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 6 * d
        paint.color = LINE
        canvas.drawArc(box, 135f, 270f, false, paint)
        paint.color = BLUE
        canvas.drawArc(box, 135f, 270f * (value + 12) / 24, false, paint)
        paint.style = Paint.Style.FILL
        paint.color = CARD
        canvas.drawCircle(x, y, r - 12 * d, paint)
        paint.color = Color.WHITE
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 22 * d
        canvas.drawText("$value dB", x, y + 8 * d, paint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_DOWN) {
            parent.requestDisallowInterceptTouchEvent(true)
            startY = event.y
            startValue = value
        } else if (event.action == MotionEvent.ACTION_MOVE) {
            val next = (startValue + ((startY - event.y) / (8 * d)).roundToInt()).coerceIn(-12, 12)
            if (next != value) {
                value = next
                invalidate()
                onChange(next)
            }
        }
        return true
    }
}

class StudioUi(private val activity: Activity, private val prefs: SharedPreferences) {
    val view = LinearLayout(activity)
    private var tab = 0
    private var scroll: ScrollView? = null
    private val tabs = listOf("Ana Sayfa", "EQ", "Dinamik", "Preset", "Araç")

    private fun dp(v: Int) = (v * activity.resources.displayMetrics.density).toInt()
    private fun gains() = EqMath.decode(prefs.getString("gains", null))
    private fun preamp() = prefs.getInt("preamp", 0)

    fun render(next: Int = tab) {
        val keep = if (next == tab) scroll?.scrollY ?: 0 else 0
        tab = next
        view.removeAllViews()
        view.orientation = LinearLayout.VERTICAL
        view.setBackgroundColor(BG)
        val page = column()
        page.setPadding(dp(14), dp(8), dp(14), dp(16))
        page.addView(text("DSP MOTOR", 22f, Color.WHITE))
        page.addView(text("Premium Audio DSP", 12f, BLUE))
        val links = LinearLayout(activity)
        chip(links, "Mikser", false) { open(MixerActivity::class.java) }
        chip(links, "Ekler", false) { open(ExtrasActivity::class.java) }
        chip(links, "Bluetooth", false) { Bt.show(activity) }
        chip(links, "Yedek", false) { open(BackupActivity::class.java) }
        chip(links, "Hakkında", false) { About.show(activity) }
        page.addView(links)
        when (tab) {
            0 -> home(page)
            1 -> equalizer(page)
            2 -> dynamics(page)
            3 -> presets(page)
            else -> car(page)
        }
        val s = ScrollView(activity)
        s.addView(page)
        scroll = s
        view.addView(s, LinearLayout.LayoutParams(-1, 0, 1f))
        val nav = LinearLayout(activity)
        tabs.forEachIndexed { i, name -> chip(nav, name, i == tab) { render(i) } }
        view.addView(nav)
        s.post { s.scrollTo(0, keep) }
    }

    private fun home(p: LinearLayout) {
        p.addView(Spectrum(activity), LinearLayout.LayoutParams(-1, dp(120)).apply { topMargin = dp(8) })
        toggle(card(p, "DSP Servisi"), if (DspService.active) "Çalışıyor" else "Kapalı",
            DspService.active, if (DspService.active) GREEN else DIM) { service(it) }
        val preset = EqPresets.detectCurrentPreset(gains(), preamp())
        val active = card(p, "Aktif Preset")
        active.addView(text(EqPresets.ALL.firstOrNull { it.id == preset }?.name ?: "Özel ayar",
            18f, Color.WHITE))
        active.setOnClickListener { render(3) }
        card(p, "Master Preamp (yukarı/aşağı sürükleyin)").addView(
            Dial(activity, preamp()) { save { putInt("preamp", it) } },
            LinearLayout.LayoutParams(-1, dp(150)))
        val info = card(p, "Durum")
        val auto = prefs.getBoolean("auto", true)
        info.addView(text("Mikser: ${if (prefs.getBoolean("mix_on", false)) "Açık" else "Kapalı"}" +
            if (prefs.getBoolean("mix_bt", false)) " (yalnızca Bluetooth)" else "", 14f, Color.WHITE))
        info.addView(text("Auto Headroom: ${if (auto) "Aktif" else "Kapalı"}", 14f, Color.WHITE))
        info.addView(text("Limiter: ${if (prefs.getBoolean("limiter", true)) "Açık" else "Kapalı"}",
            14f, Color.WHITE))
        val comp = Dynamics.LEVELS[prefs.getInt("comp", 0).coerceIn(0, 2)]
        info.addView(text("3 Bant Kompresör: $comp", 14f, Color.WHITE))
    }

    private fun equalizer(p: LinearLayout) {
        val g = gains()
        val c = card(p, "33 Bant Grafik EQ")
        // 3 sıra x 11 bant: yana kaydırma gerekmez
        EqMath.CENTERS.indices.chunked(11).forEach { indices ->
            val row = LinearLayout(activity)
            indices.forEach { i ->
                val col = column()
                val db = text("${g[i]}", 11f, BLUE).apply { gravity = Gravity.CENTER }
                col.addView(db)
                col.addView(Fader(activity, g[i], EqMath.LIMIT) {
                    g[i] = it
                    db.text = "$it"
                    save { putString("gains", EqMath.encode(g)) }
                }, LinearLayout.LayoutParams(-1, dp(160)))
                val f = EqMath.CENTERS[i]
                val name = if (f >= 1000) "${f / 1000}k" else "$f"
                col.addView(text(name.replace(".0", ""), 9f, DIM).apply { gravity = Gravity.CENTER })
                row.addView(col, LinearLayout.LayoutParams(0, -2, 1f))
            }
            c.addView(row)
        }
        val actions = LinearLayout(activity)
        chip(actions, "Düzleştir", false) { save { remove("gains") }; render() }
        chip(actions, "Sıfırla", false) { save { remove("gains").remove("preamp") }; render() }
        p.addView(actions)
    }

    private fun dynamics(p: LinearLayout) {
        val comp = card(p, "3 Bant Kompresör")
        choices(comp, Dynamics.LEVELS, "comp")
        val limiter = card(p, "Limiter")
        val on = prefs.getBoolean("limiter", true)
        toggle(limiter, "Sınırlayıcı", on, Color.WHITE) { save { putBoolean("limiter", it) }; render() }
        choices(limiter, Dynamics.CEILINGS, "ceiling")
        val auto = prefs.getBoolean("auto", true)
        toggle(card(p, "Auto Headroom"), "Otomatik", auto, Color.WHITE) {
            save { putBoolean("auto", it) }
            render()
        }
    }

    private fun presets(p: LinearLayout) {
        val current = EqPresets.detectCurrentPreset(gains(), preamp())
        EqPresets.ALL.forEachIndexed { n, preset ->
            val on = preset.id == current
            val t = text("${if (on) "◉" else "○"}   ${n + 1} - ${preset.name}", 16f,
                if (on) BLUE else Color.WHITE)
            t.background = box(if (on) BLUE else LINE, CARD)
            t.setPadding(dp(14), dp(12), dp(14), dp(12))
            t.setOnClickListener {
                if (PresetState.isValid(preset)) {
                    save { putString("gains", EqMath.encode(preset.gains)).putInt("preamp", preset.preamp) }
                    render()
                }
            }
            p.addView(t, spaced())
        }
    }

    private fun car(p: LinearLayout) {
        listOf("Crossover (Frekans Bölme)", "Zaman Hizalama", "Yönlendirme").forEach {
            val c = card(p, it)
            c.addView(text("Bu uygulamadan yapılamıyor. Bluetooth yalnızca sol ve sağ " +
                "kanal gönderir; bu ayarı teypten veya DSP cihazından yapın.", 13f, DIM))
        }
    }

    private fun service(on: Boolean) {
        val intent = Intent(activity, DspService::class.java)
        if (on) activity.startForegroundService(intent) else activity.stopService(intent)
        view.postDelayed({ render() }, 500)
    }

    private fun save(change: SharedPreferences.Editor.() -> Unit) {
        val editor = prefs.edit()
        editor.change()
        editor.apply()
        if (DspService.active) {
            activity.startForegroundService(Intent(activity, DspService::class.java))
        }
    }

    private fun open(target: Class<*>) = activity.startActivity(Intent(activity, target))

    private fun column() = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }

    private fun text(s: String, size: Float, color: Int): TextView {
        val t = TextView(activity)
        t.text = s
        t.textSize = size
        t.setTextColor(color)
        return t
    }

    private fun box(stroke: Int, fill: Int) = GradientDrawable().apply {
        setColor(fill)
        cornerRadius = dp(10).toFloat()
        setStroke(dp(1), stroke)
    }

    private fun spaced() = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) }

    private fun card(parent: LinearLayout, title: String): LinearLayout {
        val c = column()
        c.background = box(LINE, CARD)
        c.setPadding(dp(10), dp(10), dp(10), dp(10))
        c.addView(text(title, 13f, DIM))
        parent.addView(c, spaced())
        return c
    }

    private fun chip(parent: LinearLayout, name: String, selected: Boolean, action: () -> Unit) {
        val t = text(name, 12f, if (selected) BLUE else Color.WHITE)
        t.gravity = Gravity.CENTER
        t.background = box(if (selected) BLUE else LINE, CARD)
        t.setPadding(0, dp(12), 0, dp(12))
        t.setOnClickListener { action() }
        parent.addView(t, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(2), dp(6), dp(2), dp(4)) })
    }

    private fun choices(parent: LinearLayout, names: List<String>, key: String) {
        val row = LinearLayout(activity)
        val current = prefs.getInt(key, 0)
        names.forEachIndexed { i, name ->
            chip(row, name, i == current) { save { putInt(key, i) }; render() }
        }
        parent.addView(row)
    }

    private fun toggle(parent: LinearLayout, name: String, on: Boolean, color: Int,
                       change: (Boolean) -> Unit) {
        val s = Switch(activity)
        s.text = name
        s.setTextColor(color)
        s.isChecked = on
        s.setOnCheckedChangeListener { _, value -> change(value) }
        parent.addView(s)
    }
}
