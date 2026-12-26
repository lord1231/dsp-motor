package com.ornek.dsp

import android.content.Context
import android.graphics.*
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import kotlin.math.abs
import kotlin.math.roundToInt

object Ui {
    val BG = Color.parseColor("#0E1217")
    val CARD = Color.parseColor("#171D24")
    val LINE = Color.parseColor("#2B343E")
    val ACCENT = Color.parseColor("#22D3EE")
    val TEXT = Color.parseColor("#E8EEF4")
    val DIM = Color.parseColor("#8695A5")
    val WARN = Color.parseColor("#F5A524")
}

private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

/** Dikey EQ sürgüsü. Yatay hareket listeye bırakılır, dikey hareket değeri değiştirir. */
class VSlider(c: Context, private var value: Int, private val onChange: (Int) -> Unit) : View(c) {
    private var x0 = 0f
    private var y0 = 0f
    private var dragging = false
    private val d = resources.displayMetrics.density

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val top = 14 * d
        val h = height - 2 * top
        val y = top + h * (EqMath.LIMIT - value) / (2f * EqMath.LIMIT)
        paint.style = Paint.Style.FILL
        paint.strokeWidth = 3 * d
        paint.color = Ui.LINE
        canvas.drawLine(cx, top, cx, top + h, paint)
        paint.color = Ui.ACCENT
        canvas.drawLine(cx, top + h / 2, cx, y, paint)
        paint.color = Ui.TEXT
        canvas.drawRoundRect(cx - 11 * d, y - 7 * d, cx + 11 * d, y + 7 * d, 4 * d, 4 * d, paint)
    }

    private fun move(py: Float) {
        val top = 14 * d
        val v = (EqMath.LIMIT - (py - top) / (height - 2 * top) * 2 * EqMath.LIMIT)
            .roundToInt().coerceIn(-EqMath.LIMIT, EqMath.LIMIT)
        if (v != value) {
            value = v
            invalidate()
            onChange(v)
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.action) {
            MotionEvent.ACTION_DOWN -> { x0 = e.x; y0 = e.y; dragging = false }
            MotionEvent.ACTION_MOVE -> {
                val dy = abs(e.y - y0)
                if (!dragging && dy > ViewConfiguration.get(context).scaledTouchSlop && dy > abs(e.x - x0)) {
                    dragging = true
                    parent.requestDisallowInterceptTouchEvent(true)
                }
                if (dragging) move(e.y)
            }
        }
        return true
    }
}

/** Preamp düğmesi: yukarı/aşağı sürükleyerek ayarlanır. */
class Knob(c: Context, private var value: Int, private val onChange: (Int) -> Unit) : View(c) {
    private var y0 = 0f
    private var start = 0
    private val d = resources.displayMetrics.density

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val r = minOf(cx, cy) - 10 * d
        val box = RectF(cx - r, cy - r, cx + r, cy + r)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 7 * d
        paint.color = Ui.LINE
        canvas.drawArc(box, 135f, 270f, false, paint)
        paint.color = Ui.ACCENT
        canvas.drawArc(box, 135f, 270f * (value + EqMath.LIMIT) / (2 * EqMath.LIMIT), false, paint)
        paint.style = Paint.Style.FILL
        paint.color = Ui.LINE
        canvas.drawCircle(cx, cy, r - 14 * d, paint)
        paint.color = Ui.ACCENT
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 28 * d
        canvas.drawText("%+d dB".format(value), cx, cy + 10 * d, paint)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.action == MotionEvent.ACTION_DOWN) {
            y0 = e.y
            start = value
            parent.requestDisallowInterceptTouchEvent(true)
        } else if (e.action == MotionEvent.ACTION_MOVE) {
            val v = (start + ((y0 - e.y) / (8 * d)).roundToInt()).coerceIn(-EqMath.LIMIT, EqMath.LIMIT)
            if (v != value) {
                value = v
                invalidate()
                onChange(v)
            }
        }
        return true
    }
}

/** Sürgü değerlerinin eğrisi (ölçülmüş frekans yanıtı değildir). */
class Curve(c: Context, private val gains: IntArray) : View(c) {
    private val d = resources.displayMetrics.density

    override fun onDraw(canvas: Canvas) {
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = d
        paint.color = Ui.LINE
        for (k in 0..4) canvas.drawLine(0f, height * k / 4f, width.toFloat(), height * k / 4f, paint)
        val path = Path()
        gains.forEachIndexed { i, g ->
            val x = width * i / (gains.size - 1f)
            val y = height / 2f - g * (height / 2f - 4 * d) / EqMath.LIMIT
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        paint.color = Ui.ACCENT
        paint.strokeWidth = 2 * d
        canvas.drawPath(path, paint)
    }
}
