package com.ornek.dsp

import android.view.ViewConfiguration
import kotlin.math.abs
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
        val compName = if (prefs.getBoolean("comp_custom", false)) "Elle ayar" else comp
        info.addView(text("3 Bant Kompresör: $compName", 14f, Color.WHITE))
    }

    private fun equalizer(p: LinearLayout) {
        val g = gains()
        val panel = column().apply {
            background = box(Color.rgb(65, 78, 91), Color.rgb(8, 13, 20))
            setPadding(dp(10), dp(10), dp(10), dp(12))
        }
        val heading = LinearLayout(activity).apply {
            gravity = Gravity.CENTER_VERTICAL
            orientation = LinearLayout.HORIZONTAL
        }
        heading.addView(text("▥  33 BANT GRAFİK EQ", 17f, Color.WHITE),
            LinearLayout.LayoutParams(0, -2, 1f))
        heading.addView(text("±12 dB", 12f, BLUE))
        panel.addView(heading)
        panel.addView(text("PROFESYONEL STÜDYO EQUALIZER  •  12.5 Hz – 20 kHz",
            10f, DIM).apply { setPadding(0, dp(5), 0, dp(8)) })

        val scale = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
        scale.addView(text("+12\n +6\n  0\n -6\n-12 dB", 10f, DIM).apply {
            gravity = Gravity.CENTER_VERTICAL
        }, LinearLayout.LayoutParams(dp(34), dp(190)))
        val horizontal = HorizontalScrollView(activity).apply {
            isHorizontalScrollBarEnabled = true
            overScrollMode = View.OVER_SCROLL_NEVER
        }
        val strips = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(2), dp(2), dp(2), dp(2))
        }
        EqMath.CENTERS.indices.forEach { i ->
            val strip = column().apply {
                gravity = Gravity.CENTER_HORIZONTAL
                background = box(Color.rgb(35, 48, 62), Color.rgb(13, 20, 29))
                setPadding(dp(3), dp(5), dp(3), dp(5))
            }
            val db = text(String.format(java.util.Locale.US, "%.1f", g[i].toFloat()),
                10f, Color.rgb(0, 205, 255)).apply { gravity = Gravity.CENTER }
            strip.addView(db, LinearLayout.LayoutParams(-1, dp(22)))
            strip.addView(StudioEqFader(activity, g[i], EqMath.LIMIT, i) {
                g[i] = it
                db.text = String.format(java.util.Locale.US, "%.1f", it.toFloat())
                save { putString("gains", EqMath.encode(g)) }
            }, LinearLayout.LayoutParams(dp(42), dp(154)))
            val hz = EqMath.CENTERS[i]
            val label = if (hz >= 1000) {
                val khz = hz / 1000f
                if (khz % 1f == 0f) "${khz.toInt()}k" else "${khz}k"
            } else hz.toString()
            strip.addView(text(label, 9f, Color.LTGRAY).apply {
                gravity = Gravity.CENTER
            }, LinearLayout.LayoutParams(-1, dp(24)))
            strips.addView(strip, LinearLayout.LayoutParams(dp(50), -2).apply {
                setMargins(dp(2), 0, dp(2), 0)
            })
        }
        horizontal.addView(strips)
        scale.addView(horizontal, LinearLayout.LayoutParams(0, -2, 1f))
        panel.addView(scale)

        val actions = LinearLayout(activity).apply { gravity = Gravity.CENTER }
        chip(actions, "DÜZLEŞTİR", false) { save { remove("gains") }; render() }
        chip(actions, "SIFIRLA", false) { save { remove("gains").remove("preamp") }; render() }
        panel.addView(actions)
        p.addView(panel, spaced())
    }

    private fun dynamics(p: LinearLayout) {
        val comp = card(p, "3 Bant Kompresör")
        val custom = prefs.getBoolean("comp_custom", false)
        toggle(comp, "Elle ayar", custom, Color.WHITE) {
            save { putBoolean("comp_custom", it) }
            render()
        }
        if (!custom) choices(comp, Dynamics.LEVELS, "comp")
        else Dynamics.GROUPS.forEachIndexed { g, name ->
            val band = card(p, "$name bandı")
            slider(band, "Eşik", "cthr$g", -48, 0, 0, "dB")
            slider(band, "Oran", "cratio$g", 1, 10, 1, ":1")
            slider(band, "Atak", "catt$g", 1, 100, 10, "ms")
            slider(band, "Bırakma", "crel$g", 20, 500, 120, "ms")
            slider(band, "Kazanç", "cgain$g", 0, 12, 0, "dB")
        }
        val echo = card(p, "Yankı / Ortam (deneysel)")
        val room = prefs.getInt("reverb", 0)
        Dynamics.REVERBS.withIndex().chunked(3).forEach { line ->
            val row = LinearLayout(activity)
            line.forEach { (i, name) ->
                chip(row, name, i == room) { save { putInt("reverb", i) }; render() }
            }
            echo.addView(row)
        }
        echo.addView(text("Bazı telefonlarda diğer uygulamaların sesinde duyulmaz.", 12f, DIM))
        if (DspService.note.isNotEmpty()) echo.addView(text(DspService.note, 12f, DIM))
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

    private fun slider(parent: LinearLayout, name: String, key: String,
                       min: Int, max: Int, start: Int, unit: String) {
        val value = prefs.getInt(key, start).coerceIn(min, max)
        val label = text("$name: $value $unit", 13f, Color.WHITE)
        val bar = SeekBar(activity)
        bar.max = max - min
        bar.progress = value - min
        bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar, n: Int, user: Boolean) {
                label.text = "$name: ${n + min} $unit"
            }
            override fun onStartTrackingTouch(s: SeekBar) {}
            override fun onStopTrackingTouch(s: SeekBar) {
                save { putInt(key, s.progress + min) }
            }
        })
        parent.addView(label)
        parent.addView(bar)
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


/** Stüdyo mikseri görünümünde, yalnızca EQ ekranında kullanılan dikey sürgü. */
private class StudioEqFader(
    context: Context,
    private var value: Int,
    private val steps: Int,
    private val band: Int,
    private val onChange: (Int) -> Unit
) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val density = resources.displayMetrics.density
    private var downX = 0f
    private var downY = 0f
    private var dragging = false
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private var downValue = 0
    private val colors = intArrayOf(
        Color.rgb(0, 190, 255), Color.rgb(0, 205, 230), Color.rgb(0, 220, 170),
        Color.rgb(60, 220, 90), Color.rgb(180, 220, 30), Color.rgb(255, 190, 20),
        Color.rgb(255, 115, 35), Color.rgb(255, 55, 80), Color.rgb(225, 55, 190),
        Color.rgb(150, 80, 255), Color.rgb(70, 150, 255)
    )

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val x = width / 2f
        val top = 8f * density
        val bottom = height - 8f * density
        val trackHeight = bottom - top
        val center = top + trackHeight / 2f
        val knobY = top + trackHeight * (steps - value) / (2f * steps)
        val accent = colors[(band * colors.size / 33).coerceIn(0, colors.lastIndex)]

        paint.color = Color.rgb(3, 7, 12)
        canvas.drawRoundRect(x - 7f * density, top, x + 7f * density,
            bottom, 7f * density, 7f * density, paint)
        paint.color = Color.rgb(60, 73, 87)
        paint.strokeWidth = density
        for (tick in 0..8) {
            val y = top + trackHeight * tick / 8f
            canvas.drawLine(x - 13f * density, y, x - 9f * density, y, paint)
        }
        paint.color = accent
        paint.strokeWidth = 3f * density
        canvas.drawLine(x, center, x, knobY, paint)
        paint.color = Color.argb(90, Color.red(accent), Color.green(accent), Color.blue(accent))
        canvas.drawRoundRect(x - 2f * density, top, x + 2f * density,
            bottom, 2f * density, 2f * density, paint)
        paint.color = Color.rgb(190, 202, 214)
        canvas.drawRoundRect(x - 12f * density, knobY - 7f * density,
            x + 12f * density, knobY + 7f * density,
            3f * density, 3f * density, paint)
        paint.color = Color.rgb(35, 43, 52)
        paint.strokeWidth = 1.5f * density
        canvas.drawLine(x - 8f * density, knobY, x + 8f * density, knobY, paint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                downX = event.x
                downY = event.y
                dragging = false
                downValue = value
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (!dragging) {
                    val dx = abs(event.x - downX)
                    val dy = abs(event.y - downY)
                    if (dx <= slop && dy <= slop) return true
                    if (dx > dy) {
                        // Yatay hareket: bant listesini kaydırmaya bırak.
                        parent?.requestDisallowInterceptTouchEvent(false)
                        return true
                    }
                    dragging = true
                }
                val usable = (height - 16f * density).coerceAtLeast(1f)
                val perStep = usable / (2f * steps)
                val next = (downValue + ((downY - event.y) / perStep).roundToInt())
                    .coerceIn(-steps, steps)
                if (next != value) {
                    value = next
                    invalidate()
                    onChange(next)
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                performClick()
                return true
            }
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }
}
