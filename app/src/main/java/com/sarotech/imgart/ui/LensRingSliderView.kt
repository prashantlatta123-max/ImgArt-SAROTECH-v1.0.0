package com.sarotech.imgart.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Build
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.roundToInt

class LensRingSliderView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val fStops = listOf(1.2f, 1.4f, 1.8f, 2.0f, 2.8f, 4.0f, 5.6f, 8.0f, 11f, 16f)
    private var currentIndex = 1
    private var scrollOffsetPx = 0f
    private var lastTouchX = 0f
    private var lastHapticIndex = currentIndex
    private val tickSpacingPx = 38f

    private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val needlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#F5A623")
        strokeWidth = 5f
        strokeCap = Paint.Cap.ROUND
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#B0FFFFFF")
        textSize = 26f
        textAlign = Paint.Align.CENTER
        typeface = android.graphics.Typeface.MONOSPACE
    }

    var onApertureChanged: ((Float) -> Unit)? = null

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height * 0.45f
        for (i in fStops.indices) {
            val x = cx + (i - currentIndex) * tickSpacingPx - scrollOffsetPx
            if (x < -40f || x > width + 40f) continue
            val fade = 1f - (abs(x - cx) / (width / 2f)).coerceIn(0f, 1f) * 0.75f
            val major = i % 2 == 0
            tickPaint.color = if (major) Color.WHITE else Color.LTGRAY
            tickPaint.strokeWidth = if (major) 4f else 2.5f
            tickPaint.alpha = (fade * 220).toInt().coerceIn(30, 255)
            val h = if (major) 34f else 20f
            canvas.drawLine(x, cy - h / 2f, x, cy + h / 2f, tickPaint)
            if (major) {
                labelPaint.alpha = (fade * 220).toInt().coerceIn(40, 255)
                canvas.drawText("f/${fStops[i]}", x, height - 10f, labelPaint)
            }
        }
        canvas.drawLine(cx, cy - 26f, cx, cy + 26f, needlePaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                parent.requestDisallowInterceptTouchEvent(true)
                lastTouchX = event.x
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                scrollOffsetPx += lastTouchX - event.x
                lastTouchX = event.x
                val step = (scrollOffsetPx / tickSpacingPx).roundToInt()
                if (step != 0) {
                    val next = (currentIndex + step).coerceIn(0, fStops.lastIndex)
                    scrollOffsetPx -= (next - currentIndex) * tickSpacingPx
                    if (next != currentIndex) {
                        currentIndex = next
                        if (currentIndex != lastHapticIndex && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            lastHapticIndex = currentIndex
                            performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        }
                        onApertureChanged?.invoke(fStops[currentIndex])
                    }
                }
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                scrollOffsetPx = 0f
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}
