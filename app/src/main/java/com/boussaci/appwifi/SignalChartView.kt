package com.boussaci.appwifi

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View

/**
 * Graphique du signal wifi en direct (dBm), de -100 (faible) à -30 (très fort).
 */
class SignalChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val values = ArrayDeque<Int>()
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 5f
        strokeCap = Paint.Cap.ROUND
        color = Color.parseColor("#D4AF37")
    }
    private val gridPaint = Paint().apply {
        color = Color.parseColor("#33FFFFFF")
        strokeWidth = 2f
    }

    fun addValue(rssi: Int) {
        values.addLast(rssi)
        if (values.size > MAX_POINTS) values.removeFirst()
        invalidate()
    }

    fun setColor(color: Int) {
        linePaint.color = color
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        for (i in 1..3) {
            canvas.drawLine(0f, h * i / 4, w, h * i / 4, gridPaint)
        }
        if (values.size < 2) return
        val path = Path()
        values.forEachIndexed { i, rssi ->
            val x = w * i / (MAX_POINTS - 1)
            val level = (rssi.coerceIn(-100, -30) + 100) / 70f
            val y = h * (1f - level)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        canvas.drawPath(path, linePaint)
    }

    private companion object {
        const val MAX_POINTS = 60
    }
}
