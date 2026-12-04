package com.boussaci.appwifi

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.PI
import kotlin.math.sin

/**
 * Barres qui montent et descendent en continu pendant un test (thème hacker).
 */
class EqualizerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private var phase = 0f

    var barColor: Int = Color.parseColor("#FF2E4D")
        set(value) {
            field = value
            invalidate()
        }

    private val animator = ValueAnimator.ofFloat(0f, (2 * PI).toFloat()).apply {
        duration = 1200
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            phase = it.animatedValue as Float
            invalidate()
        }
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (visibility == VISIBLE) animator.start() else animator.cancel()
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val count = 12
        val slot = width / count.toFloat()
        val barWidth = slot * 0.6f
        paint.color = barColor
        for (i in 0 until count) {
            val wave = (sin(phase + i * 0.6f) + 1f) / 2f
            val barHeight = height * (0.15f + 0.85f * wave)
            val left = i * slot + (slot - barWidth) / 2f
            canvas.drawRect(left, height - barHeight, left + barWidth, height.toFloat(), paint)
        }
    }
}
