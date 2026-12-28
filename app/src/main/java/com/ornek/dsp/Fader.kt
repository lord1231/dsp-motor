package com.ornek.dsp

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.MotionEvent
import android.view.View
import kotlin.math.roundToInt

/** Dikey sürgü: değer -steps..steps. Sürükleyerek ayarlanır. */
class Fader(context: Context, private var value: Int, private val steps: Int = Mix.STEPS,
            private val onChange: (Int) -> Unit) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val d = resources.displayMetrics.density
    private var startY = 0f
    private var startValue = 0

    override fun onDraw(canvas: Canvas) {
        val x = width / 2f
        val top = 16 * d
        val h = height - 2 * top
        val y = top + h * (steps - value) / (2f * steps)
        val half = minOf(16 * d, x - d)
        paint.strokeWidth = d
        paint.color = Color.rgb(70, 80, 92)
        for (k in 0..4) canvas.drawLine(x - half, top + h * k / 4, x + half, top + h * k / 4, paint)
        paint.strokeWidth = 4 * d
        canvas.drawLine(x, top, x, top + h, paint)
        paint.color = Color.rgb(0, 156, 255)
        canvas.drawLine(x, top + h / 2, x, y, paint)
        paint.color = Color.rgb(230, 235, 240)
        canvas.drawRoundRect(x - half, y - 10 * d, x + half, y + 10 * d, 4 * d, 4 * d, paint)
        paint.color = Color.rgb(11, 13, 17)
        canvas.drawLine(x - half * 0.7f, y, x + half * 0.7f, y, paint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                parent.requestDisallowInterceptTouchEvent(true)
                startY = event.y
                startValue = value
            }
            MotionEvent.ACTION_MOVE -> {
                val perStep = (height - 32 * d) / (2f * steps)
                val next = (startValue + ((startY - event.y) / perStep).roundToInt())
                    .coerceIn(-steps, steps)
                if (next != value) {
                    value = next
                    invalidate()
                    onChange(next)
                }
            }
        }
        return true
    }
}
