package com.ornek.dsp

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.MotionEvent
import android.view.View
import kotlin.math.roundToInt

/** Dikey mikser sürgüsü. Sürükleyerek ayarlanır; dokunmak değeri sıçratmaz. */
class Fader(context: Context, private var value: Int, private val onChange: (Int) -> Unit) :
    View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val d = resources.displayMetrics.density
    private var startY = 0f
    private var startValue = 0

    override fun onDraw(canvas: Canvas) {
        val x = width / 2f
        val top = 16 * d
        val h = height - 2 * top
        val y = top + h * (Mix.STEPS - value) / (2f * Mix.STEPS)
        paint.strokeWidth = d
        paint.color = Color.rgb(70, 80, 92)
        for (k in 0..4) canvas.drawLine(x - 14 * d, top + h * k / 4, x + 14 * d, top + h * k / 4, paint)
        paint.strokeWidth = 4 * d
        canvas.drawLine(x, top, x, top + h, paint)
        paint.color = Color.rgb(0, 229, 255)
        canvas.drawLine(x, top + h / 2, x, y, paint)
        paint.color = Color.rgb(230, 235, 240)
        canvas.drawRoundRect(x - 16 * d, y - 11 * d, x + 16 * d, y + 11 * d, 4 * d, 4 * d, paint)
        paint.color = Color.rgb(11, 13, 17)
        canvas.drawLine(x - 12 * d, y, x + 12 * d, y, paint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                parent.requestDisallowInterceptTouchEvent(true)
                startY = event.y
                startValue = value
            }
            MotionEvent.ACTION_MOVE -> {
                val perStep = (height - 32 * d) / (2f * Mix.STEPS)
                val next = (startValue + ((startY - event.y) / perStep).roundToInt())
                    .coerceIn(-Mix.STEPS, Mix.STEPS)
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
