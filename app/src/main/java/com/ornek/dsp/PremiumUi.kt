package com.ornek.dsp

import android.app.Activity
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.*

/**
 * Premium visual layer. DSP algorithms, service lifecycle and persisted key names
 * remain owned by the existing application.
 */
class PremiumUi(
    private val activity: Activity,
    private val prefs: SharedPreferences,
    private val isServiceRunning: () -> Boolean,
    private val onStart: () -> Unit,
    private val onStop: () -> Unit
) {
    private val bg = Color.rgb(11, 13, 17)
    private val panel = Color.rgb(20, 24, 30)
    private val border = Color.rgb(38, 44, 54)
    private val cyan = Color.rgb(0, 229, 255)
    private val primary = Color.rgb(242, 245, 249)
    private val secondary = Color.rgb(140, 150, 165)
    private val labels = listOf("Dashboard", "33-Band EQ", "Presets", "Headroom", "System")
    private var selected = 0
    private lateinit var body: LinearLayout
    private lateinit var statusText: TextView
    private lateinit var root: LinearLayout

    fun create(): View {
        root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
        }
        val header = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(22), dp(20), dp(14))
        }
        header.addView(text("PREMIUM HYBRID DSP", 11, cyan, true))
        header.addView(text("DSP MOTOR", 25, primary, true))
        header.addView(text("Precision audio control", 12, secondary, false))
        root.addView(header)
        val scroll = ScrollView(activity).apply {
            isFillViewport = true
            clipToPadding = false
            setPadding(dp(16), dp(4), dp(16), dp(12))
        }
        body = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(body)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(navigation())
        render()
        return root
    }

    fun refresh() {
        if (::body.isInitialized) render()
    }

    private fun navigation(): View {
        val bar = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setBackgroundColor(panel)
            setPadding(dp(4), dp(8), dp(4), dp(8))
        }
        labels.forEachIndexed { index, label ->
            val item = TextView(activity).apply {
                text = when (index) {
                    0 -> "HOME"
                    1 -> "EQ"
                    2 -> "PRESETS"
                    3 -> "AUTO\nHEADROOM"
                    else -> "SYSTEM"
                }
                gravity = Gravity.CENTER
                textSize = 9f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(if (selected == index) cyan else secondary)
                setPadding(dp(3), dp(8), dp(3), dp(8))
                setOnClickListener { selected = index; render(); updateNavigation(bar) }
            }
            bar.addView(item, LinearLayout.LayoutParams(0, dp(48), 1f))
        }
        return bar
    }

    private fun updateNavigation(bar: LinearLayout) {
        for (i in 0 until bar.childCount) {
            val v = bar.getChildAt(i) as TextView
            v.setTextColor(if (i == selected) cyan else secondary)
        }
    }

    private fun render() {
        body.removeAllViews()
        when (selected) {
            0 -> dashboard()
            1 -> equalizer()
            2 -> presets()
            3 -> headroom()
            4 -> system()
        }
    }

    private fun dashboard() {
        section("SYSTEM OVERVIEW", "Your audio control center")
        card {
            rowTitle("DSP SERVICE", if (isServiceRunning()) "RUNNING" else "STOPPED")
            statusText = text(
                if (isServiceRunning()) "SERVICE RUNNING" else "SERVICE STOPPED",
                13, if (isServiceRunning()) cyan else secondary, true
            )
            addView(statusText)
            addView(text("AUDIO PROCESSING: NOT VERIFIED", 10, secondary, true))
            horizontalActions(
                actionButton("START DSP", cyan) { onStart(); refresh() },
                actionButton("STOP DSP", border) { onStop(); refresh() }
            )
        }
        card {
            rowTitle("ACTIVE PRESET", activePresetName())
            addView(text("MASTER PREAMP", 11, secondary, true))
            addView(dbSlider("preamp", prefs.getInt("preamp", 0), -12, 12) { save ->
                prefs.edit().putInt("preamp", save).apply()
                if (isServiceRunning()) onStart()
            })
            val gains = EqMath.decode(prefs.getString("gains", null))
            val maxBoost = maxOf(0, gains.maxOrNull() ?: 0)
            val finalGain = EqMath.inputGain(
                prefs.getInt("preamp", 0), gains, prefs.getBoolean("auto", true)
            )
            addView(text("MAX EQ BOOST     +${maxBoost} dB", 12, primary, true))
            addView(text("FINAL INPUT GAIN     ${finalGain.toInt()} dB", 12, cyan, true))
        }
        card {
            rowTitle("DYNAMICS", "CURRENT SETTINGS")
            addView(text("Compressor: ${Dynamics.LEVELS.getOrElse(prefs.getInt("comp", 0)) { "Kapalı" }}", 12, primary))
            addView(text("Limiter: ${if (prefs.getBoolean("limiter", true)) "ON" else "OFF"}", 12, primary))
            addView(text("Ceiling: ${Dynamics.CEILINGS.getOrElse(prefs.getInt("ceiling", 0)) { "-1 dB" }}", 12, primary))
        }
    }

    private fun equalizer() {
        section("33-BAND GRAPHIC EQ", "12.5 Hz – 20 kHz  •  ±12 dB")
        val gains = EqMath.decode(prefs.getString("gains", null))
        card {
            rowTitle("MASTER PREAMP", "${prefs.getInt("preamp", 0)} dB")
            addView(dbSlider("preamp", prefs.getInt("preamp", 0), -12, 12) {
                prefs.edit().putInt("preamp", it).apply()
                if (isServiceRunning()) onStart()
            })
            horizontalActions(
                actionButton("FLAT ALL", border) {
                    val flat = IntArray(EqMath.CENTERS.size)
                    prefs.edit().putString("gains", EqMath.encode(flat)).apply()
                    if (isServiceRunning()) onStart()
                    render()
                },
                actionButton("RESET", border) {
                    prefs.edit().remove("gains").remove("preamp").apply()
                    if (isServiceRunning()) onStart()
                    render()
                }
            )
        }
        EqMath.CENTERS.forEachIndexed { index, frequency ->
            card {
                val freq = if (frequency >= 1000f) {
                    val value = frequency / 1000f
                    "${if (value % 1f == 0f) value.toInt().toString() else value.toString()} kHz"
                } else "${frequency.toInt().let { if (it.toFloat() == frequency) it.toString() else frequency.toString() }} Hz"
                rowTitle(freq, "${gains[index]} dB")
                addView(dbSlider("band_$index", gains[index], -12, 12) { value ->
                    gains[index] = value
                    prefs.edit().putString("gains", EqMath.encode(gains)).apply()
                    if (isServiceRunning()) onStart()
                })
            }
        }
    }

    private fun presets() {
        section("SOUND PROFILES", "Factory EQ curves")
        EqPresets.ALL.chunked(2).forEach { pair ->
            val line = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
            pair.forEach { preset ->
                val button = actionButton(preset.name.uppercase(), panel) {
                    // Keep the original preset validation and persistence contract.
                    if (PresetState.isValid(preset)) {
                        prefs.edit()
                            .putString("gains", EqMath.encode(preset.gains))
                            .putInt("preamp", preset.preamp)
                            .apply()
                        if (isServiceRunning()) onStart()
                        render()
                    }
                }
                val lp = LinearLayout.LayoutParams(0, dp(58), 1f)
                lp.setMargins(dp(4), dp(4), dp(4), dp(4))
                line.addView(button, lp)
            }
            body.addView(line)
        }
    }

    private fun headroom() {
        section("AUTOMATIC HEADROOM", "Protecting digital headroom")
        val gains = EqMath.decode(prefs.getString("gains", null))
        val maxBoost = maxOf(0, gains.maxOrNull() ?: 0)
        val preamp = prefs.getInt("preamp", 0)
        val enabled = prefs.getBoolean("auto", true)
        card {
            rowTitle("AUTO COMPENSATION", if (enabled) "ENABLED" else "DISABLED")
            val toggle = Switch(activity).apply {
                text = "Automatic headroom"
                setTextColor(primary)
                isChecked = enabled
                setOnCheckedChangeListener { _, checked ->
                    prefs.edit().putBoolean("auto", checked).apply()
                    if (isServiceRunning()) onStart()
                    render()
                }
            }
            addView(toggle)
            addView(text("MASTER PREAMP     $preamp dB", 13, primary, true))
            addView(text("MAXIMUM POSITIVE EQ     +$maxBoost dB", 13, primary, true))
            val final = EqMath.inputGain(preamp, gains, enabled)
            addView(text("FINAL INPUT GAIN     ${final.toInt()} dB", 18, cyan, true))
            addView(text(
                if (enabled) "Formula: Master Preamp − Maximum Positive EQ Gain"
                else "Automatic compensation is disabled; no headroom reduction is applied.",
                11, secondary
            ))
        }
        card {
            rowTitle("CALCULATION EXAMPLE", "REFERENCE")
            addView(text("Master preamp       -2.5 dB", 12, primary))
            addView(text("Maximum EQ boost    +4.5 dB", 12, primary))
            addView(text("Final input gain     -7.0 dB", 14, cyan, true))
        }
    }

    private fun system() {
        section("SYSTEM & DYNAMICS", "Playback service and dynamics controls")
        card {
            rowTitle("PLAYBACK SERVICE", if (isServiceRunning()) "RUNNING" else "STOPPED")
            addView(text("Service state does not verify audio processing.", 11, secondary))
            horizontalActions(
                actionButton("START", cyan) { onStart(); render() },
                actionButton("STOP", border) { onStop(); render() }
            )
            addView(text("AUDIO PROCESSING: NOT VERIFIED", 10, secondary, true))
        }
        card {
            rowTitle("COMPRESSOR", Dynamics.LEVELS.getOrElse(prefs.getInt("comp", 0)) { "Kapalı" })
            addView(text("Select compressor intensity", 11, secondary))
            Dynamics.LEVELS.forEachIndexed { index, level ->
                addView(actionButton(level.uppercase(), if (prefs.getInt("comp", 0) == index) cyan else border) {
                    prefs.edit().putInt("comp", index).apply()
                    if (isServiceRunning()) onStart()
                    render()
                })
            }
        }
        card {
            rowTitle("LIMITER", if (prefs.getBoolean("limiter", true)) "ON" else "OFF")
            val toggle = Switch(activity).apply {
                text = "Enable limiter"
                setTextColor(primary)
                isChecked = prefs.getBoolean("limiter", true)
                setOnCheckedChangeListener { _, checked ->
                    prefs.edit().putBoolean("limiter", checked).apply()
                    if (isServiceRunning()) onStart()
                    render()
                }
            }
            addView(toggle)
            addView(text("OUTPUT CEILING", 11, secondary, true))
            Dynamics.CEILINGS.forEachIndexed { index, ceiling ->
                addView(actionButton(ceiling, if (prefs.getInt("ceiling", 0) == index) cyan else border) {
                    prefs.edit().putInt("ceiling", index).apply()
                    if (isServiceRunning()) onStart()
                    render()
                })
            }
        }
        card {
            rowTitle("FEATURE AVAILABILITY", "STATUS")
            addView(text("Crossover                         Coming Soon", 12, secondary))
            addView(text("Time Alignment                  Coming Soon", 12, secondary))
        }
    }

    private fun activePresetName(): String {
        val id = EqPresets.detectCurrentPreset(
            EqMath.decode(prefs.getString("gains", null)), prefs.getInt("preamp", 0)
        )
        return EqPresets.ALL.firstOrNull { it.id == id }?.name ?: "Custom"
    }

    private fun section(title: String, subtitle: String) {
        body.addView(text(title, 17, primary, true).apply {
            setPadding(dp(4), dp(12), dp(4), dp(4))
        })
        body.addView(text(subtitle, 11, secondary).apply {
            setPadding(dp(4), 0, dp(4), dp(14))
        })
    }

    private fun card(content: LinearLayout.() -> Unit) {
        val box = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(14))
            background = rounded(panel, dp(14), border)
        }
        val lp = LinearLayout.LayoutParams(-1, -2)
        lp.setMargins(0, 0, 0, dp(12))
        body.addView(box, lp)
        box.content()
    }

    private fun LinearLayout.rowTitle(left: String, right: String) {
        addView(LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(text(left, 11, secondary, true), LinearLayout.LayoutParams(0, -2, 1f))
            addView(text(right, 12, cyan, true))
        })
    }

    private fun LinearLayout.horizontalActions(first: View, second: View) {
        addView(LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(first, LinearLayout.LayoutParams(0, dp(48), 1f).apply {
                setMargins(0, dp(10), dp(5), 0)
            })
            addView(second, LinearLayout.LayoutParams(0, dp(48), 1f).apply {
                setMargins(dp(5), dp(10), 0, 0)
            })
        })
    }

    private fun actionButton(label: String, color: Int, action: () -> Unit): Button =
        Button(activity).apply {
            text = label
            textSize = 10f
            isAllCaps = false
            setTextColor(if (color == cyan) bg else primary)
            background = rounded(color, dp(10), if (color == cyan) cyan else border)
            setOnClickListener { action() }
        }

    private fun dbSlider(key: String, value: Int, min: Int, max: Int, changed: (Int) -> Unit): View {
        val wrap = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        val label = text("$value dB", 11, cyan, true)
        val seek = SeekBar(activity).apply {
            this.max = max - min
            progress = (value - min).coerceIn(0, this.max)
            progressTintList = android.content.res.ColorStateList.valueOf(cyan)
            thumbTintList = android.content.res.ColorStateList.valueOf(cyan)
        }
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) {
                val db = progress + min
                label.text = "$db dB"
                if (fromUser) changed(db)
            }
            override fun onStartTrackingTouch(bar: SeekBar) {}
            override fun onStopTrackingTouch(bar: SeekBar) {}
        })
        wrap.addView(label)
        wrap.addView(seek)
        return wrap
    }

    private fun text(value: String, size: Int, color: Int, bold: Boolean = false): TextView =
        TextView(activity).apply {
            text = value
            textSize = size.toFloat()
            setTextColor(color)
            if (bold) typeface = Typeface.DEFAULT_BOLD
        }

    private fun rounded(color: Int, radius: Int, stroke: Int): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = radius.toFloat()
            setStroke(dp(1), stroke)
        }

    private fun dp(value: Int): Int =
        (value * activity.resources.displayMetrics.density + 0.5f).toInt()
}
