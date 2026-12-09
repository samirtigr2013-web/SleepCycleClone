package com.sleepclone.app

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.PI
import kotlin.math.sin

class SleepGraphView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    private val points = mutableListOf(0.82f, 0.58f, 0.28f, 0.18f, 0.48f, 0.22f, 0.68f, 0.35f, 0.85f)
    private var wavePhase = 0f
    private var livePulse = 0.15f
    var isLiveMode = false

    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 7f
        strokeCap = Paint.Cap.ROUND
        color = Color.parseColor("#FF8C24")
        setShadowLayer(18f, 0f, 0f, Color.parseColor("#FF8C24"))
    }
    private val wavePaint1 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 5f
        color = Color.parseColor("#FF8C24")
    }
    private val wavePaint2 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4f
        color = Color.parseColor("#38BDF8")
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1A2C46")
        strokeWidth = 2f
    }

    init {
        ValueAnimator.ofFloat(0f, (2f * PI).toFloat()).apply {
            duration = 2800
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener {
                wavePhase = it.animatedValue as Float
                livePulse += (0.15f - livePulse) * 0.08f
                invalidate()
            }
            start()
        }
    }

    fun addPoint(v: Float) {
        if (points.size > 45) points.removeAt(0)
        points.add(v.coerceIn(0.1f, 0.95f))
        livePulse = v.coerceIn(0.15f, 0.95f)
    }

    fun resetLive() {
        points.clear()
        points.add(0.85f)
        isLiveMode = true
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0 || h <= 0) return

        for (i in 1..3) {
            val y = h * i / 4f
            canvas.drawLine(0f, y, w, y, gridPaint)
        }

        if (isLiveMode) {
            val midY = h / 2f
            val amp = (h * 0.36f) * livePulse
            val p1 = Path()
            val p2 = Path()
            var x = 0f
            while (x <= w) {
                val nx = x / w
                val env = sin(nx * PI).toFloat()
                val y1 = midY + sin(nx * 6f + wavePhase) * amp * env
                val y2 = midY + sin(nx * 4.5f - wavePhase * 1.3f) * (amp * 0.75f) * env
                if (x == 0f) { p1.moveTo(x, y1); p2.moveTo(x, y2) }
                else { p1.lineTo(x, y1); p2.lineTo(x, y2) }
                x += 8f
            }
            canvas.drawPath(p2, wavePaint2)
            canvas.drawPath(p1, wavePaint1)
            return
        }

        if (points.size < 2) return
        val path = Path()
        val fillPath = Path()
        val step = w / (points.size - 1)

        points.forEachIndexed { i, p ->
            val x = i * step
            val y = h - (p * (h - 24f)) - 12f
            if (i == 0) {
                path.moveTo(x, y); fillPath.moveTo(x, h); fillPath.lineTo(x, y)
            } else {
                val prevX = (i - 1) * step
                val prevY = h - (points[i - 1] * (h - 24f)) - 12f
                val midX = (prevX + x) / 2f
                path.cubicTo(midX, prevY, midX, y, x, y)
                fillPath.cubicTo(midX, prevY, midX, y, x, y)
            }
            if (i == points.lastIndex) { fillPath.lineTo(x, h); fillPath.close() }
        }
        fillPaint.shader = LinearGradient(0f, 0f, 0f, h, Color.parseColor("#55FF8C24"), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        canvas.drawPath(fillPath, fillPaint)
        canvas.drawPath(path, linePaint)
    }
}
