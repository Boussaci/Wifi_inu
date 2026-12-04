package com.boussaci.appwifi

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Animation 3D : anneaux dorés qui tournent avec perspective pendant les tests.
 */
class Wifi3DView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private var angle = 0f
    private var ringColor1 = GOLD_LIGHT
    private var ringColor2 = GOLD

    fun setColors(first: Int, second: Int) {
        ringColor1 = first
        ringColor2 = second
        invalidate()
    }

    private val animator = ValueAnimator.ofFloat(0f, 360f).apply {
        duration = 2400
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            angle = it.animatedValue as Float
            invalidate()
        }
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (visibility == VISIBLE) animator.start() else animator.cancel()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (visibility == VISIBLE) animator.start()
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val size = minOf(width, height) / 2f * 0.8f
        val tilt = Math.toRadians(-20.0)
        val cosT = cos(tilt)
        val sinT = sin(tilt)

        for (ring in 0 until 3) {
            val radius = 1f - ring * 0.28f
            val spin = Math.toRadians((angle * (1 + ring * 0.5f)).toDouble())
            val cosS = cos(spin)
            val sinS = sin(spin)
            paint.color = if (ring == 0) ringColor1 else ringColor2
            paint.alpha = 255 - ring * 60
            paint.strokeWidth = 8f - ring * 2f

            val path = Path()
            val steps = 120
            for (i in 0..steps) {
                val t = 2 * PI * i / steps
                val x = radius * cos(t)
                val y = radius * sin(t)
                // Rotation autour de l'axe vertical
                val x1 = x * cosS
                val z1 = -x * sinS
                // Inclinaison autour de l'axe horizontal
                val y2 = y * cosT - z1 * sinT
                val z2 = y * sinT + z1 * cosT
                // Perspective : ce qui est proche paraît plus grand
                val k = 1.0 / (1.0 + z2 * 0.35)
                val sx = cx + (x1 * k * size).toFloat()
                val sy = cy + (y2 * k * size).toFloat()
                if (i == 0) path.moveTo(sx, sy) else path.lineTo(sx, sy)
            }
            canvas.drawPath(path, paint)
        }

        corePaint.color = ringColor1
        canvas.drawCircle(cx, cy, size * 0.08f, corePaint)
    }

    private companion object {
        val GOLD: Int = Color.parseColor("#D4AF37")
        val GOLD_LIGHT: Int = Color.parseColor("#F5D76E")
    }
}
